package com.rcmiku.music.data

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.content.ContextWrapper
import android.view.ViewGroup
import android.webkit.WebView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

/**
 * 单例式的洛雪音源运行器。
 *
 * 用一个后台 WebView 执行用户导入的 JS 音源，把「加载」「搜索」「取播放地址」暴露为挂起函数，
 * 供界面与后台播放服务共用。
 */
object MusicSourceResolver {

    private val mutex = Mutex()

    private var runtime: LxWebRuntime? = null

    /** 所有 inited 事件（音源可能先发一次空声明、稍后再补发完整声明）。 */
    private val initEvents = Channel<JSONObject>(Channel.UNLIMITED)

    private var pending: CompletableDeferred<JSONObject>? = null

    @Volatile
    private var lastInit: JSONObject? = null

    @Volatile
    private var lastError: String? = null

    /** 当前已加载的音源 id。 */
    @Volatile
    var loadedSourceId: String? = null
        private set

    /** 上次加载时的配置指纹：脚本/平台/音质声明任一变化都会重新加载运行时。 */
    @Volatile
    private var lastConfigFingerprint: String? = null

    /** 加载音源脚本并返回其 inited 内容（含 sources 声明）。 */
    suspend fun initialize(context: Context, source: MusicSource): JSONObject = mutex.withLock {
        loadLocked(context, source)
    }

    /** 搜索歌曲；音源不支持搜索时返回空列表。 */
    suspend fun search(
        context: Context,
        source: MusicSource,
        keyword: String,
        page: Int = 1,
        pageSize: Int = 30
    ): List<JSONObject> = mutex.withLock {
        val key = source.searchSourceKey() ?: return emptyList()
        loadLocked(context, source)
        val rt = runtime ?: return emptyList()
        val result = call(rt, "musicSearch", key, JSONObject().put("keyword", keyword).put("page", page).put("pagesize", pageSize))
        val list = normalizeList(result.opt("value"))
        SourceDiagnostics.log("搜索「$keyword」@$key 返回 ${list.size} 条")
        list
    }

    /**
     * 按**平台路由表**解析：依次尝试该平台配置的各个音源，第一个成功的就返回。
     *
     * 与 [resolve] 的区别：resolve 只用一个音源，失败就交给上层回退网易云；
     * 这里会沿优先级链逐个试，直到有音源给出地址。
     *
     * @param fallbackSource 路由表没配这个平台时的兜底音源（通常是当前激活音源）
     * @return 成功时返回 (音源, 地址)，全失败返回 null
     */
    suspend fun resolveByPlatform(
        context: Context,
        platform: String,
        musicInfo: JSONObject,
        quality: String,
        timeoutMs: Long = 8_000L,
        fallbackSource: MusicSource? = null,
    ): Pair<MusicSource, String>? {
        val allSources = MusicSourceStore.all(context).filter { it.enabled }
        val chainIds = PlatformRoutes.chainFor(platform)

        // 按路由表顺序取音源；路由表为空时退回兜底音源
        val ordered: List<MusicSource> = if (chainIds.isNotEmpty()) {
            chainIds.mapNotNull { id -> allSources.firstOrNull { it.id == id } }
                .ifEmpty { listOfNotNull(fallbackSource) }
        } else {
            listOfNotNull(fallbackSource)
        }

        // ★ 让「当前已在内存里的音源」排到最前。
        //
        //   切换音源要重建 WebView 并等脚本 init，一次约 10 秒。
        //   如果链里第一个不是已加载的那个，用户就要白等 10 秒才开始真正解析
        //   （实测日志：墨澜超时 → Hello World 超时 → 星海超时，全挂）。
        //   把已加载的提前，命中率一样但省掉最贵的一步。
        val loadedId = loadedSourceId
        val candidates = if (loadedId != null) {
            ordered.sortedBy { if (it.id == loadedId) 0 else 1 }
        } else ordered

        for ((index, src) in candidates.withIndex()) {
            // 该音源是否声明支持这个平台
            if (src.platforms[platform]?.contains("musicUrl") != true) {
                SourceDiagnostics.log(
                    "路由跳过：${src.name} 不支持平台 $platform（第 ${index + 1}/${candidates.size}）"
                )
                continue
            }
            // ★ 每个候选音源单独限时。
            //
            //   切换音源会重建 WebView 并等脚本 init，一次要 10 秒左右。
            //   之前直接把 timeoutMs 透传下去，3 个音源串行就是 30 秒，
            //   用户看到的是「卡半天最后回退网易云」（实测日志：
            //   墨澜超时 → Hello World 超时 → 星海超时，全部 10 秒）。
            //
            //   现在：第一个音源给足时间（它可能已经在内存里了），
            //   后续备选只给一半 —— 能出就出，出不来立刻换下一个，
            //   不让用户为「备选音源」多等。
            val perSourceTimeout = if (index == 0) timeoutMs else (timeoutMs / 2).coerceAtLeast(4_000L)
            val url = runCatching {
                kotlinx.coroutines.withTimeoutOrNull(perSourceTimeout) {
                    resolve(context, src, musicInfo, quality, perSourceTimeout)
                }
            }.getOrNull()
            if (!url.isNullOrBlank()) {
                if (index > 0) {
                    SourceDiagnostics.log("路由命中：$platform 使用第 ${index + 1} 个音源「${src.name}」")
                }
                return src to url
            }
            SourceDiagnostics.log(
                "路由未命中：${src.name} 在平台 $platform 上无地址（限时 ${perSourceTimeout}ms），尝试下一个"
            )
        }
        return null
    }

