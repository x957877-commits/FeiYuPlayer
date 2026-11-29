package com.rcmiku.music.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect

/**
 * 底栏「磨砂玻璃」—— **真·高斯模糊**。
 *
 * ── 改造历史 ────────────────────────────────────────────────
 * 旧实现只是「半透明 + 渐变蒙层」，是**假的**磨砂：看起来像塑料片，
 * 因为没有真正模糊底下的内容。
 *
 * 为什么以前做不到：
 *   · `Modifier.blur` 只能模糊自己的内容，糊不到身后的滚动内容；
 *   · `Window.setBackgroundBlurRadius` 要求窗口半透明且浮动，
 *     而底栏与内容在同一个窗口里，用不上；
 *   · Compose 1.7.8 没有 `rememberGraphicsLayer`（1.8+ 才有），拿不到背后图层。
 *
 * 现在集成 **Haze 1.5.0**：
 *   它用 GraphicsLayer 把「源内容」画进离屏图层，再用 RenderEffect 做真实高斯模糊，
 *   最后把模糊结果画在悬浮层里 —— 这正是需要的效果。
 *
 * **版本选择是关键**：Haze 1.6+ 要求 Compose 1.8.0，会与本项目的 Compose 1.7.8
 * 冲突（SharedTransitionLayout 签名变化，十几处编译失败）。
 * Haze 1.5.0 正好依赖 Compose 1.7.8，可直接使用，无需升级任何东西。
 *
 * ── 设备兼容 ────────────────────────────────────────────────
 * Haze 内部用 RenderEffect，只有 Android 12（API 31）以上才真正有效。
 * 低版本 Haze 自动退化为半透明 scrim —— 所以这里保留了「渐变蒙层」作为底层：
 * 模糊生效时被叠加增强（更有玻璃光感），不生效时观感与旧版一致，不会变难看。
 *
 * @param hazeState 由内容区通过 `Modifier.hazeSource(state)` 提供的模糊源。
 *                  传 null 时退回纯半透明方案（行为与旧版一致）。
 */
/**
 * 当前设备是否支持**真实高斯模糊**。
 *
 * RenderEffect 是 Android 12（API 31）引入的，但 Haze 官方实测在 API 31 上有
 * 渲染问题（chrisbanes/haze#77），所以只在 **API 32+** 才真正启用。
 *
 * 低于此版本时 Haze 只会退化成半透明 scrim，却仍要付出整屏离屏图层的开销。
 * 所以低版本上直接不走 Haze，保持原来的纯半透明外观（用户要求：如不行就保持原样）。
 */
val isRealBlurSupported: Boolean
    get() = android.os.Build.VERSION.SDK_INT >= 32

