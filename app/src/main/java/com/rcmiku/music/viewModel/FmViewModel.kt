package com.rcmiku.music.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.ncmapi.api.player.FmApi
import com.rcmiku.ncmapi.model.Song
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 私人 FM。
 *
 * 交互模型：每次「换一批」拉若干首，一次性交给播放器；用户可以随时再拉。
 * 之所以不做成无限自动续播：FM 接口每批数量有限，且用户往往听几首就想换。
 */
@HiltViewModel
class FmViewModel @Inject constructor() : ViewModel() {

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    /** 是否已经拉过至少一次（用于区分「首次进入」和「用户主动重拉」） */
    private val _loadedOnce = MutableStateFlow(false)
    val loadedOnce: StateFlow<Boolean> = _loadedOnce.asStateFlow()

    fun consumeMessage() { _message.value = null }

    /** 拉一批新歌。 */
    fun refresh(onReady: (List<Song>) -> Unit = {}) {
        if (_loading.value) return
        _loading.value = true
        viewModelScope.launch {
            // 用批量版：接口一次只给 1~3 首，内部会连续请求凑够 30 首
            FmApi.personalFmBatch(target = 30)
                .onSuccess { list ->
                    android.util.Log.i(
                        "FmApi",
                        "私人FM 返回 ${list.size} 首：${list.take(3).joinToString { it.name }}"
                    )
                    if (list.isEmpty()) {
                        _message.value = "没拿到歌曲（服务端暂无推荐，或数据解析失败）"
                    } else {
                        _songs.value = list
                        onReady(list)
                    }
                }
                .onFailure {
                    android.util.Log.e("FmApi", "私人FM 失败", it)
                    _message.value = "获取失败：${it.message}"
                }
            _loading.value = false
            _loadedOnce.value = true
        }
    }

    /** 不喜欢某首（服务端之后不再推）。失败不影响使用，静默即可。 */
    fun trash(songId: Long) {
        viewModelScope.launch {
            FmApi.trash(songId)
            _songs.value = _songs.value.filterNot { it.id == songId }
        }
    }
}