    /** 解析歌曲的真实播放地址；失败返回 null。 */
    suspend fun resolve(
        context: Context,
        source: MusicSource,
        musicInfo: JSONObject,
        quality: String = "320k",
        timeoutMs: Long = 8_000L
    ): String? = mutex.withLock {
        // ★ 平台优先跟随歌曲来源（musicInfo["source"]，网易云的歌就是 "wy"）。
        //
        //   之前固定用 urlSourceKey() = platforms 里**第一个**有 musicUrl 的平台，
        //   而聚合音源第一个几乎总是 tx（QQ音乐）。拿 tx 去解析一首网易云的歌，
        //   后端要么查不到，要么报「baimusic QQ: 获取歌曲信息失败」——
        //   用户日志里 7 个后端全挂，就是这么来的。
        //
        //   现在：优先 musicInfo 指定的平台 → 其次偏好 wy/tx/kw/kg/mg → 最后才用第一个。
        val declared = musicInfo.optString("source").lowercase()
        val key = (if (declared.isNotBlank() &&
                source.platforms[declared]?.contains("musicUrl") == true
            ) declared else null
            ) ?: PREFERRED_SOURCE_KEYS.firstOrNull { k ->
                source.platforms[k]?.contains("musicUrl") == true
            } ?: source.urlSourceKey()
        if (key == null) {
            SourceDiagnostics.log("解析失败：音源「${source.name}」没有声明 musicUrl")
            return null
        }
        runCatching { loadLocked(context, source) }.getOrElse {
            SourceDiagnostics.log("解析失败：音源加载出错 ${it.message}")
            return null
        }
        val rt = runtime ?: return null
        runCatching {
            // ★ 音质降级链：从目标档位往下试，拿到地址就停。
            //
            //   为什么需要：洛雪脚本对不同曲目支持的音质不一样（flac 可能只到某个平台、
            //   24bit 只在部分无损曲目有）。只请求一次的话，脚本返回空就直接失败，
            //   用户会以为「这个音质用不了」。像素播放器也是这么做的（见其
            //   resolveFreshNeteaseUriForProbe 里的 chain 定义）。
            // ★ 先把各种写法归一化到洛雪脚本认识的那几个值。
            //
            //   实测（墨澜聚合音源）：传 "24bit" 或 "auto" 时，
            //   落月v2/v3、云记QQ 会直接回「不支持音质 24bit / auto」，
            //   7 个后端全部失败 → 回退网易云 → 用户听到的是 MP3。
            //
            //   "auto" 出现在这里说明上游没换算（比如音源设置选了「跟随」
            //   但 MediaItem 里存的是 auto），兜底成 320k 也好过整条链失败。
            val normalized = when (quality.lowercase()) {
                "auto", "hires", "24bit", "flac24bit", "jymaster", "sky" -> "flac24bit"
                "lossless", "flac" -> "flac"
                "exhigh", "320k" -> "320k"
                "higher", "192k" -> "192k"
                "standard", "128k" -> "128k"
                else -> quality
            }

            // ★ 请求无损时，链里只放无损档。
            //
            //   用户日志暴露：请求 flac24bit 失败后会继续试 320k / 128k，
            //   而这两档**必然**返回有损地址，每次都是一个无谓的网络往返
            //   （日志里连试 4 档耗了 2~4 秒，最后还是用回 flac24bit 那个有损地址）。
            //
            //   现在：无损档拿不到就直接用兜底地址，不再往下试有损档。
            //   有损请求才需要 320k → 128k 这种真实降级。
            // ★★ 按脚本**实际声明的能力**生成降级链（参考像素播放器的做法）。
            //
            //   之前是写死的链，不管脚本支不支持某个值 —— 脚本不认就直接失败，
            //   用户看到「选了无损却播 MP3」。
            //
            //   现在：读 source.qualitys[平台]，从目标档位往下取它支持的；
            //   脚本没声明能力时才退回通用链。
            val qualityOrder = listOf(
                "jymaster", "sky", "jyeffect", "atmos", "master",
                "24bit", "flac24bit", "hires", "flac",
                "320k", "192k", "128k"
            )
            val available = source.qualitys[key].orEmpty()
            val chain: List<String> = if (available.isNotEmpty()) {
                // 目标值对齐脚本用词：要 24bit 时，脚本可能写作 flac24bit 或 hires
                val target = if (normalized == "flac24bit") {
                    available.firstOrNull {
                        it == "24bit" || it == "flac24bit" || it == "hires"
                    } ?: normalized
                } else normalized
                val startIdx = qualityOrder.indexOf(target).let { if (it >= 0) it else 0 }
                val down = qualityOrder.drop(startIdx).filter { available.contains(it) }
                // down 为空（目标比脚本最高档还高）时从脚本最高档开始
                (down.ifEmpty {
                    available.sortedBy { qualityOrder.indexOf(it).let { i -> if (i >= 0) i else 999 } }
                } + listOf("128k")).distinct()
            } else {
                when (normalized) {
                    "flac24bit" -> listOf("flac24bit", "flac")
                    "flac" -> listOf("flac", "flac24bit")
                    "320k" -> listOf("320k", "128k")
                    "128k" -> listOf("128k")
                    "192k" -> listOf("192k", "128k")
                    else -> listOf(normalized, "320k", "128k")
                }
            }
            SourceDiagnostics.log(
                "音质链[$key]：目标=$normalized 脚本支持=" +
                    available.ifEmpty { "未声明" } + " → 尝试 $chain"
            )

            var url: String? = null
            var usedQuality: String? = null
            // 低音质兜底：脚本可能对 flac24bit 请求返回一个 mp3 地址，
            // 那种情况不能当成"无损成功"，但要留作最后退路。
            var fallbackUrl: String? = null
            var fallbackQuality: String? = null

            // 目标是否要求无损
            // ★ 无损档位判定：把所有「无损及以上」的档位都算进来。
            //
            //   之前只认 flac24bit / flac —— 用户选 atmos / master / hires 时
            //   wantsLossless = false，于是**完全不校验**，脚本给什么就收什么。
            //   实测日志：请求 atmos、脚本返回 flac，没有任何提示。
            //
            //   这些档位在洛雪生态里都是「无损或以上」：
            //     jymaster / master  → 母带
            //     atmos / atmos_plus → 全景声（本身封装在 flac 里）
            //     sky / jyeffect     → 网易云空间音效（同为无损容器）
            //     hires / 24bit / flac24bit / flac → 无损
            val losslessLevels = setOf(
                "jymaster", "master", "atmos", "atmos_plus",
                "sky", "jyeffect", "hires", "24bit", "flac24bit", "flac"
            )
            val wantsLossless = normalized in losslessLevels

            for (q in chain) {
                if (!url.isNullOrBlank()) break
                val result = call(
                    rt, "musicUrl", key,
                    JSONObject().put("musicInfo", musicInfo).put("type", q),
                    timeoutMs
                )
                val got = extractUrl(result.opt("value"))
                if (got == null) {
                    SourceDiagnostics.log(
                        "解析失败：${source.name}/$key 音质=$q 未返回 http 地址，原始返回 " +
                            result.opt("value").toString().take(120)
                    )
                    continue
                }

                // ★ 校验返回地址的**实际音质**。
                //
                //   实测日志：请求 flac24bit，脚本给了个 m701.music.126.net 地址，
                //   实际是 MP3 —— 不校验就照样播，用户看到「选了高解析无损，
                //   实际还是标准」（反复反馈）。
                //
                //   但网易云的 obj/ 直链是动态路径（如 /obj/wo3...），**看不出格式**，
                //   光靠后缀会误杀真 flac。所以判定顺序是：
                //     1. 返回对象里带 br / quality / type 字段 → 用它的值（最准）
                //     2. 否则看 URL 后缀（.flac / .mp3 / .m4a）
                //     3. 两者都判不出来 → 认为请求成功（不做误杀）
                val declaredByScript = (result.opt("value") as? JSONObject)?.let { obj ->
                    val br = obj.optInt("br", 0)
                    val q = obj.optString("quality").ifBlank { obj.optString("type") }.lowercase()
                    when {
                        br >= 900_000 -> true                       // ≥900kbps 必然无损
                        br in 1..899_999 -> false                   // 低码率必然有损
                        q.contains("flac") || q.contains("lossless") || q.contains("24bit") -> true
                        q.contains("mp3") || q.contains("128") || q.contains("320") -> false
                        else -> null
                    }
                }
                // ★ 优先用**文件头探测**判断真实格式（URL 后缀不可靠）。
                //
                //   实测：网易云 CDN 会给 .flac 后缀但内容是 320k MP3
                //   （会员权限不足时服务端静默降级），光看后缀会误判成无损。
                //   探测发 Range 请求只取前 16 字节，开销可忽略；
                //   网络失败时返回 null，按成功处理，不阻塞播放。
                val lower = got.lowercase()
                val probed = if (wantsLossless) probeAudioFormat(got) else null
                // 存下来给播放页用（ExoPlayer 对 FLAC 给不出 bitrate，只能靠这个判断）
                probed?.let { AudioFormatCache.put(got, it) }
                val looksFlac: Boolean? = declaredByScript ?: when (probed) {
                    "flac" -> true
                    "mp3", "m4a", "ogg" -> false
                    else -> when {
                        // 探测失败才退回后缀判断
                        lower.contains(".flac") -> true
                        lower.contains(".mp3") || lower.contains(".m4a") ||
                            lower.contains(".aac") -> false
                        else -> null
                    }
                }
                if (probed != null) {
                    // 说清「请求档位」与「真实格式」的关系。
                    // atmos/master/sky 本身就是 FLAC 容器，请求它们拿到 flac 是正常的。
                    val note = when {
                        probed == "flac" && q != "flac" &&
                            (q == "atmos" || q == "atmos_plus" || q == "master" ||
                                q == "sky" || q == "jyeffect" || q == "hires" ||
                                q == "24bit" || q == "flac24bit") ->
                            "（真无损；$q 本身以 FLAC 封装，属正常）"
                        probed == "flac" -> "（真无损）"
                        else -> "（有损，非无损档）"
                    }
                    SourceDiagnostics.log("文件头探测：请求 $q → 实际 $probed$note")
                }

                // 所有无损档都要校验：确认拿到的是**有损**才继续下探。
                //
                //   注意：atmos / master / sky 这类档位在洛雪生态里本身就以 flac
                //   为容器（全景声、母带都是 FLAC 封装），所以「请求 atmos 得到 flac」
                //   是**正常且预期**的 —— 只要不是 mp3/m4a 就算成功。
                if (wantsLossless && looksFlac == false) {
                    // 请求 24bit 却确认拿到有损：记下来当兜底，继续往下试
                    val basis = if (declaredByScript != null) "脚本字段" else "URL后缀"
                    SourceDiagnostics.log(
                        "音质不符：请求 $q 实际是有损格式（判定依据=$basis，末尾=${got.takeLast(40)}）"
                    )
                    if (fallbackUrl == null) {
                        fallbackUrl = got
                        fallbackQuality = q
                    }
                    continue
                }

                // ★ 如果和上一档拿到的地址一模一样，说明脚本根本没按 quality 区分，
                //   继续往下试只会浪费时间（日志实测：flac24bit 和 flac 返回同一 URL）。
                if (got == fallbackUrl && fallbackUrl != null) {
                    SourceDiagnostics.log(
                        "音源忽略音质参数（$q 与 $fallbackQuality 返回相同地址），停止下探"
                    )
                    break
                }

                url = got
                usedQuality = q
                if (looksFlac == null && wantsLossless) {
                    SourceDiagnostics.log(
                        "音质未知：请求 $q，地址无格式特征（网易云动态直链），按成功处理"
                    )
                }
            }

            // 所有档位都没给出无损地址时，用那个有损的兜底（总比没歌听好）
            if (url == null && fallbackUrl != null) {
                url = fallbackUrl
                usedQuality = fallbackQuality
                SourceDiagnostics.log("无损不可得，回退到 $fallbackQuality（有损），音质会低于设置")
            }

            if (url != null && usedQuality != normalized) {
                // 说明为什么降级：是脚本自己降的，还是我们下探到的
                val reason = if (usedQuality == normalized) "无需降级"
                else if (chain.indexOf(usedQuality) > 0) "脚本不接受目标档位，已下探到它支持的档位"
                else "脚本自行降级"
                SourceDiagnostics.log(
                    "音质降级：请求 $quality（$normalized）→ 实际使用 $usedQuality（$reason）"
                )
            } else if (url != null && normalized != usedQuality) {
                SourceDiagnostics.log("音质提示：请求 $normalized，脚本返回 $usedQuality")
            }
            url
        }.onFailure {
            // 协程被取消（切歌 / 暂停 / 页面销毁）不是音源的问题，必须原样抛出，
            // 否则会被上层当成"音源不可用"，把这首歌错误地永久降级到网易云。
            if (it is kotlinx.coroutines.CancellationException) throw it
            SourceDiagnostics.log("解析异常：${source.name}/$key ${it.message}")
        }.getOrNull()
    }

