package com.rcmiku.music.extensions

import android.net.Uri
import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.rcmiku.music.data.SourcePlayback
import com.rcmiku.music.data.sourceMediaItem
import com.rcmiku.ncmapi.api.player.PlayerApi
import com.rcmiku.ncmapi.api.player.SongLevel
import com.rcmiku.ncmapi.model.CloudSong
import com.rcmiku.ncmapi.model.Radio
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.utils.json
import org.json.JSONObject

/** 把网易云歌曲信息转成洛雪音源需要的 musicInfo 结构。 */
private fun Song.toSourceMusicInfo(): JSONObject = JSONObject().apply {
    put("id", id)
    put("songmid", id)
    // ★ 声明歌曲来源平台。
    //   聚合音源的 platforms 里第一个通常是 tx（QQ音乐），
    //   若不加这个字段，解析时永远拿 tx 去查一首网易云的歌 ——
    //   后端要么查不到、要么报"获取歌曲信息失败"（用户日志确认）。
    //   有了 source=wy，解析侧就能优先走 wx/wy 那一路后端。
    put("source", "wy")
    put("name", name)
    put("singer", ar.joinToString("/") { it.name })
    put("albumName", al.name)
    put("album", al.name)
    put("duration", dt / 1000)
    put("pic", al.picUrl)
    // 关键：把付费标记带过去。VIP/付费曲目网易云官方给不出地址，只能依赖音源，
    // 因此播放侧要对这类曲目放宽等待时间，不能和免费曲目一样超时就放弃。
    put("fee", fee)
}

private fun Song.metadata(): MediaMetadata {
    val song = this
    return MediaMetadata.Builder()
        .setArtist(ar.joinToString("/") { it.name })
        .setTitle(name)
        .setArtworkUri(al.picUrl.toUri())
        .setExtras(Bundle().apply { putString("song", json.encodeToString(Song.serializer(), song)) })
        .build()
}

private fun Song.toPlayableMediaItem(): MediaItem {
    // 开启「音源解析播放」后，歌曲改为交给洛雪音源解析播放地址（失败会自动回退网易云）
    val sourceId = SourcePlayback.activeSourceId()
    return if (sourceId != null) {
        sourceMediaItem(
            sourceId = sourceId,
            mediaId = id.toString(),
            songId = id.toString(),
            musicInfo = toSourceMusicInfo(),
            metadata = metadata(),
            quality = SourcePlayback.quality
        )
    } else {
        MediaItem.Builder()
            .setUri(id.toString())
            .setMediaId(id.toString())
            .setMediaMetadata(metadata())
            .build()
    }
}

fun Song.toMediaItem(): MediaItem = toPlayableMediaItem()

fun List<Song>.toMediaItemList(): List<MediaItem> = map { it.toPlayableMediaItem() }

fun List<CloudSong>.toCloudSongMediaItemList(uid: Long) =
    this.map { cloudSong ->
        MediaItem.Builder()
            .setUri("${cloudSong.simpleSong.id}_$uid")
            .setMediaId(cloudSong.simpleSong.id.toString())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setArtist(cloudSong.artist)
                    .setTitle(cloudSong.simpleSong.name)
                    .setArtworkUri(cloudSong.simpleSong.al.picUrl.toUri())
                    .build()
            )
            .build()
    }

fun List<Radio>.toRadioMediaItemList() =
    this.map { radio ->
        MediaItem.Builder()
            .setUri(radio.mainSong.id.toString())
            .setMediaId(radio.mainSong.id.toString())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setArtist(radio.mainSong.ar.joinToString("/") { it.name })
                    .setTitle(radio.mainSong.name)
                    .setArtworkUri(radio.coverUrl.toUri())
                    .build()
            )
            .build()
    }

suspend fun updateMediaItemUri(songId: String, songLevel: SongLevel): Uri? {
    return PlayerApi.songPlayUrlV1(songId, songLevel = songLevel)
        .getOrNull()?.data?.firstOrNull()?.url?.toUri()
}

/**
 * 应用内**显示用**的标题。
 *
 * 对外广播歌词会把 MediaSession 的标题改成当前歌词行（这样通知栏/锁屏/蓝牙
 * 才能显示正在唱的那句）。但那个 metadata 是应用内 UI 也在读的同一份，
 * 于是播放页、迷你条、队列里的歌名都会被歌词顶掉。
 *
 * 解决：广播时把原始歌名存进 extras["originalTitle"]，
 * 应用内一律走这个扩展取标题，优先用原始歌名；
 * 通知栏则由系统读 metadata.title（依然是歌词）。
 */
/**
 * 应用内**显示用**标题。
 *
 * 对外广播歌词会把 MediaSession 的标题改成当前歌词行（通知栏/锁屏/蓝牙要显示它），
 * 但那份 metadata 应用内 UI 也在读，会导致播放页、迷你条、队列里的歌名被歌词顶掉。
 *
 * 解决：广播时把原始歌名存进 extras["originalTitle"]，
 * 应用内一律用这个扩展取标题（优先原始歌名）；通知栏仍读 metadata.title（歌词）。
 */
val androidx.media3.common.MediaItem.displayTitle: String
    get() {
        val orig: String? = mediaMetadata.extras?.getString("originalTitle")
        if (!orig.isNullOrEmpty()) return orig
        return mediaMetadata.title?.toString() ?: ""
    }

val androidx.media3.common.MediaMetadata.displayTitle: String
    get() {
        val orig: String? = extras?.getString("originalTitle")
        if (!orig.isNullOrEmpty()) return orig
        return title?.toString() ?: ""
    }
