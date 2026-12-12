package com.rcmiku.music.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

/** 解析 #RRGGBB / #AARRGGBB，失败返回 null */
fun parseHexColor(hex: String): Color? {
    val cleaned = hex.trim().removePrefix("#")
    if (cleaned.length != 6 && cleaned.length != 8) return null
    val value = cleaned.toLongOrNull(16) ?: return null
    return if (cleaned.length == 6) Color(0xFF000000L or value) else Color(value)
}

/** 输出 #RRGGBB */
fun Color.toHex(): String = String.format("#%06X", toArgb() and 0xFFFFFF)

/** 提高亮度（用于深色主题下让强调色更醒目） */
fun Color.lighten(factor: Float = 0.25f): Color = Color(
    red = (red + (1f - red) * factor).coerceIn(0f, 1f),
    green = (green + (1f - green) * factor).coerceIn(0f, 1f),
    blue = (blue + (1f - blue) * factor).coerceIn(0f, 1f),
    alpha = alpha
)

/** 降低亮度（用于浅色主题下做 onXxxContainer） */
fun Color.darken(factor: Float = 0.25f): Color = Color(
    red = (red * (1f - factor)).coerceIn(0f, 1f),
    green = (green * (1f - factor)).coerceIn(0f, 1f),
    blue = (blue * (1f - factor)).coerceIn(0f, 1f),
    alpha = alpha
)

/**
 * 用用户选择的强调色替换配色方案中的主色。
 * 只覆盖与主色相关的角色，其余（背景、表面、文本等）保持原有方案不变。
 */
fun ColorScheme.withAccent(accent: Color?): ColorScheme {
    if (accent == null) return this
    val dark = background.luminance() < 0.5f
    val primaryColor = if (dark) accent.lighten(0.18f) else accent
    return copy(
        primary = primaryColor,
        onPrimary = if (primaryColor.luminance() > 0.55f) Color.Black else Color.White,
        primaryContainer = primaryColor.copy(alpha = if (dark) 0.30f else 0.16f).compositeOver(background),
        onPrimaryContainer = if (dark) primaryColor.lighten(0.3f) else primaryColor.darken(0.2f),
        surfaceTint = primaryColor
    )
}

private fun Color.compositeOver(background: Color): Color {
    val a = alpha
    return Color(
        red = red * a + background.red * (1 - a),
        green = green * a + background.green * (1 - a),
        blue = blue * a + background.blue * (1 - a),
        alpha = 1f
    )
}