    /**
     * 预热：提前把音源脚本加载好，并（可选）预解析某个待播歌曲的地址。
     *
     * 音源启用后歌曲都会走 `lxs://` 惰性解析，而解析链路包含「创建 WebView → 加载页面 →
     * 执行脚本 → 收到 inited → 调 musicUrl（音源内部还有多次 HTTP 重试）」，全部发生在
     * 播放器的加载线程上。App 一启动就预热，可以把这段固定等待从「点击播放时」挪到「进入时」。
     */
    suspend fun warmUp(context: Context, preResolveUri: Uri? = null) {
        val sourceId = SourcePlayback.activeSourceId() ?: return
        val source = runCatching { MusicSourceStore.all(context) }.getOrNull()
            ?.firstOrNull { it.id == sourceId && it.enabled } ?: return

        runCatching { initialize(context, source) }
            .onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                SourceDiagnostics.log("预热失败：${it.message?.take(120)}")
            }

        val uri = preResolveUri ?: return
        val request = parseSourceRequest(uri) ?: return
        val songName = request.musicInfo.optString("name")
        val songId = request.musicInfo.optString("id")
        val cacheKey = "${request.sourceId}:$songId:${request.quality}"
        if (SourceUrlCache.get(cacheKey) != null) return
        if (SourceFallback.isFailed(songId)) return
        // 已有解析在进行时不要抢占，避免把用户真正点播的请求堵在后面
        if (mutex.isLocked) return

