package com.rcmiku.music.ui.components

import android.content.Context
import android.net.Uri
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * 用户导入的自定义字体（**支持多个**）。
 *
 * 存储结构：
 * ```
 * files/fonts/
 *   f_<id>.ttf      每个导入的字体一个文件
 *   manifest.json   字体清单（id / 显示名 / 文件名）
 * ```
 *
 * 为什么自己维护 manifest 而不是扫目录：
 *   文件名是内部 id，无法还原用户看到的名字（如「站酷快乐体」）；
 *   而 zip 内的原始文件名恰好是很好的显示名，导入时记下来即可。
 *
 * 注意 `content://` 是临时授权：只在本次选择期间可读，
 * 所以**必须先复制**到私有目录，不能直接把 content Uri 交给 Font。
 */
object CustomFontStore {

    /** 单个字体文件上限（正常中文字体 2~20MB，超过 64MB 基本是异常包） */
    private const val MAX_FONT_BYTES = 64L * 1024 * 1024

    /** 一个已导入的字体。 */
    data class Entry(
        val id: String,
        /** 展示名（来自原文件名或 zip 内文件名，已去扩展名） */
        val displayName: String,
        val fileName: String,
        val sizeBytes: Long,
    )

    private fun dir(context: Context): File =
        File(context.filesDir, "fonts").apply { if (!exists()) mkdirs() }

    private fun manifest(context: Context): File = File(dir(context), "manifest.json")

    // ─────────────────────────── 清单读写 ───────────────────────────

    /** 读取全部已导入字体。 */
    fun list(context: Context): List<Entry> {
        val f = manifest(context)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val fileName = o.optString("fileName").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val file = File(dir(context), fileName)
                // 文件被删/损坏时直接从清单剔除，避免界面留一条死项
                if (!file.exists() || file.length() <= 0) return@mapNotNull null
                Entry(
                    id = id,
                    displayName = o.optString("name").ifBlank { "未命名字体" },
                    fileName = fileName,
                    sizeBytes = file.length()
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun writeManifest(context: Context, list: List<Entry>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { e ->
                arr.put(JSONObject().apply {
                    put("id", e.id)
                    put("name", e.displayName)
                    put("fileName", e.fileName)
                })
            }
            manifest(context).writeText(arr.toString())
        }
    }

    private fun fileOf(context: Context, id: String): File? =
        list(context).firstOrNull { it.id == id }?.let { File(dir(context), it.fileName) }

    // ─────────────────────────── 导入 / 删除 ───────────────────────────

    /**
     * 导入字体文件或字体压缩包（zip）。
     *
     * @param preferredName 显示名；为空时优先取 zip 内的字体文件名
     * @return 成功返回新增的 Entry，失败返回 null（原因见 logcat tag=CustomFont）
     */
    fun import(context: Context, uri: Uri, preferredName: String? = null): Entry? = runCatching {
        val tmp = File(dir(context), "importing.tmp")
        val opened = context.contentResolver.openInputStream(uri)?.use { input ->
            tmp.outputStream().use { output -> input.copyTo(output) }
            true
        } ?: false
        if (!opened || tmp.length() <= 0) {
            tmp.delete()
            log("导入失败：无法读取文件或文件为空")
            return null
        }

        // ① 若是 zip 先解包取字体（网上字体几乎都打包成 zip）
        val fromZipName = extractFontFromZipIfNeeded(tmp)

        // ② 落盘前必须验证是真字体，否则 Compose 渲染阶段会抛
        //    IllegalStateException: Could not load font 而崩
        if (!isUsableFont(tmp)) {
            tmp.delete()
            log("导入失败：不是有效字体（zip 内也未找到字体）")
            return null
        }

        // ③ 落盘
        val id = "f_" + System.currentTimeMillis()
        val fileName = "$id.${detectExt(tmp)}"
        val target = File(dir(context), fileName)
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }

        // ④ 显示名：用户指定 > zip 内文件名 > 序号兜底
        val name = preferredName?.trim()?.takeIf { it.isNotBlank() }
            ?: fromZipName?.takeIf { it.isNotBlank() }
            ?: "字体 ${list(context).size + 1}"

        val entry = Entry(id, name, fileName, target.length())
        writeManifest(context, list(context) + entry)
        log("已导入字体：$name（${entry.sizeBytes / 1024} KB）")
        entry
    }.getOrNull()

    /** 删除指定字体。 */
    fun remove(context: Context, id: String): Boolean = runCatching {
        val all = list(context)
        val target = all.firstOrNull { it.id == id }
        if (target != null) {
            val f = File(dir(context), target.fileName)
            f.delete()
            cached.keys.removeAll { it.startsWith(f.absolutePath) }
            writeManifest(context, all.filterNot { it.id == id })
        }
        true
    }.getOrDefault(false)

    /** 清空全部自定义字体。 */
    fun clearAll(context: Context): Boolean = runCatching {
        list(context).forEach { File(dir(context), it.fileName).delete() }
        manifest(context).delete()
        cached.clear()
        true
    }.getOrDefault(false)

    // ─────────────────────────── 加载 ───────────────────────────

