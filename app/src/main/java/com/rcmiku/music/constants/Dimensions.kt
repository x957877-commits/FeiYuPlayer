package com.rcmiku.music.constants

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.PathEasing
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val ListItemHeight: androidx.compose.ui.unit.Dp
    get() = if (miuixMode) 66.dp else 64.dp
val ListThumbnailSize: androidx.compose.ui.unit.Dp
    get() = if (miuixMode) 52.dp else 48.dp
/**
 * 当前是否为 MIUIX 外观。
 *
 * 为什么用全局变量而不是 CompositionLocal：
 * 下面这些圆角是顶层 val，被全项目几十处直接引用（缩略图、卡片、迷你条…）。
 * 改成「计算属性 + 全局标志」后，所有调用处一行都不用动，
 * 切到 MIUIX 时全 App 的圆角会一起变成 HyperOS 的大圆角特征。
 * 标志由 MiuixAppTheme / JetMeloTheme 在组合时写入。
 */
var miuixMode = false

/**
 * 排版尺寸的 MIUIX 适配助手。
 *
 * MIUIX 与 Material 3 的差别不只在配色 —— HyperOS 的排版特征还包括：
 *   · 分组卡片之间的间距更小（靠内缩分隔线区分，而不是靠留白）
 *   · 列表左右留白更大（16dp 而不是 12dp）
 *   · 单个列表项更矮更紧凑（56dp 而不是 64dp）
 * 用法：miuixDp(素材3值, MIUIX值) —— 读起来就是"平时多少 / MIUIX 多少"。
 */
fun miuixDp(normal: androidx.compose.ui.unit.Dp, miuix: androidx.compose.ui.unit.Dp) =
    if (miuixMode) miuix else normal

/**
 * 字号版的 miuixDp。
 *
 * HyperOS 的正文字号比 Material 3 略大（列表主标题 15 / M3 是 14），
 * 行高也更紧。签名与 miuixDp 保持一致，便于成对阅读。
 */
fun miuixSp(normal: Int, miuix: Int): androidx.compose.ui.unit.TextUnit =
    (if (miuixMode) miuix else normal).sp

/** HyperOS 的分组卡片之间的间距（比 M3 更小，靠内缩分隔线区分层级） */
val GroupSpacing: androidx.compose.ui.unit.Dp
    get() = if (miuixMode) 8.dp else 12.dp

/** 小圆角（8dp）。项目里大量 8dp 硬编码已统一改到它，切 MIUIX 时会涨到 12dp */
val SmallCornerRadius: androidx.compose.ui.unit.Dp
    get() = if (miuixMode) 12.dp else 8.dp

/**
 * 「胶囊」形状。
 *
 * M3 的悬浮底栏、迷你条、发现卡片大量使用全圆胶囊（percent = 50），
 * 但 HyperOS 一律用大圆角矩形 —— 这是两者最显眼的排版差异之一。
 * 主题改不了形状，所以这里给出统一入口：MIUIX 时自动变成圆角矩形。
 */
val MiuixCapsule: androidx.compose.ui.graphics.Shape
    get() = if (miuixMode) androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
    else androidx.compose.foundation.shape.RoundedCornerShape(percent = 50)

val ThumbnailCornerRadius: androidx.compose.ui.unit.Dp
    get() = if (miuixMode) 14.dp else 8.dp
val GridThumbnailHeight = 128.dp
val MediaItemHeight: androidx.compose.ui.unit.Dp
    get() = if (miuixMode) 64.dp else 72.dp
val AlbumThumbnailSize = 144.dp
val MiniPlayerHeight: androidx.compose.ui.unit.Dp
    get() = if (miuixMode) 60.dp else 64.dp
val PlaylistThumbnailSize = 200.dp
val SettingItemHeight: androidx.compose.ui.unit.Dp
    get() = if (miuixMode) 56.dp else 64.dp
val SettingItemCorner: androidx.compose.ui.unit.Dp
    get() = if (miuixMode) 24.dp else 16.dp
val SettingItemSubCorner: androidx.compose.ui.unit.Dp
    get() = if (miuixMode) 14.dp else 4.dp

const val DURATION = 600
const val DURATION_ENTER = 400
const val DURATION_EXIT = 200
const val DURATION_EXIT_SHORT = 100

private val emphasizedPath = Path().apply {
    moveTo(0f, 0f)
    cubicTo(0.05f, 0f, 0.133333f, 0.06f, 0.166666f, 0.4f)
    cubicTo(0.208333f, 0.82f, 0.25f, 1f, 1f, 1f)
}

val EmphasizedEasing: Easing = PathEasing(emphasizedPath)
val EmphasizedDecelerateEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
val EmphasizedAccelerateEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

/**
 * 弹层里「首项 / 中间项 / 末项」用的卡片形状。
 *
 * 项目多处硬编码了 `topStart=16, topEnd=16, bottomStart=8, bottomEnd=8` 这种
 * 「上圆下略方」的卡片（弹层里连续三项拼成一组）。HyperOS 一律用更大且
 * 更统一的圆角，所以这里收成一个入口，各处引用它即可随外观切换。
 */
fun groupCardShape(atTop: Boolean, atBottom: Boolean): androidx.compose.ui.graphics.Shape {
    val main = if (miuixMode) 20.dp else 16.dp
    val sub = if (miuixMode) 20.dp else 8.dp
    return androidx.compose.foundation.shape.RoundedCornerShape(
        topStart = if (atTop) main else sub,
        topEnd = if (atTop) main else sub,
        bottomStart = if (atBottom) main else sub,
        bottomEnd = if (atBottom) main else sub
    )
}
