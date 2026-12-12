package com.rcmiku.music.viewModel

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.ncmapi.api.playlist.PlaylistApi
import com.rcmiku.ncmapi.model.PlaylistDetailResponse
import com.rcmiku.ncmapi.model.PlaylistInfoResponse
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlaylistScreenViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context
) :
    ViewModel() {
    private val playlistId = savedStateHandle.get<Long>("playlistId")
    private val limit = savedStateHandle.get<Int>("limit")
    private val noCache = savedStateHandle.get<Boolean>("noCache") ?: false
    private val _playlistDetail =
        MutableStateFlow<PlaylistDetailResponse?>(null)
    val playlistDetail: StateFlow<PlaylistDetailResponse?> =
        _playlistDetail.asStateFlow()

    private val _playlistInfo =
        MutableStateFlow<PlaylistInfoResponse?>(null)
    val playlistInfo: StateFlow<PlaylistInfoResponse?> =
        _playlistInfo.asStateFlow()

    init {
        viewModelScope.launch {
            if (noCache)
                fetchWithObserver()
            else
                playlistId?.let {
                    limit?.let {
                        _playlistDetail.value = PlaylistApi.playlistDetail(
                            id = playlistId,
                            limit = limit,
                        ).getOrNull()
                    }
                    fetchPlaylistInfo()
                }
        }
    }

    private fun fetchWithObserver() {
        viewModelScope.launch {
            // 注意：以前这里用 AccountApi.favoriteSongLikeChange() 当作「是否刷新」的开关，
            // 但该接口在接口层是未实现的桩（恒返回失败），onSuccess 永不触发
            // → 「我喜欢的音乐」整页空白。现在直接拉取，并在收藏变化时自动刷新。
            context.favoriteSongIdsDatastore.data.distinctUntilChanged().collectLatest {
                playlistId?.let { id ->
                    // 「我喜欢的音乐」这类歌单用 EAPI 版接口更可靠：
                    // WEAPI 版对会员歌单常返回空 tracks，页面就会是空白。
                    val n = limit?.takeIf { it > 0 } ?: 999
                    _playlistDetail.value = PlaylistApi.playlistDetail(id = id, limit = n).getOrNull()
                }
            }
        }
    }

    private fun fetchPlaylistInfo() {
        viewModelScope.launch {
            playlistId?.let {
                _playlistInfo.value = PlaylistApi.playlistInfo(it).getOrNull()
            }
        }
    }

    fun playlistSub(isSub: Boolean) {
        viewModelScope.launch {
            playlistId?.let {
                PlaylistApi.playlistSub(id = it, isSub = isSub).onSuccess {
                    fetchPlaylistInfo()
                }
            }
        }
    }

}