    /**
     * 取得指定字体的 FontFamily；不存在或加载失败返回 null。
     *
     * ★ 加载前再校验一次：给「私有目录里已有的坏文件」兜底
     *   （旧版本可能把 zip 导进来、或文件后来损坏）。
     *   直接交给 Font() 会在渲染阶段抛异常，导致歌词页闪退。
     */
    fun fontFamily(context: Context, id: String): FontFamily? {
        val f = fileOf(context, id) ?: return null
        if (!f.exists() || f.length() <= 0) return null
        val key = f.absolutePath + "@" + f.lastModified()
        cached[key]?.let { return it }
        if (!isUsableFont(f)) {
            log("字体文件无效，已忽略：${f.name}")
            return null
        }
        return runCatching {
            val family = FontFamily(
                Font(file = f, weight = FontWeight.Normal, style = FontStyle.Normal)
            )
            rememberFont(key, family)
            family
        }.getOrNull()
    }

    /** 已占用空间合计。 */
    fun totalSizeBytes(context: Context): Long = list(context).sumOf { it.sizeBytes }

    // ─────────────────────────── 内部工具 ───────────────────────────

    /**
     * 若是 zip，提取第一个字体文件覆盖到同一路径。
     * @return zip 内字体文件名（用于显示名），非 zip 或无字体时 null
     */
    private fun extractFontFromZipIfNeeded(target: File): String? {
        if (!isZipFile(target)) return null
        return runCatching {
            val out = File(target.parentFile, "extracted.tmp")
            var name: String? = null
            java.util.zip.ZipFile(target).use { zip ->
                val fontEntry = zip.entries().asSequence()
                    .filter { !it.isDirectory }
                    .filter { e ->
                        val n = e.name.lowercase()
                        n.endsWith(".ttf") || n.endsWith(".otf") || n.endsWith(".ttc")
                    }
                    .firstOrNull()
                if (fontEntry != null && fontEntry.size <= MAX_FONT_BYTES) {
                    zip.getInputStream(fontEntry).use { input ->
                        out.outputStream().use { output ->
                            val buf = ByteArray(8192)
                            var written = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                written += n
                                if (written > MAX_FONT_BYTES) break
                                output.write(buf, 0, n)
                            }
                        }
                    }
                    if (out.length() > 0) {
                        name = fontEntry.name.substringAfterLast('/').substringBeforeLast('.')
                        target.delete()
                        out.renameTo(target)
                    } else {
                        out.delete()
                    }
                }
            }
            name
        }.getOrNull()
    }

    private fun detectExt(f: File): String = runCatching {
        val head = ByteArray(4)
        var read = 0
        f.inputStream().use { input -> read = input.read(head) }
        if (read != 4) return@runCatching "ttf"
        when (String(head, Charsets.US_ASCII)) {
            "ttcf" -> "ttc"
            "OTTO", "typ1" -> "otf"
            else -> "ttf"
        }
    }.getOrDefault("ttf")

    private fun isZipFile(f: File): Boolean {
        return try {
            val head = ByteArray(4)
            f.inputStream().use { input -> if (input.read(head) != 4) return false }
            head[0].toInt() == 0x50 && head[1].toInt() == 0x4B &&
                head[2].toInt() == 0x03 && head[3].toInt() == 0x04
        } catch (t: Throwable) {
            false
        }
    }

    private fun isUsableFont(f: File): Boolean {
        if (!looksLikeFontMagic(f)) return false
        return runCatching { android.graphics.Typeface.createFromFile(f) != null }
            .getOrDefault(false)
    }

    private fun looksLikeFontMagic(f: File): Boolean {
        return try {
            val head = ByteArray(4)
            var read = 0
            f.inputStream().use { input -> read = input.read(head) }
            if (read != 4) return false
            val ascii = String(head, Charsets.US_ASCII)
            when {
                head[0].toInt() == 0x00 && head[1].toInt() == 0x01 &&
                    head[2].toInt() == 0x00 && head[3].toInt() == 0x00 -> true
                ascii == "true" -> true
                ascii == "OTTO" -> true
                ascii == "typ1" -> true
                ascii == "ttcf" -> true
                else -> false
            }
        } catch (t: Throwable) {
            false
        }
    }

    private fun log(msg: String) {
        runCatching { android.util.Log.w("CustomFont", msg) }
    }

    /**
     * 字体族缓存。
     *
     * ★ 加上限：原来是 ConcurrentHashMap 无界增长 ——
     *   用户每导入/切换一个字体就往里塞一个 FontFamily，
     *   长期使用（尤其反复试字体）会一直涨，且 FontFamily 持有 Typeface 原生内存。
     *   字体实际用到的就那么几个，超过 8 个就整体清空重来（字体文件在磁盘上，重建很快）。
     */
    private val cached = ConcurrentHashMap<String, FontFamily>()
    private const val CACHE_LIMIT = 8

    private fun rememberFont(id: String, family: FontFamily): FontFamily {
        if (cached.size >= CACHE_LIMIT && !cached.containsKey(id)) {
            cached.clear()
        }
        cached[id] = family
        return family
    }
}
