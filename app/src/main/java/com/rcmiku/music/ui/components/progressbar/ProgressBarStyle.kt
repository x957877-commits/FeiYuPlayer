package com.rcmiku.music.ui.components.progressbar

import androidx.compose.ui.graphics.Color

/**
 * 进度条**轨道**样式。
 *
 * 第一步只做几何上简单、且在任何屏幕密度下都清晰的几种。
 * 波浪 / 分段 / 圆点需要逐像素路径计算，留到第二步再补。
 */
enum class TrackStyle {
    /** 标准：圆角细条（Material 默认观感） */
    STANDARD,

    /** 圆角：末端为大圆角，整体更柔和 */
    ROUNDED,

    /** 细线：极细，弱化存在感 */
    THIN,

    /** 粗条：厚重醒目 */
    THICK,

    /** 渐变：已播放部分为渐变色 */
    GRADIENT,
}

/**
 * 进度条**滑块**（拖动点）样式。
 *
 * 只包含能用基本图元画出的形状。
 * 花朵 / 心形 / 饼干 / 蓬松 需要手写 Path，留到第二步。
 */
enum class ThumbStyle {
    /** 不显示滑块 */
    NONE,

    /** 默认小圆点 */
    DEFAULT,

    /** 圆形（比默认稍大） */
    CIRCLE,

    /** 方形（圆角很小） */
    SQUARE,

    /** 胶囊（横向长圆形） */
    CAPSULE,

    /** 菱形（旋转 45° 的方形） */
    DIAMOND,
}

/** 进度条的完整外观配置。 */
data class ProgressBarStyle(
    val track: TrackStyle = TrackStyle.STANDARD,
    val thumb: ThumbStyle = ThumbStyle.DEFAULT,
    /** 播放时让滑块持续旋转（对圆形/方形等对称形状无明显效果，主要为第二步的异形滑块准备） */
    val spinWhilePlaying: Boolean = false,
)

/** 轨道各样式对应的绘制参数。 */
data class TrackMetrics(
    val height: Float,
    val corner: Float,
)

internal fun TrackStyle.metrics(trackHeightPx: Float): TrackMetrics = when (this) {
    TrackStyle.THIN -> TrackMetrics(trackHeightPx * 0.45f, trackHeightPx * 0.22f)
    TrackStyle.THICK -> TrackMetrics(trackHeightPx * 1.6f, trackHeightPx * 0.8f)
    TrackStyle.ROUNDED -> TrackMetrics(trackHeightPx, trackHeightPx * 0.5f)
    TrackStyle.STANDARD -> TrackMetrics(trackHeightPx, trackHeightPx * 0.5f)
    TrackStyle.GRADIENT -> TrackMetrics(trackHeightPx, trackHeightPx * 0.5f)
}

/** 滑块尺寸（相对轨道高度的倍数）。 */
internal fun ThumbStyle.radiusFactor(): Float = when (this) {
    ThumbStyle.NONE -> 0f
    ThumbStyle.DEFAULT -> 1.3f
    ThumbStyle.CIRCLE -> 1.9f
    ThumbStyle.SQUARE -> 1.7f
    ThumbStyle.CAPSULE -> 1.7f
    ThumbStyle.DIAMOND -> 1.9f
}

internal fun ThumbStyle.displayName(): String = when (this) {
    ThumbStyle.NONE -> "无"
    ThumbStyle.DEFAULT -> "默认"
    ThumbStyle.CIRCLE -> "圆形"
    ThumbStyle.SQUARE -> "方形"
    ThumbStyle.CAPSULE -> "胶囊"
    ThumbStyle.DIAMOND -> "菱形"
}

internal fun TrackStyle.displayName(): String = when (this) {
    TrackStyle.STANDARD -> "标准"
    TrackStyle.ROUNDED -> "圆角"
    TrackStyle.THIN -> "细线"
    TrackStyle.THICK -> "粗条"
    TrackStyle.GRADIENT -> "渐变"
}

/** 渐变样式用的双色。 */
internal fun TrackStyle.gradientColors(base: Color, alt: Color): Pair<Color, Color> =
    when (this) {
        TrackStyle.GRADIENT -> base to alt
        else -> base to base
    }
