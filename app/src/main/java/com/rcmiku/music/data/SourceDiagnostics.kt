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

    fun mark(songId: String) {
        if (songId.isNotBlank()) failed[songId] = System.currentTimeMillis()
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
