package com.rcmiku.music.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.ncmapi.api.playlist.PlaylistApi
import com.rcmiku.ncmapi.model.TopListResponse
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ExploreScreenViewModel @Inject constructor() : ViewModel() {

    private val _topList =
        MutableStateFlow<Result<TopListResponse>?>(null)
    val topList: StateFlow<Result<TopListResponse>?> =
        _topList.asStateFlow()

    private fun fetchTopList() {
        viewModelScope.launch {
            _topList.value = PlaylistApi.topList()
        }
    }

    init {
        fetchTopList()
    }

    // ── 私人 FM ──────────────────────────────────────────────────────────
    // 每次点「开始漫游」拉一批，播完可再拉（无限续播）。
    private val _fmSongs = MutableStateFlow<List<com.rcmiku.ncmapi.model.Song>>(emptyList())
    val fmSongs: StateFlow<List<com.rcmiku.ncmapi.model.Song>> = _fmSongs.asStateFlow()

    private val _fmLoading = MutableStateFlow(false)
    val fmLoading: StateFlow<Boolean> = _fmLoading.asStateFlow()

    private val _fmMessage = MutableStateFlow<String?>(null)
    val fmMessage: StateFlow<String?> = _fmMessage.asStateFlow()

    fun consumeFmMessage() { _fmMessage.value = null }

    /** 拉取一批私人 FM；成功后把列表交给上层去播。 */
    fun loadFm(onReady: (List<com.rcmiku.ncmapi.model.Song>) -> Unit) {
        if (_fmLoading.value) return
        _fmLoading.value = true
        viewModelScope.launch {
            com.rcmiku.ncmapi.api.player.FmApi.personalFm()
                .onSuccess { list ->
                    android.util.Log.i("FmApi", "私人FM 返回 ${list.size} 首：${list.take(3).joinToString { it.name }}")
                    if (list.isEmpty()) {
                        // 不要一口咬定「未登录」——实测未登录时接口也能返回数据，
                        // 空列表更可能是解析失败或服务端临时无推荐。
                        // 提示写清「可能的原因」，并引导看日志，避免误导。
                        _fmMessage.value = "私人 FM 没拿到歌曲（可能原因：服务端暂无推荐 / 数据解析失败，详见日志 tag=FmApi）"
                    } else {
                        _fmSongs.value = list
                        onReady(list)
                    }
                }
                .onFailure {
                    android.util.Log.e("FmApi", "私人FM 失败", it)
                    _fmMessage.value = "获取私人 FM 失败：${it.message}"
                }
            _fmLoading.value = false
        }
    }
}