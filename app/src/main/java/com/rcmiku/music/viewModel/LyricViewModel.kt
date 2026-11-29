package com.rcmiku.music.viewModel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.music.data.SongDownloader
import com.rcmiku.ncmapi.api.player.PlayerApi
import com.rcmiku.ncmapi.model.LyricData
import com.rcmiku.ncmapi.model.LyricResponse
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LyricViewModel @Inject constructor(
    application: Application
) : AndroidViewModel(application) {

    private val _lyric = MutableStateFlow<LyricResponse?>(null)
    val lyric: StateFlow<LyricResponse?> = _lyric.asStateFlow()

    fun fetchLyric(musicId: Long) {
        viewModelScope.launch {
            // 离线优先：已下载的歌曲读本地 .lrc（无网络也能显示歌词）
            val local = runCatching {
                SongDownloader.readLocalLyricBySongId(getApplication(), musicId)
            }.getOrNull()
            if (!local.isNullOrBlank()) {
                _lyric.value = LyricResponse(lrc = LyricData(version = 0, lyric = local))
                return@launch
            }
            _lyric.value = PlayerApi.songLyric(musicId).getOrNull()
        }
    }
}
