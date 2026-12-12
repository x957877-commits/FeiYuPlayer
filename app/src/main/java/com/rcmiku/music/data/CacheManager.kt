package com.rcmiku.music.data

import android.content.Context
import coil3.SingletonImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 缓存管理。
 *
 * App 里有几处会长期占用磁盘的缓存，这里统一暴露「查看占用 + 清理」：
 *  - 图片缓存：Coil 的磁盘缓存（封面、头像等），上限 512MB，位于 cacheDir/coil
 *  - 临时缓存：cacheDir 下除图片缓存之外的内容（如登录 WebView、网络临时文件）
 *  - 音源直链缓存：内存中的播放地址缓存（清理后下次播放会重新向音源解析）
 *
 * 说明：已下载的歌曲**不在这里** —— 那是用户的正式文件，只能在「我的下载」里删除。
 */
object CacheManager {

    data class Usage(
        /** 图片缓存（Coil 磁盘缓存）字节数 */
        val imageBytes: Long = 0L,
        /** 其余临时缓存字节数 */
        val tempBytes: Long = 0L,
        /** 内存中的音源直链缓存条数 */
        val sourceUrlCount: Int = 0
    ) {
        val totalBytes: Long get() = imageBytes + tempBytes
    }

    /**
     * 应用新的缓存上限（用户改设置后调用）。
     *
     * Coil 的 ImageLoader 是单例、容量不可变，所以这里**重建**它：
     *   1. 清空当前 MemoryCache（旧 loader 的内存缓存直接释放）
     *   2. 用新上限构建新 loader 并通过 setSafe 替换单例
     * 磁盘缓存会保留（只改上限），用户不会丢失已缓存的图片。
     *
     * @param memMb 内存缓存上限（MB）
     * @param diskMb 磁盘缓存上限（MB）
     */
    suspend fun applyCacheLimits(
        context: Context,
        memMb: Long,
        diskMb: Long,
    ) = withContext(Dispatchers.Main) {
        runCatching {
            val old = SingletonImageLoader.get(context)
            // 先释放旧的内存缓存，否则新旧两份同时占着
            old.memoryCache?.clear()

            val app = context.applicationContext as com.rcmiku.music.JetMeloApp
            val fresh = app.buildImageLoader(context, memMb, diskMb)
            SingletonImageLoader.setSafe { fresh }
        }
    }

    /** 统计各部分占用。 */
    suspend fun usage(context: Context): Usage = withContext(Dispatchers.IO) {
        val coilDir = File(context.cacheDir, "coil")
        val imageBytes = runCatching { SingletonImageLoader.get(context).diskCache?.size ?: 0L }
            .getOrDefault(0L)
            .takeIf { it > 0L }
            ?: dirSize(coilDir)
        // cacheDir 总量减去图片缓存，避免把 Coil 的占用重复计算两次
        val total = dirSize(context.cacheDir)
        Usage(
            imageBytes = imageBytes,
            tempBytes = (total - imageBytes).coerceAtLeast(0L),
            sourceUrlCount = SourceUrlCache.size()
        )
    }

    /** 清空图片缓存（内存 + 磁盘）。 */
    suspend fun clearImageCache(context: Context) = withContext(Dispatchers.IO) {
        runCatching {
            val loader = SingletonImageLoader.get(context)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }
        // 兜底：个别情况下 diskCache 不可用（例如已 shutdown），直接删目录
        runCatching { File(context.cacheDir, "coil").deleteRecursively() }
        Unit
    }

    /**
     * 清空临时缓存。
     *
     * 只删 cacheDir 下的内容（系统可随时回收，删掉不会丢用户数据），
     * 不碰 filesDir / externalFilesDir —— 已下载歌曲的封面与歌词存在后者里。
     */
    suspend fun clearTempCache(context: Context) = withContext(Dispatchers.IO) {
        runCatching {
            context.cacheDir.listFiles()?.forEach { child ->
                runCatching { child.deleteRecursively() }
            }
        }
        Unit
    }

    /** 清空内存中的音源直链缓存（下次播放会重新解析）。 */
    fun clearSourceUrlCache() {
        SourceUrlCache.clear()
    }

    private fun dirSize(dir: File): Long = runCatching {
        if (!dir.exists()) return@runCatching 0L
        dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)

    /** 把字节数格式化成 "12.3 MB" 这样的可读文本。 */
    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = listOf("B", "KB", "MB", "GB")
        var value = bytes.toDouble()
        var index = 0
        while (value >= 1024 && index < units.lastIndex) {
            value /= 1024
            index++
        }
        return if (index == 0) "${bytes} B"
        else String.format(java.util.Locale.US, "%.1f %s", value, units[index])
    }
}
