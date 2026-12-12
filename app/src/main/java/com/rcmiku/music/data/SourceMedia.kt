package com.rcmiku.music.data

import android.net.Uri
import android.util.Base64
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import org.json.JSONObject
import kotlin.math.abs

private const val SOURCE_SCHEME = "lxs"
private const val INFO_PARAM = "info"
private const val QUALITY_PARAM = "q"

/**
 * 外部音源歌曲被编码成 `lxs://<sourceId>/<songId>?info=<base64>&q=<quality>`。
 *
 * 真实播放地址不在入队时解析（会阻塞且很快过期），而是在 ExoPlayer 取数据时由
 * [com.rcmiku.music.playback.PlaybackService] 通过 [MusicSourceResolver] 惰性解析，
 * 因此上一首/下一首与队列都能正常工作。
 */
fun sourceUri(sourceId: String, songId: String, musicInfo: JSONObject, quality: String): Uri {
    val info = Base64.encodeToString(
        musicInfo.toString().toByteArray(Charsets.UTF_8),
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    )
    return Uri.Builder()
        .scheme(SOURCE_SCHEME)
        .authority(sourceId)
        .appendPath(songId)
        .appendQueryParameter(INFO_PARAM, info)
        .appendQueryParameter(QUALITY_PARAM, quality)
        .build()
}

/** 用音源信息构建一个 MediaItem（metadata 由调用方给出，保证队列/歌词等信息完整）。 */
fun sourceMediaItem(
    sourceId: String,
    mediaId: String,
    songId: String,
    musicInfo: JSONObject,
    metadata: MediaMetadata,
    quality: String
): MediaItem = MediaItem.Builder()
    .setUri(sourceUri(sourceId, songId, musicInfo, quality))
    .setMediaId(mediaId)
    .setMediaMetadata(metadata)
    .build()

/**
 * 搜索结果直接播放时的便捷重载。
 *
 * 注意：播放器的若干处逻辑（收藏、歌词、进度记录）假定 `mediaId` 是数字，
 * 所以这里优先用音源返回的数字 id，取不到时生成一个稳定的负数 id（避免与网易云 id 冲突）。
 */
fun sourceMediaItem(
    source: MusicSource,
    musicInfo: JSONObject,
    title: String,
    artist: String,
    artwork: String?,
    quality: String = "320k"
): MediaItem {
    val songId = musicInfo.optString("id")
        .ifBlank { musicInfo.optString("songmid") }
        .ifBlank { musicInfo.optString("hash") }
        .ifBlank { title }
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setArtworkUri(artwork?.takeIf { it.startsWith("http") }?.let(Uri::parse))
        .build()
    return sourceMediaItem(
        sourceId = source.id,
        mediaId = syntheticMediaId(source.id, songId).toString(),
        songId = songId,
        musicInfo = musicInfo,
        metadata = metadata,
        quality = quality
    )
}

/** 优先使用可解析为正数的歌曲 id，否则生成稳定的负数 id。 */
fun syntheticMediaId(sourceId: String, songId: String): Long {
    songId.toLongOrNull()?.let { if (it > 0) return it }
    val hashed = (sourceId + ":" + songId).hashCode().toLong()
    val safe = if (hashed == Long.MIN_VALUE) 1L else abs(hashed).coerceAtLeast(1L)
    return -safe
}

data class SourceRequest(val sourceId: String, val musicInfo: JSONObject, val quality: String)

/** 解析外部音源 URI；不是音源 URI 时返回 null。 */
fun parseSourceRequest(uri: Uri): SourceRequest? {
    if (uri.scheme != SOURCE_SCHEME) return null
    val sourceId = uri.authority ?: return null
    val rawInfo = uri.getQueryParameter(INFO_PARAM) ?: return null
    val info = runCatching {
        JSONObject(
            String(
                Base64.decode(rawInfo, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
                Charsets.UTF_8
            )
        )
    }.getOrNull() ?: return null
    return SourceRequest(sourceId, info, uri.getQueryParameter(QUALITY_PARAM) ?: "320k")
}
