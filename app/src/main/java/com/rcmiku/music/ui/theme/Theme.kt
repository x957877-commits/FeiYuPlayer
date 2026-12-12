package com.rcmiku.music.ui.theme

import com.rcmiku.music.constants.miuixMode
import androidx.compose.runtime.remember
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = Purple80,
    secondary = PurpleGrey80,
    tertiary = Pink80
)

private val LightColorScheme = lightColorScheme(
    primary = Purple40,
    secondary = PurpleGrey40,
    tertiary = Pink40

    /* Other default colors to override
    background = Color(0xFFFFFBFE),
    surface = Color(0xFFFFFBFE),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color(0xFF1C1B1F),
    onSurface = Color(0xFF1C1B1F),
    */
)

@Composable
fun JetMeloTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    /** 用户在设置里自定义的主题色；null 表示使用默认配色/动态取色 */
    customColor: Color? = null,
    content: @Composable () -> Unit
) {
    // 默认（类安卓）外观：复位全局圆角标志，避免与 MIUIX 模式互相污染
    miuixMode = false
    // ★ 性能关键：dynamicLight/DarkColorScheme 每次调用都要向系统查询动态色，
    //   而 Theme 位于整个 UI 树的根 —— 不 remember 的话每次重组都会重建配色方案，
    //   直接让整棵树失效（播放时每秒都在重组 → 掉帧 + 高功耗）。
    val context = LocalContext.current
    val base = remember(darkTheme, dynamicColor, context) {
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

            darkTheme -> DarkColorScheme
            else -> LightColorScheme
        }
    }
    // 自定义主题色：由用户选定的颜色派生主色与其容器色（同样要 remember）
    val colorScheme = remember(base, customColor) {
        if (customColor == null) base else base.withAccent(customColor)
    }

    // ★ 应用全局字体：用户在设置里导入字体后，整个界面的字体都换成它。
    //   与「歌词字体」独立（歌词页有自己的设置）。
    val appFont = com.rcmiku.music.ui.components.rememberAppFontFamily()
    val typography = if (appFont != null) {
        remember(appFont) { Typography.withFontFamily(appFont) }
    } else {
        Typography
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        content = content
    )
}