        runCatching {
            val url = resolve(context, source, request.musicInfo, request.quality)
            if (url != null) {
                SourceUrlCache.put(cacheKey, url)
                SourceDiagnostics.log("已预热播放地址：$songName")
            }
        }.onFailure {
            // 切歌导致的取消属正常现象，不要吞掉、也不要报错
            if (it is kotlinx.coroutines.CancellationException) throw it
            SourceDiagnostics.log("预热解析异常：${it.message?.take(120)}")
        }
    }

    /** 释放运行器（例如删除了正在使用的音源）。 */
    fun release() {
        runtime?.release()
        runtime = null
        loadedSourceId = null
        lastConfigFingerprint = null
        lastInit = null
        drainInitEvents()
    }

    // ---------------- 内部实现（调用方需持有 mutex） ----------------

    private suspend fun loadLocked(context: Context, source: MusicSource): JSONObject {
        val rt = ensureRuntime(context)
        // ★ 复用判断必须带上**配置指纹**，不能只看 id。
        //
        //   原来只比 rt.loadedSourceId == source.id：用户改了同一个音源的
        //   脚本内容 / 启用状态 / 音质声明后，id 没变 → 直接返回旧的 lastInit，
        //   改动完全不生效。用户只能杀进程重进（会话状态被清空才重新加载）。
        //
        //   指纹 = 脚本体 + 启用状态 + 平台集合 + 声明音质。任一项变了就重新加载。
        val fingerprint = source.configFingerprint()
        if (rt.loadedSourceId == source.id &&
            lastConfigFingerprint == fingerprint &&
            lastInit != null
        ) return lastInit!!

        var failure: Throwable? = null
        // 只尝试一次：重试会让「等待时间」翻倍，用户体感更差
        val attempts = 1
        repeat(attempts) { attempt ->
            drainInitEvents()
            lastError = null
            try {
                withContext(Dispatchers.Main) { rt.load(source) }
                val info = awaitInit()
                lastInit = info
                loadedSourceId = source.id
                lastConfigFingerprint = fingerprint
                SourceDiagnostics.log(
                    "音源已就绪：${source.name} 平台=${source.platforms.keys.joinToString(",").ifBlank { "无" }}" +
                        "（inited 声明=${info.declaredPlatformKeys()}）"
                )
                return info
            } catch (e: Throwable) {
                failure = e
                // 首次失败会直接重跑一次脚本（不 reload 页面，避免脚本被执行两次）
            }
        }
        val summary = rt.diagnosticsSummary()
        // 两次都失败：销毁当前运行器，下次调用会用当前 Activity 重建（自愈）
        val dying = runtime
        release()
        withContext(Dispatchers.Main) { runCatching { dying?.webView?.destroy() } }
        throw IllegalStateException(
            "音源未能启动：${failure?.message ?: "未知错误"}\n诊断：$summary"
        )
    }

    /**
     * 等待 inited。若脚本先发了一次没有音源声明的 inited（例如需要先拉远程配置），
     * 会再等一小段时间，取后续带声明的那个。
     */
    private suspend fun awaitInit(): JSONObject {
        // 6 秒拿不到 inited 就放弃（原先 20 秒，用户要干等）
        val deadline = System.currentTimeMillis() + 6_000
        var fallback: JSONObject? = null
        var firstAt = 0L
        while (true) {
            lastError?.let { throw IllegalStateException(it) }
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0) break
            val info = try {
                withTimeout(remaining) { initEvents.receive() }
            } catch (e: TimeoutCancellationException) {
                break
            }
            if (fallback == null) firstAt = System.currentTimeMillis()
            if (info.declaresSources()) return info
            fallback = info
            // 已收到 inited 但没声明音源：给脚本 6 秒补发时间
            if (System.currentTimeMillis() - firstAt > 2_000) break
        }
        fallback?.let { return it }
        throw IllegalStateException("未收到 inited 事件（脚本可能执行失败）")
    }

    private fun drainInitEvents() {
        while (initEvents.tryReceive().isSuccess) { /* 丢弃上一次加载残留的事件 */ }
    }

    private suspend fun ensureRuntime(context: Context): LxWebRuntime {
        runtime?.let { return it }
        val app = context.applicationContext
        val activity = findActivity(context)
        return withContext(Dispatchers.Main) {
            runtime ?: LxWebRuntime(
                // 用 applicationContext 创建，避免长期持有 Activity；再挂到窗口上，
                // 部分 ROM 的 WebView 在未挂载窗口时不会执行页面脚本。
                webView = WebView(app).also { view ->
                    activity?.let {
                        runCatching { it.addContentView(view, ViewGroup.LayoutParams(1, 1)) }
                    }
                },
                onInitialized = { info -> initEvents.trySend(info) },
                onResult = { value -> pending?.complete(value) },
                onError = { message ->
                    lastError = message
                    pending?.completeExceptionally(IllegalStateException(message))
                }
            ).also { runtime = it }
        }
    }

    private suspend fun call(
        rt: LxWebRuntime,
        action: String,
        sourceKey: String,
        info: JSONObject,
        timeoutMs: Long = 8_000L
    ): JSONObject {
        val deferred = CompletableDeferred<JSONObject>()
        pending = deferred
        withContext(Dispatchers.Main) { rt.request(action, sourceKey, info) }
        return try {
            withTimeout(timeoutMs) { deferred.await() }
        } finally {
            pending = null
        }
    }

    private fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    private fun normalizeList(value: Any?): List<JSONObject> = when (value) {
        is JSONArray -> (0 until value.length()).mapNotNull { value.optJSONObject(it) }
        is JSONObject -> normalizeList(
            value.optJSONArray("list") ?: value.optJSONArray("data") ?: value.optJSONArray("songs")
        )
        else -> emptyList()
    }

    private fun extractUrl(value: Any?): String? = when (value) {
        is String -> value.takeIf { it.startsWith("http") }
        is JSONObject -> value.optString("url").ifBlank { value.optString("data") }.takeIf { it.startsWith("http") }
        else -> null
    }
}

