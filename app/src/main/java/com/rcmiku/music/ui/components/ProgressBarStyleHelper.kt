package com.rcmiku.music.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.rcmiku.music.constants.progressThumbSpinKey
import com.rcmiku.music.constants.progressThumbStyleKey
import com.rcmiku.music.constants.progressTrackStyleKey
import com.rcmiku.music.ui.components.progressbar.ProgressBarStyle
import com.rcmiku.music.ui.components.progressbar.ThumbStyle
import com.rcmiku.music.ui.components.progressbar.TrackStyle
import com.rcmiku.music.utils.rememberPreference

/**
 * 读取用户设置的进度条样式（轨道 / 滑块 / 播放时旋转）。
 *
 * 抽出来是因为像素样式的两个播放页也要跟随这个设置 ——
 * 之前它们各自用 Material 的 Slider，设置里的样式改了完全不生效（用户实测）。
 */
@Composable
fun rememberProgressBarStyle(): ProgressBarStyle {
    val trackStyleName by rememberPreference(progressTrackStyleKey, "STANDARD")
    val thumbStyleName by rememberPreference(progressThumbStyleKey, "DEFAULT")
    val thumbSpin by rememberPreference(progressThumbSpinKey, false)
    return remember(trackStyleName, thumbStyleName, thumbSpin) {
        ProgressBarStyle(
            track = runCatching { TrackStyle.valueOf(trackStyleName) }
                .getOrDefault(TrackStyle.STANDARD),
            thumb = runCatching { ThumbStyle.valueOf(thumbStyleName) }
                .getOrDefault(ThumbStyle.DEFAULT),
            spinWhilePlaying = thumbSpin,
        )
    }
}
