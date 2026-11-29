package com.rcmiku.music.extensions

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.rcmiku.music.constants.currentPlayMediaIdKey
import com.rcmiku.music.utils.SongListUtil
import com.rcmiku.music.utils.dataStore
import com.rcmiku.music.utils.get
import com.rcmiku.ncmapi.model.CloudSong
import com.rcmiku.ncmapi.model.Radio
import com.rcmiku.ncmapi.model.Song
import kotlinx.coroutines.flow.MutableStateFlow

internal val Player.currentMediaItems: List<MediaItem>
    get() {
        return List(mediaItemCount, ::getMediaItemAt)
    }

internal val cacheSongs: MutableStateFlow<List<Song>?> = MutableStateFlow(null)

fun Player.init(context: Context) {
    // 已经恢复过播放列表就直接返回：dataStore 读取是阻塞的，且 setContent 会频繁重组，
    // 不提前返回会在主线程反复做同步 IO。
    if (currentMediaItems.isNotEmpty()) return
    val currentPlayMediaId = context.dataStore[currentPlayMediaIdKey]
    SongListUtil.loadSongList()?.toMediaItemList()?.let { playlist ->
        if (currentMediaItems.isEmpty()) {
            setMediaItems(playlist)
            val index =
                currentMediaItems.indexOfFirst { it.mediaId == currentPlayMediaId.toString() }
            if (index != -1)
                seekToDefaultPosition(index)
            prepare()
        }
    }
}

fun Player.setPlaylist(songs: List<Song>) {
    if (cacheSongs.value != songs) {
        cacheSongs.value = songs
        setMediaItems(songs.toMediaItemList())
        // ★ setMediaItems 之后必须 prepare()：
        //   Media3 的 currentMediaItems / currentMediaItemIndex 要等 prepare 后才反映新队列。
        //   之前这里没调，紧接着调用方再 playMediaAtId() 时，
        //   playMediaAtId 内部会按**旧队列**的 currentMediaItems 去查索引，
        //   于是「封面/标题显示新队列第一首，实际播的却是旧队列同一位置那首」
        //   —— 这就是「心动模式封面与实际播放不一致」的根因。
        //   （playMediaAtId 里虽然也会调 prepare，但它是先查索引再 prepare，顺序反了。）
        prepare()
        SongListUtil.saveSongList(songs)
    }
}

fun Player.setCloudSongPlaylist(uid: Long, cloudSongs: List<CloudSong>) {
    cacheSongs.value = null
    setMediaItems(cloudSongs.toCloudSongMediaItemList(uid = uid))
}

fun Player.setRadioPlaylist(radio: List<Radio>) {
    cacheSongs.value = null
    setMediaItems(radio.toRadioMediaItemList())
}

fun Player.addSong(song: Song) {
    if (nextMediaItemIndex != C.INDEX_UNSET) {
        val songIndex = currentMediaItems.indexOfFirst { it.mediaId == song.id.toString() }
        if (songIndex != -1) {
            playMediaAt(songIndex)
        } else {
            addMediaItem(nextMediaItemIndex, song.toMediaItem())
            playMediaAt(nextMediaItemIndex)
            SongListUtil.saveSong(song, nextMediaItemIndex)
        }
    } else {
        setMediaItem(song.toMediaItem())
        playMediaAt()
        SongListUtil.saveSong(song)
    }
}

fun Player.addToPlaylist(song: Song) {
    if (currentMediaItems.isNotEmpty()) {
        val songIndex = currentMediaItems.indexOfFirst { it.mediaId == song.id.toString() }
        if (songIndex == -1) {
            addMediaItem(song.toMediaItem())
            SongListUtil.saveSong(song)
        }
    } else {
        setMediaItem(song.toMediaItem())
        SongListUtil.saveSong(song)
    }
}

fun Player.insertToPlaylist(song: Song) {
    if (nextMediaItemIndex != C.INDEX_UNSET) {
        val songIndex = currentMediaItems.indexOfFirst { it.mediaId == song.id.toString() }
        if (songIndex != -1) {
            moveMediaItem(songIndex, nextMediaItemIndex)
        } else {
            addMediaItem(nextMediaItemIndex, song.toMediaItem())
            SongListUtil.saveSong(song, nextMediaItemIndex)
        }
    } else {
        setMediaItem(song.toMediaItem())
        SongListUtil.saveSong(song)
    }
}

fun Player.removeSong(mediaId: String) {
    if (currentMediaItems.isNotEmpty()) {
        val songIndex = currentMediaItems.indexOfFirst { it.mediaId == mediaId }
        if (songIndex != -1) {
            removeMediaItem(songIndex)
            // 音源歌曲的 mediaId 可能是非数字，这里不能直接 toLong()
            mediaId.toLongOrNull()?.let { SongListUtil.removeSong(it) }
        }
    }
}

fun Player.playMediaAt(index: Int? = null) {
    if (index != -1)
        index?.let { seekToDefaultPosition(it) }
    prepare()
    play()
}

fun Player.playMediaAtId(id: Long? = null) {
    // ★ 顺序很重要：先 prepare 再查索引。
    //
    //   原实现是「先 indexOfFirst 查 currentMediaItems，最后才 prepare」。
    //   如果调用方刚 setMediaItems 换了新队列、而队列还没 prepare，
    //   currentMediaItems 仍是旧列表 → 查到的索引指向旧队列里的歌，
    //   于是出现「界面显示新歌、实际播的是另一首」。
    //   prepare 是异步的，但 Media3 会在同一调用栈内先更新队列结构，
    //   所以这里 prepare 之后立刻查索引能拿到新队列。
    prepare()
    val index = currentMediaItems.indexOfFirst { it.mediaId == id.toString() }
    if (index != -1) {
        seekToDefaultPosition(index)
    }
    play()
}
/**
 * 播放一条本机听歌统计（音源播放的歌曲云端排行里没有，只能靠本机记录重播）。
 *
 * 保留原始 lxs:// 地址，音源歌曲因此仍会走音源解析；解析失败播放器会自动回退网易云。
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
fun playSongFromStat(controller: androidx.media3.session.MediaController?, stat: com.rcmiku.music.data.ListenStat) {
    controller ?: return
    val uri = stat.playbackUri.takeIf { it.isNotBlank() } ?: stat.mediaId
    val mediaItem = androidx.media3.common.MediaItem.Builder()
        .setUri(uri)
        .setMediaId(stat.mediaId)
        .setMediaMetadata(
            androidx.media3.common.MediaMetadata.Builder()
                .setTitle(stat.title)
                .setArtist(stat.artist)
                .setArtworkUri(stat.artworkUri.takeIf { it.startsWith("http") }?.let(android.net.Uri::parse))
                .build()
        )
        .build()
    controller.setMediaItem(mediaItem)
    controller.prepare()
    controller.play()
}