/**
 * 聚合音源的平台偏好顺序。
 *
 * 「跟随歌曲来源」拿不到时按这个顺序找：wy（网易云）在最前，
 * 因为本 App 的曲库来自网易云，用 wy 解析匹配度最高。
 */
private val PREFERRED_SOURCE_KEYS = listOf("wy", "tx", "kw", "kg", "mg", "qs")

/**
 * 探测音频直链的**真实格式**（读文件头 4 字节）。
 *
 * 为什么需要：网易云 CDN 会给 `.flac` 后缀但实际内容是 160k/320k MP3
 * （会员权限不足时服务端静默降级），光看 URL 后缀完全不可靠。
 * 只有读文件头才能确认：
 *   - `fLaC`        → 真 FLAC
 *   - `ID3` / 0xFFxx → MP3
 *   - `OggS`        → Ogg/Opus
 *   - `ftyp`        → M4A/AAC
 *
 * 只发 Range 请求取前 4 字节，开销极小。
 * 失败（网络问题）返回 null，调用方按成功处理，不阻塞播放。
 */
suspend fun probeAudioFormat(url: String): String? = withContext(kotlinx.coroutines.Dispatchers.IO) {
    runCatching {
        val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Range", "bytes=0-15")
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
            )
            connectTimeout = 4000
            readTimeout = 4000
        }
        try {
            conn.inputStream.use { input ->
                val head = ByteArray(16)
                val read = input.read(head)
                if (read < 4) return@runCatching null
                when {
                    // fLaC
                    head[0] == 0x66.toByte() && head[1] == 0x4C.toByte() &&
                        head[2] == 0x61.toByte() && head[3] == 0x43.toByte() -> "flac"
                    // ID3（MP3 带标签）
                    head[0] == 0x49.toByte() && head[1] == 0x44.toByte() &&
                        head[2] == 0x33.toByte() -> "mp3"
                    // MP3 帧同步 0xFF 0xEx/0xFx
                    head[0] == 0xFF.toByte() &&
                        (head[1].toInt() and 0xE0) == 0xE0 -> "mp3"
                    // OggS
                    head[0] == 0x4F.toByte() && head[1] == 0x67.toByte() &&
                        head[2] == 0x67.toByte() && head[3] == 0x53.toByte() -> "ogg"
                    // ftyp（M4A/AAC，位置 4~7）
                    head[4] == 0x66.toByte() && head[5] == 0x74.toByte() &&
                        head[6] == 0x79.toByte() && head[7] == 0x70.toByte() -> "m4a"
                    else -> "unknown"
                }
            }
        } finally {
            runCatching { conn.disconnect() }
        }
    }.getOrNull()
}
