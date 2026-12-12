package com.rcmiku.music.ui.components.miuix

/*
 * 手写 HyperOS（MIUIX）组件集 —— 不接官方 miuix 库、不动 Kotlin/KSP/Hilt 版本。
 *
 * 排版依据 HyperOS 设计规范落地，而不是只换配色：
 *   · MiuixTopBar      大标题顶栏（30sp 粗体左对齐，坐在页面背景上）
 *   · MiuixCardGroup   分组卡片：整组一块 20dp 圆角白卡，组内用「左内缩发丝线」分行
 *   · MiuixRow         设置行：彩色圆角图标块（实心色 + 白色图形）+ 标题 + 右侧值 + 箭头
 *   · MiuixSwitch      HyperOS 开关：矮胖轨道（52x30），白圆钮，开=主色
 *   · MiuixDialog      居中标题 + 发丝线分割的双按钮（取消左、确定右）
 *   · AppearanceSwitch 外观感知开关：MIUIX 用 MiuixSwitch，Material3 用原生 Switch
 */

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rcmiku.music.R
import com.rcmiku.music.ui.icons.ChevronRight
import com.rcmiku.music.ui.theme.LocalIsMiuix

// ───────────────────────────── 图标色块调色板 ─────────────────────────────
// HyperOS 设置页的标志性特征：图标不是裸线条，而是「实心彩色圆角块 + 白色图形」。
// 每行一个颜色，近似 MIUI 设置的分组配色。
object MiuixTileColors {
    val Blue = Color(0xFF3482FF)
    val Orange = Color(0xFFFF7A45)
    val Green = Color(0xFF2EBD59)
    val Teal = Color(0xFF00B8C6)
    val Indigo = Color(0xFF5A6CE8)
    val Purple = Color(0xFF8A5CF6)
    val Pink = Color(0xFFFF5C8A)
    val Red = Color(0xFFFF5449)
    val Yellow = Color(0xFFFFA726)
    val Gray = Color(0xFF7E8A9A)
}

// ───────────────────────────── HyperOS 开关 ─────────────────────────────

private val SwitchTrackWidth = 50.dp
private val SwitchTrackHeight = 30.dp
private val SwitchThumbSize = 24.dp
private val SwitchThumbPadding = 3.dp

/**
 * HyperOS 风格开关：轨道矮胖、白色圆钮带浅阴影；
 * 关 = 浅灰轨道，开 = 主色轨道，圆钮滑动动画 200ms。
 */
@Composable
fun MiuixSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val trackColor by androidx.compose.animation.animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.surfaceContainerHighest
            checked -> MaterialTheme.colorScheme.primary
            else -> if (MaterialTheme.colorScheme.background.luminance() < 0.5f)
                Color(0xFF3A3A3C) else Color(0xFFE6E6EB)
        },
        animationSpec = tween(200),
        label = "miuixSwitchTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked)
            SwitchTrackWidth - SwitchThumbSize - SwitchThumbPadding * 2
        else 0.dp,
        animationSpec = tween(200),
        label = "miuixSwitchThumb"
    )
    Box(
        modifier = modifier
            .size(SwitchTrackWidth, SwitchTrackHeight)
            .clip(CircleShape)
            .background(trackColor)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onValueChange = onCheckedChange
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .padding(start = SwitchThumbPadding)
                .offset(x = thumbOffset)
                .size(SwitchThumbSize)
                .shadow(1.5.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(if (enabled) Color.White else Color(0xFFF2F2F7))
        )
    }
}

/** 外观感知开关：MIUIX 用 HyperOS 形态，Material 3 用原生 Switch。 */
@Composable
fun AppearanceSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (LocalIsMiuix.current) {
        MiuixSwitch(checked, onCheckedChange, modifier, enabled)
    } else {
        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled
        )
    }
}

// ───────────────────────────── 大标题顶栏 ─────────────────────────────

/**
 * HyperOS 大标题顶栏：30sp 粗体标题左对齐，直接坐在页面背景上（不抬升 AppBar）。
 * [showBack] 为 true 时左侧带返回箭头（子页面），否则是纯标题（Tab 页）。
 */
