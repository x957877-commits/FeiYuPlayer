package com.rcmiku.music.viewModel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.music.data.SongDownloader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class DownloadViewModel @Inject constructor(
    application: Application
) : AndroidViewModel(application) {

    private val _items = MutableStateFlow<List<SongDownloader.LocalSong>>(emptyList())
    val items: StateFlow<List<SongDownloader.LocalSong>> = _items.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    /** 已下载歌曲占用的总空间（字节） */
    private val _totalBytes = MutableStateFlow(0L)
    val totalBytes: StateFlow<Long> = _totalBytes.asStateFlow()

    init { refresh() }

    /**
     * 重新扫描已下载列表。
     *
     * 注意：**只有首次加载（列表还空着）才切 loading 态**。
     * 之前每次 refresh 都先置 loading=true，导致「下载中反复刷新」时
     * 界面在「加载中 / 列表」之间来回跳 —— 用户看到的就是疯狂闪烁。
     * 已有数据时保持当前内容，数据到了直接替换，视觉上连续。
     */
    fun refresh() {
        val hasData = _items.value.isNotEmpty()
        if (!hasData) _loading.value = true
        viewModelScope.launch {
            val list = SongDownloader.list(getApplication())
            _items.value = list
            _totalBytes.value = list.sumOf { it.sizeBytes }
            _loading.value = false
        }
    }

    fun delete(item: SongDownloader.LocalSong) {
        viewModelScope.launch {
            SongDownloader.delete(getApplication(), item)
            refresh()
        }
    }

    /** 清空全部已下载歌曲（含封面/歌词）。 */
    fun deleteAll() {
        val snapshot = _items.value
        if (snapshot.isEmpty()) return
        viewModelScope.launch {
            SongDownloader.deleteAll(getApplication(), snapshot)
            refresh()
        }
    }

    /** 取消进行中的下载。 */
    fun cancel(songId: Long) = SongDownloader.cancel(songId)

    /** 重试失败的下载（重新解析播放地址）。 */
    fun retry(songId: Long) {
        SongDownloader.retry(getApplication(), songId)
    }

    /** 清掉已结束（完成/失败）的任务记录。 */
    fun clearFinishedTasks() = SongDownloader.clearFinished()

    /** 播放本地文件（离线可用） */
    fun play(item: SongDownloader.LocalSong) {
        val controller = com.rcmiku.music.playback.PlayerController.controller
        val uri: Uri = item.uri
        val metadata = androidx.media3.common.MediaMetadata.Builder()
            .setTitle(item.title)
            .setArtist(item.artist)
            .setArtworkUri(item.coverUri)
            .build()
        // content:// 或私有路径没有扩展名，显式给出 MIME，避免播放器选错解码器
        val mime = when (item.audioName.substringAfterLast('.', "").lowercase()) {
            "flac" -> androidx.media3.common.MimeTypes.AUDIO_FLAC
            "mp3" -> androidx.media3.common.MimeTypes.AUDIO_MPEG
            "m4a" -> androidx.media3.common.MimeTypes.AUDIO_MP4
            "ogg" -> androidx.media3.common.MimeTypes.AUDIO_OGG
            else -> null
        }
        val mediaItem = androidx.media3.common.MediaItem.Builder()
            .setUri(uri)
            .setMediaId(item.name)
            .setMimeType(mime)
            .setMediaMetadata(metadata)
            .build()
        controller?.let {
            it.setMediaItem(mediaItem)
            it.prepare()
            it.play()
        }
    }
}
