package com.rcmiku.music.ui.components

import com.rcmiku.music.ui.theme.LocalIsMiuix
import com.rcmiku.music.constants.MiuixCapsule
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/**
 * Google 相册式悬浮导航（覆盖层）。
 *
 * 层级（严格按要求）：
 *   Transparent            ← 最外层完全透明，不占高度、不铺背景
 *     └ Main Pill          ← 宽度自适应内容的胶囊
 *         └ Selected Pill  ← 选中项的圆角高亮
 *     独立 Floating Action ← 搜索按钮，单独的悬浮 Surface，不塞进主胶囊
 *
 * 使用方必须把它作为「覆盖层」叠在内容之上（Box / Stack 的第二层），
 * 且**不能**让页面为它预留高度。
 */
/**
 * 悬浮导航给「列表滚动内容」预留的底部内边距。
 *
 * 注意区分：
 * - 这是加在 **LazyColumn/LazyGrid 的 contentPadding** 上的 —— 内容仍然铺满全屏，
 *   滚动时会从胶囊后方经过（Google 相册效果）；
 * - **不是** 页面级布局 inset（那样会把内容区截断在胶囊上方，就不穿过胶囊了）。
 */
val LocalFloatingNavContentPadding = androidx.compose.runtime.staticCompositionLocalOf { androidx.compose.ui.unit.Dp(0f) }

data class FloatingTab(val tab: BottomBarTab, val label: String)

@Composable
fun FloatingNavigation(
    visible: Boolean,
    isSelected: (BottomBarTab) -> Boolean,
    onTabClick: (BottomBarTab) -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** 磨砂玻璃：主胶囊与搜索球改半透明（设置里可开关） */
    frosted: Boolean = false,
    /** 磨砂玻璃的模糊源（来自内容区 hazeSource） */
    hazeState: dev.chrisbanes.haze.HazeState? = null,
) {
    // 主胶囊：首页 / 私人 FM / 探索 / 我的（搜索单独做成右侧悬浮球）
    //
    // ⚠️ 这里曾与 BottomBarTab.tabs **各自维护一份**：
    //   新增「私人 FM」时只改了 tabs，悬浮底栏仍写死三个，
    //   于是开了「悬浮底栏」就看不到 FM。现补齐并保持同一顺序。
    val pillTabs = listOf(
        FloatingTab(BottomBarTab.Home, stringResource(com.rcmiku.music.R.string.home)),
        FloatingTab(BottomBarTab.Fm, stringResource(com.rcmiku.music.R.string.fm_title)),
        FloatingTab(BottomBarTab.Explore, stringResource(com.rcmiku.music.R.string.explore)),
        FloatingTab(BottomBarTab.Library, "我的")
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.92f),
        exit = fadeOut() + scaleOut(targetScale = 0.92f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                // Safe Area 只影响悬浮控件自身的位置，不影响页面内容
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            // ── 第二层：主胶囊（宽度自适应，不是通栏）──
            // 默认实心表面：可读性优先。
            // 开启磨砂后换半透明渐变蒙层（见 FrostedSurface）：更通透，
            // 但「保证文字对比度」的责任就落到蒙层不透明度上。
            if (frosted) {
                FrostedSurface(shape = MiuixCapsule, hazeState = hazeState) {
                    FloatingPillTabs(pillTabs = pillTabs, isSelected = isSelected, onTabClick = onTabClick)
                }
            } else {
                Surface(
                    shape = MiuixCapsule,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 3.dp,
                    shadowElevation = 8.dp
                ) {
                    FloatingPillTabs(pillTabs = pillTabs, isSelected = isSelected, onTabClick = onTabClick)
                }
            }

            Spacer(Modifier.width(12.dp))

            // ── 独立悬浮的搜索按钮（不与主胶囊同容器）──
            if (frosted) {
                FrostedSurface(shape = CircleShape, hazeState = hazeState) {
                    FloatingSearchButton(onSearchClick = onSearchClick)
                }
            } else {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 3.dp,
                    shadowElevation = 8.dp
                ) {
                    FloatingSearchButton(onSearchClick = onSearchClick)
                }
            }
        }
    }
}

/** 主胶囊里的三个 Tab（两种表面共用，避免两处重复）。 */
@Composable
private fun FloatingPillTabs(
    pillTabs: List<FloatingTab>,
    isSelected: (BottomBarTab) -> Boolean,
    onTabClick: (BottomBarTab) -> Unit,
) {
    Row(
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        pillTabs.forEach { item ->
            val selected = isSelected(item.tab)
            // ── 第三层：选中项胶囊 ──
            // MIUIX：HyperOS 的选中项【没有背景胶囊】，直接把图标与文字高亮成主色。
            // 之前只换主题色不改这里，底栏看起来就"只变了颜色"——胶囊形状还在。
            val isMiuixStyle = LocalIsMiuix.current
            val container by animateColorAsState(
                targetValue = if (selected && !isMiuixStyle) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    Color.Transparent
                },
                label = "selectedPill"
            )
            // 未选中项用 onSurface（比 onSurfaceVariant 对比度更高），
            // 底衬是半透明/模糊背景时也能看清
            val contentColor = when {
                selected && isMiuixStyle -> MaterialTheme.colorScheme.primary
                selected -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onSurface
            }

            Row(
                modifier = Modifier
                    .clip(MiuixCapsule)
                    .background(container)
                    .focusable()
                    .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .clickable { onTabClick(item.tab) }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = item.tab.icon,
                    contentDescription = item.label,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
                if (selected) {
                    // 选中项展开显示文字，未选中只有图标 —— 与 Google 相册一致
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor
                    )
                }
            }
        }
    }
}

/** 右侧独立悬浮的搜索按钮内容（两种表面共用）。 */
@Composable
private fun FloatingSearchButton(onSearchClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .focusable()
            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .clickable { onSearchClick() }
            .padding(horizontal = 15.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = stringResource(com.rcmiku.music.R.string.search),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp)
        )
    }
}
