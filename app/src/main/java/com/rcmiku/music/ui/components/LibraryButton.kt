package com.rcmiku.music.ui.components

import com.rcmiku.music.constants.SmallCornerRadius
import com.rcmiku.music.ui.theme.LocalIsMiuix
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 「我的」页功能入口按钮（两列网格）。
 *
 * Material 3：高卡片，文字在左、大图标在右。
 * MIUIX（HyperOS）：矮卡片，左侧是「实心彩色圆角块 + 白色图形」的图标块 ——
 * 与 HyperOS 设置页 / 负一屏服务入口同一形态。
 */
@Composable
fun LibraryListButton(
    title: String,
    icon: ImageVector,
    /** M3：图标 tint；MIUIX：图标色块的实心底色 */
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalIsMiuix.current) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .focusable()
                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconTint)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
        return
    }
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .height(LibraryListHeight)
            .clip(RoundedCornerShape(SmallCornerRadius))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .focusable()
            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

val LibraryListHeight = 80.dp
