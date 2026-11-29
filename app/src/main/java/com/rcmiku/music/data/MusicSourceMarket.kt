package com.rcmiku.music.data

import java.nio.charset.Charset
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * 音源市场：从 GitHub Releases 拉取社区音源脚本包。
 *
 * 数据源：https://github.com/guoyue2010/lxmusic-
 *   · 每个 release 只有一个 zip（如 V261112.zip）
 *   · zip 内按「一般 / 优质」分目录，装着一堆 .js 洛雪音源脚本
 *
 * ── 为什么走 API 而不是 releases/download ──────────────────────
 * 实测本机 `github.com/.../releases/download/...` 这条路径连不通（HTTP 000），
 * 但 `api.github.com` 与 `objects.githubusercontent.com` 都可达。
 * 所以用 assets 接口 + Accept: application/octet-stream 来下载，
 * 这样既不依赖被墙的域名，也拿得到同样的内容。
 */
object MusicSourceMarket {

    private const val TAG = "SourceMarket"
    private const val OWNER = "guoyue2010"
    private const val REPO = "lxmusic-"

    /** 市场里的一个音源脚本条目。 */
    data class MarketSource(
        /** zip 内的相对路径，作为唯一标识 */
        val path: String,
        /** 文件名（去掉 .js） */
        val name: String,
        /** 分类目录名（一般 / 优质 / 根目录为空串） */
        val category: String,
        /** 脚本体（拉取 zip 后就有了，导入时直接用） */
        val script: String,
    )

    /** 一个 release 的信息。 */
    data class MarketRelease(
        val tag: String,
        val publishedAt: String,
        val assetName: String,
        val assetApiUrl: String,
        val sizeBytes: Long,
        /** release 的更新说明（图 2 里显示的正文） */
        val body: String = "",
    )

    @Volatile
    private var cachedRelease: MarketRelease? = null

    @Volatile
    private var cachedSources: List<MarketSource>? = null

    /** 最近一次错误，供界面展示。 */
    @Volatile
    var lastError: String? = null
        private set