@Composable
fun MiuixTopBar(
    title: String,
    showBack: Boolean = false,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .heightIn(min = 64.dp)
            .padding(
                start = if (showBack) 4.dp else 20.dp,
                end = 8.dp,
                top = 14.dp,
                bottom = 10.dp
            )
    ) {
        if (showBack) {
            IconButton(onClick = { onBack?.invoke() }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }
        Text(
            text = title,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = if (showBack) 2.dp else 0.dp)
        )
        actions()
    }
}

// ───────────────────────────── 分组卡片与设置行 ─────────────────────────────

/** 分组标题（卡片上方的小灰字）。 */
@Composable
fun MiuixSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 20.dp, top = 18.dp, bottom = 7.dp)
    )
}

/** 组内分隔线的左侧内缩量 = 卡片左右留白 16 + 图标块 34 + 图标与文字间距 14。 */
val MiuixDividerInset = 64.dp

/**
 * HyperOS 分组卡片：整组一块 20dp 圆角卡片，
 * 行与行之间用左内缩的发丝线分隔（而不是每行一张小卡）。
 *
 * @param contents 各行内容，函数自动在行间插入分隔线。
 */
@Composable
fun MiuixCardGroup(
    modifier: Modifier = Modifier,
    dividerInset: Dp = MiuixDividerInset,
    contents: List<@Composable () -> Unit>,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column {
            contents.forEachIndexed { index, content ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = dividerInset),
                        thickness = 0.6.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
                content()
            }
        }
    }
}

/**
 * HyperOS 设置行。
 *
 * 两种形态（自动按 [trailing] 是否为 null 切换）：
 *   · 带开关：标题 + 副标题在左，开关在右
 *   · 导航行：标题在左，[rightText]（当前值）+ 右箭头在右
 *
 * @param tileColor 图标色块颜色（实心），白色图形坐在上面
 * @param rightText 右侧灰色当前值（导航行）
 */
@Composable
fun MiuixRow(
    title: String,
    icon: ImageVector,
    tileColor: Color,
    modifier: Modifier = Modifier,
    summary: String? = null,
    rightText: String? = null,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .then(
                if (onClick != null) {
                    Modifier
                        // 电视端：focusable 在外层，onFocusChanged 才能收到
                        .focusable()
                        .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .clickable(onClick = onClick)
                        .focusable()
                        .tvRowHighlight(RoundedCornerShape(12.dp))
                } else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        // 实心彩色圆角块 + 白色图形 —— HyperOS 设置页的招牌形态
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tileColor)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp, end = 10.dp)
        ) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (summary != null) {
                Text(
                    text = summary,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (rightText != null) {
            // 与标题列 50/50 分宽并右对齐：文本过长时省略号截断，
            // 不能再把标题列压成零宽（无 weight 的 Text 会先量走全部行宽）
            Text(
                text = rightText,
                fontSize = 13.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(4.dp))
            trailing()
        } else if (showChevron) {
            Icon(
                imageVector = ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(18.dp)
            )
        }
    }
}

// ───────────────────────────── 确认对话框 ─────────────────────────────

/**
 * HyperOS 确认对话框：28dp 圆角、标题正文居中、
 * 按钮区与内容之间一条发丝线，两个按钮中间一条竖发丝线；
 * 「取消」在左（中性色）、「确定」在右（主色）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MiuixDialog(
    onDismissRequest: () -> Unit,
    onConfirmation: () -> Unit,
    dialogTitle: String,
    dialogText: String? = null,
    confirmText: String = stringResource(R.string.confirm),
    dismissText: String = stringResource(R.string.cancel),
) {
    BasicAlertDialog(onDismissRequest = onDismissRequest) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = dialogTitle,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 22.dp)
                )
                if (dialogText != null) {
                    Text(
                        text = dialogText,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 24.dp, end = 24.dp, top = 8.dp)
                    )
                }
                Spacer(Modifier.height(20.dp))
                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Row(modifier = Modifier.height(48.dp)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .focusable()
                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .clickable(onClick = onDismissRequest)
                    ) {
                        Text(
                            text = dismissText,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    VerticalDivider(
                        thickness = 0.6.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .focusable()
                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .clickable(onClick = onConfirmation)
                    ) {
                        Text(
                            text = confirmText,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
