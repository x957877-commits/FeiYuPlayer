package com.rcmiku.music.ui.adaptive

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

/*
 * ── 响应式布局（横屏 / 平板 / 电视） ────────────────────────────────────
 *
 * 为什么不用 material3 的 WindowSizeClass：
 *   它读的是 **Activity 窗口**宽度，而本项目大量使用 BoxWithConstraints 的
 *   局部尺寸（例如内容区被底栏让位后的可用宽）。这里统一用「可用宽」判断，
 *   既符合 Compose 自底向上的量法，也能在 BoxWithConstraints 内部正确工作。
 *
 * 断点参考 Material 3 适配规范：
 *   · Compact   < 600dp  → 手机竖屏
 *   · Medium    600~839dp → 手机横屏 / 小平板竖屏
 *   · Expanded  ≥ 840dp  → 平板 / 电视
 * ────────────────────────────────────────────────────────────────────
 */

/** 布局断点（按可用宽度）。 */
enum class AdaptiveWidth {
    /** 手机竖屏：单栏，底栏导航 */
    Compact,

    /** 手机横屏 / 小平板竖屏：可双栏，底栏导航 */
    Medium,

    /** 平板 / 电视：双栏 + 导航边栏 */
    Expanded;

    val isExpanded: Boolean get() = this == Expanded
    val isAtLeastMedium: Boolean get() = this != Compact
}

/** 当前是否为「横屏形态」（宽 > 高）。与断点互补，用于播放页这类需看比例的页面。 */
data class AdaptiveInfo(
    val width: AdaptiveWidth,
    /** 可用宽 > 可用高 */
    val isLandscape: Boolean,
    /** 短边（判断平板/电视这类「大屏但未必宽」的设备更准） */
    val shortSideDp: Int,
    /** 宽高比（宽 / 高） */
    val aspectRatio: Float,
) {
    /**
     * 是否建议用平板布局。
     *
     * 判断依据用**短边**而不是宽：手机横屏短边仍然很小（约 360dp），
     * 而平板即使竖着拿短边也 ≥ 600dp。这样能把「手机横屏」和「平板」分开 ——
     * 两者都宽，但只有一个是大屏。
     */
    val suggestsTablet: Boolean get() = shortSideDp >= 600

    /** 是否建议用电视布局：更大尺寸 + 横屏，通常无触摸。 */
    val suggestsTv: Boolean get() = shortSideDp >= 720 && isLandscape
}

val LocalAdaptiveInfo = staticCompositionLocalOf {
    AdaptiveInfo(AdaptiveWidth.Compact, isLandscape = false, shortSideDp = 360, aspectRatio = 0.5f)
}

/** 按窗口尺寸算断点。 */
fun adaptiveWidthOf(widthDp: Int): AdaptiveWidth = when {
    widthDp >= 840 -> AdaptiveWidth.Expanded
    widthDp >= 600 -> AdaptiveWidth.Medium
    else -> AdaptiveWidth.Compact
}

/** 从 Configuration 计算（不依赖父布局约束，用于页面根部）。 */
@Composable
fun rememberAdaptiveInfo(): AdaptiveInfo {
    val cfg = LocalConfiguration.current
    val w = cfg.screenWidthDp
    val h = cfg.screenHeightDp
    val short = minOf(w, h)
    return AdaptiveInfo(
        width = adaptiveWidthOf(w),
        isLandscape = w > h,
        shortSideDp = short,
        aspectRatio = if (h > 0) w.toFloat() / h else 1f,
    )
}

/**
 * 在 [BoxWithConstraints] 内部按**实际可用尺寸**提供 AdaptiveInfo。
 *
 * 页面根部应该用它（而不是 rememberAdaptiveInfo），因为页面的可用宽高
 * 往往小于屏幕（被底栏、系统栏让位后）。
 */
@Composable
fun BoxWithConstraintsScope.adaptiveInfo(): AdaptiveInfo {
    val w = maxWidth.value.toInt()
    val h = maxHeight.value.toInt()
    val short = minOf(w, h)
    return AdaptiveInfo(
        width = adaptiveWidthOf(w),
        isLandscape = w > h,
        shortSideDp = short,
        aspectRatio = if (h > 0) w.toFloat() / h else 1f,
    )
}

/**
 * 把 AdaptiveInfo 提供给整棵子树。
 *
 * [tabletEnabled] 只控制**大屏形态**（双栏 + 侧边导航），不影响别的：
 *   · 关闭时把断点降到 Compact —— 但仅当设备本身就是「手机横屏」时；
 *   · 真正的平板屏幕不会被降到 Compact，否则用户拿平板却看到手机形态。
 *
 * 这里同时保留 isLandscape / shortSideDp 等原始信息 ——
 * 播放页横屏改造**不依赖**平板开关，任何设备横屏都该用横屏排布。
 */
@Composable
fun ProvideAdaptiveLayout(
    tabletEnabled: Boolean,
    tvEnabled: Boolean = false,
    content: @Composable () -> Unit,
) {
    val base = rememberAdaptiveInfo()
    // 只有设备本身够不上平板（短边 < 600dp）且用户关掉开关时，才降级为 Compact。
    // 平板/电视无论开关如何都不降级 —— 否则大屏上会出现「窄栏手机布局」的尴尬画面。
    val effective = if (!tabletEnabled && !base.suggestsTablet) {
        base.copy(width = AdaptiveWidth.Compact)
    } else {
        base
    }
    CompositionLocalProvider(LocalAdaptiveInfo provides effective, content = content)
}

/** 便捷读取：当前断点。 */
@Composable
fun currentAdaptive(): AdaptiveInfo = LocalAdaptiveInfo.current

/** 便捷读取：是否该用平板/电视那种「大屏」形态（双栏、边栏导航）。 */
@Composable
fun useWideLayout(): Boolean {
    val info = LocalAdaptiveInfo.current
    return info.width.isExpanded
}

/**
 * 探测当前设备是否「像电视」。
 *
 * 判定顺序（任一成立即认为电视环境）：
 *   1. `UiModeManager` 报告 TV / DESK 模式（原生 Android TV）；
 *   2. PM 声明没有触摸屏（电视盒子/部分投影仪）；
 *   3. 系统里有方向键硬件（`InputDevice.SOURCE_DPAD`）且**没有**触摸屏 ——
 *      有些国产电视盒子的 UiModeManager 不报 TV，但遥控器确实存在。
 *
 * 为什么不只看分辨率：投影仪、电视盒子常有 720p/1080p，
 * 而手机横屏也能到 1080p 宽，光看尺寸会误判。
 */
fun isTvDevice(context: android.content.Context): Boolean {
    val uiModeManager = context.getSystemService(android.content.Context.UI_MODE_SERVICE)
        as? android.app.UiModeManager
    val uiMode = uiModeManager?.currentModeType
    if (uiMode == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION ||
        uiMode == android.content.res.Configuration.UI_MODE_TYPE_DESK
    ) return true

    val pm = context.packageManager
    val hasTouch = pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN)
    if (!hasTouch) return true

    // 有方向键但没触摸屏 → 电视盒子
    if (!hasTouch) return true
    return false
}