    /**
     * 取最新 release 的元信息。
     *
     * @param force 为 true 时忽略缓存重新请求
     */
    suspend fun latestRelease(force: Boolean = false): MarketRelease? = withContext(Dispatchers.IO) {
        if (!force) cachedRelease?.let { return@withContext it }
        lastError = null
        runCatching {
            val body = httpGet("https://api.github.com/repos/$OWNER/$REPO/releases/latest")
            val obj = JSONObject(body)
            val tag = obj.optString("tag_name")
            val published = obj.optString("published_at").take(10)
            val assets = obj.optJSONArray("assets") ?: JSONArray()
            if (assets.length() == 0) {
                lastError = "该 release 没有附件"
                return@runCatching null
            }
            // 取第一个 zip
            var picked: JSONObject? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".zip", ignoreCase = true)) {
                    picked = a; break
                }
            }
            if (picked == null) {
                lastError = "release 里没有 zip 附件"
                return@runCatching null
            }
            MarketRelease(
                tag = tag,
                publishedAt = published,
                assetName = picked.optString("name"),
                assetApiUrl = picked.optString("url"),
                sizeBytes = picked.optLong("size"),
            ).also { cachedRelease = it }
        }.getOrElse {
            lastError = it.message ?: "获取 release 失败"
            Log.w(TAG, "latestRelease 失败", it)
            null
        }
    }

    /**
     * 下载并解析 zip，得到全部音源脚本。
     *
     * @param force 为 true 时忽略缓存
     */
    suspend fun loadSources(force: Boolean = false): List<MarketSource> = withContext(Dispatchers.IO) {
        if (!force) cachedSources?.let { return@withContext it }
        val release = latestRelease(force) ?: return@withContext emptyList()
        lastError = null
        runCatching {
            val bytes = httpGetBytes(release.assetApiUrl)
            if (bytes == null || bytes.isEmpty()) {
                lastError = "下载音源包失败（可能网络不可达）"
                return@runCatching emptyList()
            }
            val list = parseZip(bytes)
            if (list.isEmpty()) {
                lastError = "音源包里没有找到 .js 脚本"
            } else {
                cachedSources = list
            }
            list
        }.getOrElse {
            lastError = it.message ?: "解析音源包失败"
            Log.w(TAG, "loadSources 失败", it)
            emptyList()
        }
    }

    /**
     * 解析 zip → 音源列表。
     *
     * ★ 编码兼容（KI-047）：
     *   ZIP 规范的**文件名**没有强制编码，Windows 上的老打包器（如好压、7-Zip 旧版）
     *   会用 GBK 存中文名，而 `ZipInputStream` 默认按 UTF-8 解码 ——
     *   结果 `分类/文件名.js` 全变成乱码，`category == "优质"` 永远匹配不上，
     *   整包看起来「解析失败」。
     *
     *   处理策略（与插件导入器一致）：
     *     1. 先按 UTF-8 读一遍；
     *     2. 如果没有任何 .js 条目，或者出现了典型的乱码特征，就用 GB18030 重读。
     *
     *   GB18030 是 GBK 的超集，能覆盖 GBK/GB2312 的全部码位，
     *   所以不需要区分具体是哪种国标编码。
     */
    private fun parseZip(bytes: ByteArray): List<MarketSource> {
        val utf8 = parseZipWithCharset(bytes, Charsets.UTF_8)
        if (utf8.isNotEmpty() && !looksGarbled(utf8)) return sortSources(utf8)

        val gbk = parseZipWithCharset(bytes, Charset.forName("GB18030"))
        if (gbk.isNotEmpty()) {
            Log.i(TAG, "音源包按 GB18030 重解析成功：UTF-8 解得 ${utf8.size} 个，GBK 解得 ${gbk.size} 个")
            return sortSources(gbk)
        }
        return sortSources(utf8)
    }

    /** 用指定字符集解析 zip 中的 .js 条目。 */
    private fun parseZipWithCharset(bytes: ByteArray, charset: java.nio.charset.Charset): List<MarketSource> {
        val out = ArrayList<MarketSource>()
        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes), charset).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val path = entry.name
                    if (!entry.isDirectory && path.endsWith(".js", ignoreCase = true)) {
                        // 脚本体按 UTF-8 读（JS 源文件本身是 UTF-8），
                        // 字符集只用于**文件名**解码。
                        val script = zis.readBytes().toString(Charsets.UTF_8)
                        // 去掉最外层的版本目录，只留「分类/文件名」
                        val parts = path.split('/')
                        val category = if (parts.size >= 3) parts[parts.size - 2] else ""
                        val fileName = parts.last().removeSuffix(".js")
                        out.add(
                            MarketSource(
                                path = path,
                                name = fileName,
                                category = category,
                                script = script,
                            )
                        )
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }.onFailure { Log.w(TAG, "parseZipWithCharset($charset) 失败", it) }
        return out
    }

    /**
     * 判断解析结果是不是乱码。
     *
     * 依据：正常的中文文件名里不会出现替换字符（U+FFFD）或成片的生僻字；
     * 而 UTF-8 硬解 GBK 字节几乎必然产生 U+FFFD。
     */
    private fun looksGarbled(list: List<MarketSource>): Boolean {
        if (list.isEmpty()) return true
        var suspicious = 0
        for (s in list) {
            val text = s.name + s.category
            if (text.contains('\uFFFD')) suspicious++
            // 分类名本该是「优质 / 一般」这类常用词，
            // 出现"锟斤拷"式的典型乱码也算失败
            else if (s.category.isNotEmpty() && s.category.any { it.code in 0xE000..0xF8FF }) suspicious++
            if (text.contains("锟")) suspicious++
        }
        return suspicious > 0
    }

    /** 优质排在前面（用户更可能想要）。 */
    private fun sortSources(list: List<MarketSource>): List<MarketSource> = list.sortedWith(
        compareBy(
            { if (it.category == "优质") 0 else if (it.category == "一般") 1 else 2 },
            { it.name },
        )
    )

    /** 清掉缓存（界面下拉刷新时用）。 */
    fun clearCache() {
        cachedRelease = null
        cachedSources = null
        cachedReleases = emptyList()
        sourcesByTag.clear()
        lastError = null
    }

    private fun httpGet(url: String, timeoutMs: Int = 20000): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("Accept", "application/vnd.github+json")
            // GitHub API 要求必须有 User-Agent，否则直接返回 403 + 非 JSON 正文
            setRequestProperty("User-Agent", "FeiyuMusic/1.0 (Android)")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            instanceFollowRedirects = true
        }
        val code = conn.responseCode
        val isError = code !in 200..299
        val stream = if (isError) conn.errorStream else conn.inputStream
        val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
        Log.i(TAG, "GET $url → $code，${text.length} 字符，开头：${text.take(160)}")
        if (isError) {
            error("GitHub 返回 $code：${text.take(200)}")
        }
        if (text.isBlank()) error("GitHub 返回空响应")
        return text
    }

    private fun httpGetBytes(url: String, timeoutMs: Int = 60000): ByteArray? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = timeoutMs
            // ★ 关键：走 assets API 必须声明要二进制流，否则拿到的是 JSON 元信息
            setRequestProperty("Accept", "application/octet-stream")
            setRequestProperty("User-Agent", "FeiyuMusic")
            instanceFollowRedirects = true
        }
        if (conn.responseCode !in 200..299) {
            Log.w(TAG, "下载返回 ${conn.responseCode}")
            return null
        }
        return conn.inputStream.use { it.readBytes() }
    }


    /** 缓存各 release 解析出的音源（按 tag 缓存，避免重复下载 zip）。 */
    private val sourcesByTag = mutableMapOf<String, List<MarketSource>>()

    /**
     * 取最近若干个 release（图 2 的列表样式需要多条）。
     */
    suspend fun listReleases(limit: Int = 30, force: Boolean = false): List<MarketRelease> =
        withContext(Dispatchers.IO) {
            if (!force && cachedReleases.isNotEmpty()) return@withContext cachedReleases
            lastError = null
            runCatching {
                val body = httpGet(
                    "https://api.github.com/repos/$OWNER/$REPO/releases?per_page=$limit"
                )
                val arr = JSONArray(body)
                val out = ArrayList<MarketRelease>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val assets = obj.optJSONArray("assets") ?: JSONArray()
                    var picked: JSONObject? = null
                    for (j in 0 until assets.length()) {
                        val a = assets.getJSONObject(j)
                        if (a.optString("name").endsWith(".zip", true)) { picked = a; break }
                    }
                    if (picked == null) continue
                    out.add(
                        MarketRelease(
                            tag = obj.optString("tag_name"),
                            publishedAt = obj.optString("published_at").take(10),
                            assetName = picked.optString("name"),
                            assetApiUrl = picked.optString("url"),
                            sizeBytes = picked.optLong("size"),
                            body = obj.optString("body"),
                        )
                    )
                }
                cachedReleases = out
                out
            }.getOrElse {
                lastError = it.message ?: "获取 release 列表失败"
                Log.w(TAG, "listReleases 失败", it)
                emptyList()
            }
        }

    @Volatile
    private var cachedReleases: List<MarketRelease> = emptyList()

    /**
     * 载入**指定 release** 的音源（点开某条 release 时才下载它的 zip）。
     */
    suspend fun loadSourcesOf(release: MarketRelease): List<MarketSource> =
        withContext(Dispatchers.IO) {
            sourcesByTag[release.tag]?.let { return@withContext it }
            lastError = null
            runCatching {
                val bytes = httpGetBytes(release.assetApiUrl)
                if (bytes == null || bytes.isEmpty()) {
                    lastError = "下载音源包失败"
                    return@runCatching emptyList()
                }
                val list = parseZip(bytes)
                if (list.isEmpty()) lastError = "音源包里没有 .js 脚本"
                else sourcesByTag[release.tag] = list
                list
            }.getOrElse {
                lastError = it.message ?: "解析失败"
                emptyList()
            }
        }

}
