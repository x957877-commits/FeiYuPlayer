package com.rcmiku.music.ui.theme

import com.rcmiku.music.constants.SmallCornerRadius
import com.rcmiku.music.constants.miuixMode
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.Typography
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/*
 * ── 关于 MIUIX ──────────────────────────────────────────────────────────
 * 源码里接的是官方库 top.yukonga.miuix.kmp，但 0.9.4 有两个硬性要求：
 *   1. compileSdk 37（Android API 37 至今未发布，Google 仓库最高 android-36）
 *   2. Kotlin 元数据版本 2.4.0（本项目 Kotlin 2.1.10，二进制不兼容）
 * 要接它必须把 Kotlin 从 2.1 升到 2.4，会连带影响 KSP / Hilt / Compose 编译器，
 * 为一个调试版外观功能做这种大升级不划算。
 * 因此这里直接按 HyperOS（MIUIX）设计规范实现配色与形状 —— 视觉一致，零依赖风险。
 * 后续若升级到 Kotlin 2.4 + API 37，可换回官方库。
 * ────────────────────────────────────────────────────────────────────────
 */

/**
 * 当前是否处于 MIUIX 外观。
 * 共用组件（TopBar / NavigationTitle / 列表项 …）读它来切换成 HyperOS 形态，
 * 这样不需要在每个页面里判断，改一处就等于改「所有地方」。
 */
val LocalIsMiuix = staticCompositionLocalOf { false }

/** HyperOS 排版：标题更大更粗、正文行高更紧（与 MIUI 观感一致） */
private val HyperTypography = Typography(
    headlineLarge = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 30.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium, lineHeight = 24.sp),
    titleSmall = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 21.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp)
)

/** HyperOS 亮色配色 */
private fun hyperLight() = lightColorScheme(
    primary = Color(0xFF3482FF), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD8E6FF), onPrimaryContainer = Color(0xFF001A41),
    secondary = Color(0xFF5B6B8C), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDDE4F5), onSecondaryContainer = Color(0xFF16213A),
    tertiaryContainer = Color(0xFFE8E0FF),
    background = Color(0xFFF7F7F9), onBackground = Color(0xFF191919),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF191919),
    surfaceVariant = Color(0xFFF2F2F7), onSurfaceVariant = Color(0xFF7F7F7F),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF2F2F7),
    surfaceContainerHighest = Color(0xFFE9E9EE),
    outline = Color(0xFFDCDCE0), outlineVariant = Color(0xFFE8E8EC),
    error = Color(0xFFE8503A), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD3), onErrorContainer = Color(0xFF410000)
)

/** HyperOS 暗色配色 */
private fun hyperDark() = darkColorScheme(
    primary = Color(0xFF5B95FF), onPrimary = Color(0xFF002B66),
    primaryContainer = Color(0xFF1F3F73), onPrimaryContainer = Color(0xFFD8E6FF),
    secondary = Color(0xFFB6C4DE), onSecondary = Color(0xFF26324A),
    secondaryContainer = Color(0xFF3C4A66), onSecondaryContainer = Color(0xFFDDE4F5),
    tertiaryContainer = Color(0xFF463D6B),
    background = Color(0xFF000000), onBackground = Color(0xFFEDEDED),
    surface = Color(0xFF1C1C1E), onSurface = Color(0xFFEDEDED),
    surfaceVariant = Color(0xFF2C2C2E), onSurfaceVariant = Color(0xFF8E8E93),
    surfaceContainer = Color(0xFF1C1C1E),
    surfaceContainerHigh = Color(0xFF2C2C2E),
    surfaceContainerHighest = Color(0xFF3A3A3C),
    outline = Color(0xFF3A3A3C), outlineVariant = Color(0xFF2C2C2E),
    error = Color(0xFFFF6B5A), onError = Color(0xFF5C0000),
    errorContainer = Color(0xFF8C1D18), onErrorContainer = Color(0xFFFFDAD3)
)

/** HyperOS 的大圆角特征 */
private val HyperShapes = Shapes(
    extraSmall = RoundedCornerShape(SmallCornerRadius),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    // 对话框 / 底部弹层（M3 的 AlertDialog 与 ModalBottomSheet 都取 extraLarge）
    // HyperOS 的弹层容器圆角更大
    extraLarge = RoundedCornerShape(32.dp)
)

/**
 * MIUIX（HyperOS）外观。
 *
 * 本项目的界面统一读取 MaterialTheme.colorScheme / shapes，
 * 所以这里把 HyperOS 配色与圆角桥接给 Material3 ——
 * 整个 App 立刻换成 MIUIX 观感，而无需逐个重写组件。
 */
@Composable
fun MiuixAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // 让 Dimensions 里的圆角计算属性知道当前是 MIUIX
    miuixMode = true
    MaterialTheme(
        colorScheme = if (darkTheme) hyperDark() else hyperLight(),
        shapes = HyperShapes,
        typography = HyperTypography
    ) {
        CompositionLocalProvider(LocalIsMiuix provides true, content = content)
    }
}
