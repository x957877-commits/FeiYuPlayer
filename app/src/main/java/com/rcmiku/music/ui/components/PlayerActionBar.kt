package com.rcmiku.music.ui.components

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.rcmiku.music.constants.MediaSessionConstants
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import com.rcmiku.music.ui.icons.Comment
import com.rcmiku.music.ui.icons.Down
import com.rcmiku.music.ui.icons.Favorite
import com.rcmiku.music.ui.icons.FavoriteFill

/**
 * 播放页底部的功能栏：喜欢 / 下载 / 评论 / 播放队列。
 *
 * 抽出来的原因与 [PlayerControlsRow] 一样：这段在三个播放页的
 * 竖屏与横屏分支里各写了一遍（共 6 处），改一次要改 6 处。
 *
 * 各页面的差异集中在「喜欢按钮是否实心、图标多大、按钮有无底衬」，
 * 这些用参数暴露，行为逻辑统一。
 *
 * @param isLiked 当前歌曲是否已收藏（决定实心/空心图标）
 * @param iconSize 图标尺寸（MIUIX 用 26dp，MD3 用 24dp）
 * @param tint 图标颜色
 * @param onOpenComments 打开评论页
 * @param onOpenQueue 打开播放队列
 * @param onDownload 点下载
 * @param sideButtonStyle 按钮外观（TONAL 带底衬 / PLAIN 裸图标）
 */
@UnstableApi
@Composable
fun PlayerActionBar(
    player: androidx.media3.session.MediaController?,
    isLiked: Boolean,
    onOpenComments: () -> Unit,
    onOpenQueue: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 26.dp,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    sideButtonStyle: SideButtonStyle = SideButtonStyle.PLAIN,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 喜欢
        ActionButton(style = sideButtonStyle, onClick = {
            player?.sendCustomCommand(MediaSessionConstants.CommandToggleLike, Bundle.EMPTY)
        }) {
            Icon(
                imageVector = if (isLiked) FavoriteFill else Favorite,
                contentDescription = if (isLiked) "取消喜欢" else "喜欢",
                tint = if (isLiked) MaterialTheme.colorScheme.error else tint,
                modifier = Modifier.size(iconSize)
            )
        }

        // 下载
        ActionButton(style = sideButtonStyle, onClick = onDownload) {
            Icon(
                imageVector = Down,
                contentDescription = "下载",
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }

        // 评论
        ActionButton(style = sideButtonStyle, onClick = onOpenComments) {
            Icon(
                imageVector = Comment,
                contentDescription = "评论",
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }

        // 播放队列
        ActionButton(style = sideButtonStyle, onClick = onOpenQueue) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.List,
                contentDescription = "播放队列",
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/** 功能栏按钮：按样式渲染成裸图标或带底衬圆钮。 */
@Composable
private fun ActionButton(
    style: SideButtonStyle,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    when (style) {
        SideButtonStyle.PLAIN -> Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .focusable()
                .tvFocusOutline(CircleShape)
                .clickable { onClick() }
        ) { content() }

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