@Composable
fun FrostedSurface(
    shape: Shape,
    hazeState: HazeState? = null,
    modifier: Modifier = Modifier,
    /** 悬浮阴影高度，与原实心卡片保持一致 */
    shadowElevation: Dp = 8.dp,
    /** 模糊半径（dp）。越大越糊，22dp 左右接近 iOS 毛玻璃 */
    blurRadius: Dp = 22.dp,
    /** 顶部蒙层不透明度（越靠近光源越透） */
    topAlpha: Float = 0.62f,
    /** 底部蒙层不透明度（略实，压住滚动内容的干扰） */
    bottomAlpha: Float = 0.78f,
    content: @Composable BoxScope.() -> Unit
) {
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val isMiuix = com.rcmiku.music.ui.theme.LocalIsMiuix.current
    // MIUIX 观感更实一些，避免大圆角下通透过头显脏
    val top = base.copy(alpha = if (isMiuix) (topAlpha + 0.06f).coerceAtMost(1f) else topAlpha)
    val bottom = base.copy(alpha = if (isMiuix) (bottomAlpha + 0.04f).coerceAtMost(1f) else bottomAlpha)

    // 没有传入 hazeState 时（例如没有可模糊的源内容），退回纯半透明方案。
    val effectiveState = hazeState ?: remember { HazeState() }

    Surface(
        shape = shape,
        color = Color.Transparent,
        tonalElevation = 3.dp,
        shadowElevation = shadowElevation,
        modifier = modifier
    ) {
        // ★ 关键：Box 必须 wrapContent，不能让它被 matchParentSize 的装饰层撑满。
        //   否则内部的 content（例如迷你条的进度条，用 align(BottomCenter) 定位）
        //   会按「被撑开的高度」对齐，那条进度线就会跑到画面中间（用户截图确认）。
        //   wrapContentSize 让 Box 的尺寸由 content 决定，装饰层再 matchParentSize 跟随。
        Box(modifier = Modifier.wrapContentSize()) {
            // ── 第一层：真·高斯模糊（Haze）──
            // 只在系统支持时挂 hazeEffect。
            // 低版本（API < 32）没有 RenderEffect，Haze 只会退化成半透明 scrim，
            // 却仍要付出整屏离屏图层的开销 —— 所以干脆不挂，保持原样外观。
            if (isRealBlurSupported) {
                Box(
                    Modifier
                        .matchParentSize()
                        .clip(shape)
                        .hazeEffect(state = effectiveState) {
                        // ★★ 必须设置 backgroundColor，否则 Haze 在
                        //    HazeEffectNode.drawEffectWithGraphicsLayer 里直接抛
                        //    IllegalArgumentException: backgroundColor not specified
                        //    → 开启磨砂玻璃时整个 App 闪退（Android 13 实测）。
                        //    这里给一个全透明色即可：让下面的渐变蒙层负责观感，
                        //    Haze 只负责模糊，不额外染色。
                        this.backgroundColor = Color.Transparent
                        // blurRadius 通过 HazeEffectScope 设置（不是直接参数）
                        this.blurRadius = blurRadius
                        // ⚠️ 不强制 blurEnabled = true。
                        //
                        //   Haze 官方 FAQ 明确说：它默认在 SDK 32+ 才开启模糊，
                        //   刻意跳过 SDK 31（Android 12），因为实测存在渲染问题
                        //   （见 chrisbanes/haze issue #77）。
                        //   可以手动置 true 强制开启，但官方建议先在真机验证。
                        //
                        //   这里跟随 Haze 的默认策略：
                        //     · Android 12L（32）+  → 真实高斯模糊
                        //     · Android 12（31）    → 降级为半透明（已知有渲染问题，不冒险）
                        //     · Android 11 及以下    → RenderEffect 不存在，自动降级
                        //   降级时下面的渐变蒙层负责兜底，观感与旧版一致，不会难看。
                        //   如果你的设备是 Android 12 且希望强制开启，
                        //   在这里加一句 `this.blurEnabled = true` 自行验证。
                    }
                )
            }

            // ── 第二层：渐变色蒙层 ──
            // ① 低版本没有真模糊时，靠它保证文字可读（观感与旧版一致）；
            // ② 高版本叠加在模糊之上，让玻璃有「光感」而不是死板的糊。
            // 必须 matchParentSize（不能用 fillMaxSize，否则会被父级最大约束撑满整屏）。
            Box(
                Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(Brush.verticalGradient(listOf(top, bottom)))
            )

            // ── 第三层：极细高光边 ──
            // 强化玻璃的边缘感（Transparent 起点不染色）
            Box(
                Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
                                Color.Transparent,
                                Color.Transparent
                            )
                        )
                    )
            )
            content()
        }
    }
}

/**
 * 带悬浮控件让位的 SnackbarHost。
 *
 * 所有页面都应该用这个，而不是裸的 `SnackbarHost(snackbarHostState)` ——
 * 否则提示条会被底部的悬浮导航胶囊 / 迷你播放条挡住
 * （用户多次反馈：任何页面弹出的 Snackbar 都会被遮）。
 *
 * 让位量来自 `LocalFloatingNavContentPadding`，与原版底栏模式下自动为 0。
 */
@Composable
fun FloatingSafeSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val padding = LocalFloatingNavContentPadding.current
    Box(
        modifier = modifier.padding(bottom = padding)
    ) {
        SnackbarHost(hostState)
    }
}
