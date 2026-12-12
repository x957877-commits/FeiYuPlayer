package com.rcmiku.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.rcmiku.music.ui.adaptive.LocalIsTvMode
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import com.rcmiku.music.ui.icons.Pause
import com.rcmiku.music.ui.icons.PlayArrow
import com.rcmiku.music.ui.icons.Shuffle
import com.rcmiku.music.ui.icons.SkipNextFill
import com.rcmiku.music.ui.icons.Repeat
import com.rcmiku.music.ui.icons.RepeatOn
import com.rcmiku.music.ui.icons.RepeatOneOn
import com.rcmiku.music.ui.icons.SkipPreviousFill
import com.rcmiku.music.ui.icons.SkipPrevious
import com.rcmiku.music.ui.icons.SkipNext

/** 上下曲图标风格。 */
enum class SkipIconStyle {
    /** 实心三角 */
    FILL,
    /** 描边三角 */
    OUTLINE,
}

/** 两侧按钮外观风格。 */
enum class SideButtonStyle {
    /** 带柔和底衬的圆钮 */
    TONAL,
    /** 裸图标 */
    PLAIN,
}

/**
 * 播放控制行：随机 / 上一首 / 播放暂停 / 下一首 / 循环。
 *
 * 为什么要抽出来：这段逻辑在三个播放页（MD3 / MIUIX / 大色块）
 * 各自的竖屏与横屏分支里**重复了 6 次**，合计数百行。
 * 任何一次改动（加按钮、改焦点框、修 TV 行为）都得改 6 处，
 * 之前「焦点框只在部分页面生效」就是这么漏出来的。
 * 现在统一到这一份，各页面只决定「用多大尺寸、什么色调」。
 *
 * @param player 播放器控制器（可空，未连接时按钮无响应）
 * @param isPlaying 当前是否播放中
 * @param shuffleEnabled 是否开启随机
 * @param repeatMode Media3 的循环模式（0 不复读 / 1 单曲 / 2 列表）
 * @param mainButtonSize 中间播放键直径（MIUIX 用 72dp，MD3 用 64dp）
 * @param landscape 横屏时为 true：TV 焦点框更明显
 */
@UnstableApi
@Composable
fun PlayerControlsRow(
    player: Player?,
    isPlaying: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    modifier: Modifier = Modifier,
    mainButtonSize: Dp = 68.dp,
    landscape: Boolean = false,
    /** 各样式可自定义中间键外观（大色块页需要不同配色） */
    mainButtonContainer: Color = MaterialTheme.colorScheme.primary,
    mainButtonContent: Color = MaterialTheme.colorScheme.onPrimary,
    sideIconTint: Color = MaterialTheme.colorScheme.onSurface,
    /**
     * 两侧按钮的外观风格 —— 三个播放页**有意**不同，不能强行统一：
     *   · TONAL：带柔和底衬的圆钮（MD3 页面用 FilledTonalIconButton 的观感）
     *   · PLAIN：裸图标按钮（MIUIX 页面用）
     */
    sideButtonStyle: SideButtonStyle = SideButtonStyle.PLAIN,
    /**
     * 上下曲图标风格 —— 各页面原本就不一致，必须尊重：
     *   · FILL：实心三角（MD3 / 大色块用）
     *   · OUTLINE：描边三角（MIUIX 用）
     */
    skipIconStyle: SkipIconStyle = SkipIconStyle.FILL,
    /**
     * 随机的切换方式。各页面原本实现不同：MIUIX 直接设 shuffleModeEnabled，
     * MD3 走 sendCustomCommand(CommandToggleShuffle)，故允许外部覆盖。
     */
    onToggleShuffle: (() -> Unit)? = null,
    /** 循环模式的切换方式，同上（默认直接设 repeatMode） */
    onToggleRepeat: (() -> Unit)? = null,
) {
    val tvMode = LocalIsTvMode.current
    var mainBtnFocused by remember { mutableStateOf(false) }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 随机
        SideButton(style = sideButtonStyle, onClick = {
            onToggleShuffle?.invoke() ?: run { player?.shuffleModeEnabled = !shuffleEnabled }
        }) {
            Icon(
                imageVector = Shuffle,
                contentDescription = "随机播放",
                tint = if (shuffleEnabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }

        // 上一首
        SideButton(style = sideButtonStyle, onClick = { player?.seekToPrevious() }) {
            Icon(
                imageVector = if (skipIconStyle == SkipIconStyle.FILL) SkipPreviousFill else SkipPrevious,
                contentDescription = "上一首",
                tint = sideIconTint,
                modifier = Modifier.size(38.dp)
            )
        }

        // 播放 / 暂停（视觉重心）
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(mainButtonSize)
                .then(if (tvMode) Modifier else Modifier.shadow(10.dp, CircleShape))
                .clip(CircleShape)
                .background(mainButtonContainer)
                .then(
                    // 电视端：这是遥控器最常停留的位置，必须给明显焦点框
                    if (landscape || tvMode) {
                        Modifier.border(
                            3.dp,
                            if (mainBtnFocused) Color.White else Color.Transparent,
                            CircleShape
                        )
                    } else Modifier
                )
                .onFocusChanged { mainBtnFocused = it.isFocused }
                .focusable()
                .tvRowHighlight(RoundedCornerShape(12.dp))
                .clickable {
                    if (isPlaying) player?.pause() else player?.play()
                }
        ) {
            Icon(
                imageVector = if (isPlaying) Pause else PlayArrow,
                contentDescription = if (isPlaying) "暂停" else "播放",
                tint = mainButtonContent,
                modifier = Modifier.size(mainButtonSize * 0.5f)
            )
        }

        // 下一首
        SideButton(style = sideButtonStyle, onClick = { player?.seekToNext() }) {
            Icon(
                imageVector = if (skipIconStyle == SkipIconStyle.FILL) SkipNextFill else SkipNext,
                contentDescription = "下一首",
                tint = sideIconTint,
                modifier = Modifier.size(38.dp)
            )
        }

        // 循环模式
        SideButton(style = sideButtonStyle, onClick = {
            onToggleRepeat?.invoke() ?: run {
                val next = when (repeatMode) {
                    0 -> 2
                    1 -> 0
                    2 -> 1
                    else -> 0
                }
                player?.repeatMode = next
            }
        }) {
            Icon(
                imageVector = when (repeatMode) {
                    1 -> RepeatOneOn   // 单曲循环
                    2 -> RepeatOn      // 列表循环
                    else -> Repeat     // 不循环
                },
                contentDescription = "循环模式",
                tint = if (repeatMode != 0) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/**
 * 两侧按钮：按样式渲染成「带底衬」或「裸图标」。
 *
 * 抽这层的意义：三个播放页对侧按钮的视觉设计**本来就不一样**
 * （MD3 是大圆角底衬、MIUIX 是裸图标），
 * 之前各写一遍导致「同一个按钮三份实现、六处使用」。
 * 现在逻辑（点击行为）只有一份，外观由 SideButtonStyle 决定。
 */
@Composable
private fun SideButton(
    style: SideButtonStyle,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    when (style) {
        SideButtonStyle.PLAIN -> IconButton(
            onClick = onClick,
            modifier = Modifier.tvFocusOutline(CircleShape),
            content = content
        )
        SideButtonStyle.TONAL -> Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .focusable()
                .tvFocusOutline(CircleShape)
                .clickable { onClick() }
        ) { content() }
    }
}
