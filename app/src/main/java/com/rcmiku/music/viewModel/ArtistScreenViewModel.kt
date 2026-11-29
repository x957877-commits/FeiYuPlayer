package com.rcmiku.music.viewModel

import androidx.lifecycle.SavedStateHandle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import com.rcmiku.music.paging.ArtistAlbumPagingSource
import com.rcmiku.ncmapi.api.artist.ArtistApi
import com.rcmiku.ncmapi.model.ArtistHeadInfoResponse
import com.rcmiku.ncmapi.model.ArtistTopSong
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ArtistScreenViewModel @Inject constructor(savedStateHandle: SavedStateHandle) : ViewModel() {
    val artistId = savedStateHandle.get<Long>("artistId")

    private val _artistHeadInfo =
        MutableStateFlow<ArtistHeadInfoResponse?>(null)
    val artistHeadInfo: StateFlow<ArtistHeadInfoResponse?> =
        _artistHeadInfo.asStateFlow()
    private val _artistTopSong =
        MutableStateFlow<ArtistTopSong?>(null)
    val artistTopSong: StateFlow<ArtistTopSong?> =
        _artistTopSong.asStateFlow()

    init {
        // 打开歌手页时同步「是否已关注」——
        // 否则按钮初值恒为「关注」，本来就关注的歌手会被误显示，
        // 用户点一下反而是取消关注，看起来就是「点了没用」。
        artistId?.let { id ->
            viewModelScope.launch {
                com.rcmiku.ncmapi.api.artist.ArtistApi.subArtistList(limit = 200)
                    .onSuccess { list -> isFollowed = id in list }
                    .onFailure { android.util.Log.w("Follow", "同步关注状态失败：${it.message}") }
            }
        }
        viewModelScope.launch {
            artistId?.let {
                _artistHeadInfo.value = ArtistApi.artistHeadInfo(it).getOrNull()
                _artistTopSong.value = ArtistApi.artistTopSong(it).getOrNull()
            }
        }
    }

    val artistAlbumList = artistId?.let { id ->
        Pager(
            config = PagingConfig(
                pageSize = 100,
                prefetchDistance = 50,
                enablePlaceholders = false
            ),
            pagingSourceFactory = { ArtistAlbumPagingSource(id) }
        ).flow.cachedIn(viewModelScope)
    } ?: flowOf()


    /** 关注状态（本地维护，登录后调用接口生效） */
    var isFollowed by androidx.compose.runtime.mutableStateOf(false)
        private set

    private val _followMessage = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val followMessage: kotlinx.coroutines.flow.StateFlow<String?> = _followMessage

    fun consumeFollowMessage() { _followMessage.value = null }

    fun toggleFollow(artistId: Long) {
        viewModelScope.launch {
            val target = !isFollowed
            com.rcmiku.ncmapi.api.artist.ArtistApi.subArtist(artistId, target)
                .onSuccess { code ->
                    when (code) {
                        200 -> { isFollowed = target; _followMessage.value = if (target) "已关注" else "已取消关注" }
                        301 -> _followMessage.value = "请先登录网易云账号后再关注"
                        // -460 是网易云风控（Cheating）：该网络环境被判定存在风险，
                        // 与登录状态无关，只能在官方 App 里操作。
                        -460 -> _followMessage.value =
                            "关注被网易云风控拦截（网络环境被判定有风险），请用官方 App 关注"
                        else -> _followMessage.value = "操作失败（code=$code）"
                    }
                }
                .onFailure { _followMessage.value = it.message ?: "操作失败" }
        }
    }
}
