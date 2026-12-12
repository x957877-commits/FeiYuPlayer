package com.rcmiku.music.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 音源解析过程的诊断日志（内存环形缓冲），可在音源页查看/复制。 */
object SourceDiagnostics {

    private const val MAX = 300
    private val logs = java.util.Collections.synchronizedList(mutableListOf<String>())
    private val format = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    fun log(message: String) {
        val line = "${format.format(Date())}  $message"
        synchronized(logs) {
            if (logs.size >= MAX) logs.removeAt(0)
            logs.add(line)
        }
    }

    fun snapshot(): List<String> = synchronized(logs) { logs.toList() }

    fun clear() = synchronized(logs) { logs.clear() }
}

/**
 * 解析结果缓存。音源返回的直链通常有有效期，这里按 TTL 缓存，
 * 避免每次 seek / 切换都重新走一遍 JS（那样很慢且可能被限流）。
 */
/**
 * 记录每个音源地址的**真实音频格式**（文件头探测结果）。
 *
 * 为什么需要：ExoPlayer 解码 FLAC 时 bitrate 恒为 -1（VBR 不计算），
 * 播放页拿不到码率也判断不出无损。但解析阶段我们已经用
 * probeAudioFormat 读过文件头，那个结论是准的 —— 存下来给 UI 用。
 *
 * key = url，value = flac / mp3 / m4a / ogg / unknown
 */
object AudioFormatCache {
    private const val MAX = 64
    private val entries = LinkedHashMap<String, String>()

    fun put(url: String, format: String) = synchronized(entries) {
        if (url.isBlank()) return@synchronized
        entries[url] = format
        // 上限保护：超过就淘汰最旧的
        while (entries.size > MAX) {
            val first = entries.keys.firstOrNull() ?: break
            entries.remove(first)
        }
    }

    fun get(url: String?): String? = synchronized(entries) {
        if (url.isNullOrBlank()) null else entries[url]
    }

    fun clear() = synchronized(entries) { entries.clear() }
}

object SourceUrlCache {

    private const val DEFAULT_TTL_MS = 10 * 60 * 1000L
    private val entries = LinkedHashMap<String, Pair<String, Long>>()

    fun get(key: String): String? = synchronized(entries) {
        val item = entries[key] ?: return null
        if (item.second < System.currentTimeMillis()) {
            entries.remove(key)
            null
        } else item.first
    }

    fun put(key: String, url: String, ttlMs: Long = DEFAULT_TTL_MS) = synchronized(entries) {
        if (entries.size > 200) entries.remove(entries.keys.first())
        entries[key] = url to (System.currentTimeMillis() + ttlMs)
    }

    fun clear() = synchronized(entries) { entries.clear() }

    /** 当前缓存的直链条数（缓存管理页展示用）。 */
    fun size(): Int = synchronized(entries) { entries.size }
}

/**
 * 记录「用音源解析/播放失败」的歌曲。
 *
 * 音源返回的地址可能 403 或是不支持的加密格式，如果不记住，下次播放还会再拿到同样的坏地址。
 * 标记后该歌曲直接走网易云官方接口（有会员就正常播放）。
 */
object SourceFallback {

    /** 标记有效期：过期后允许再次尝试音源，避免一次偶发失败就把歌曲永久判死。 */
    private const val TTL_MS = 5 * 60 * 1000L

    private val failed = java.util.Collections.synchronizedMap(mutableMapOf<String, Long>())

    /** 条目上限：超过就整体清空，防止长期使用后无限增长。 */
    private const val MAX_ENTRIES = 200

    fun mark(songId: String) {
        if (songId.isBlank()) return
        synchronized(failed) {
            // ★ 上限保护：歌曲数量大时，过期的失败标记会一直堆着
            //   （原来只在 isFailed 被调用时才顺手清理那一条）。
            if (failed.size >= MAX_ENTRIES) {
                val now = System.currentTimeMillis()
                failed.entries.removeAll { now - it.value > TTL_MS }
                // 清完还超，说明短期内大量失败，直接清空重来
                if (failed.size >= MAX_ENTRIES) failed.clear()
            }
            failed[songId] = System.currentTimeMillis()
        }
    }

    fun isFailed(songId: String): Boolean {
        if (songId.isBlank()) return false
        val markedAt = synchronized(failed) { failed[songId] } ?: return false
        if (System.currentTimeMillis() - markedAt > TTL_MS) {
            synchronized(failed) { failed.remove(songId) }
            return false
        }
        return true
    }

    fun clear() = synchronized(failed) { failed.clear() }
}
