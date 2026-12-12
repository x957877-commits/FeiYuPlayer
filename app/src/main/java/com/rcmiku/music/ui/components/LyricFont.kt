package com.rcmiku.music.ui.components

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

/**
 * 歌词可用字体。
 *
 * 只使用 Compose / Android 平台**自带**的字体族，不打包字体文件：
 *   · 体积零增长（否则每种字体都要塞几百 KB~几 MB 进 APK）
 *   · 各机型都可用（不依赖 /system/fonts 下某个具体文件名）
 *   · 中文渲染正常（SansSerif / Serif 在中文环境都会回落到系统的思源黑体/宋体）
 *
 * @param weight 该字体默认使用的字重（圆体/手写体偏细，用 Medium 更耐看）
 */
enum class LyricFont(val family: FontFamily, val weight: FontWeight, val style: FontStyle) {
    /** 系统默认（与 App 其它文字一致） */
    DEFAULT(FontFamily.Default, FontWeight.SemiBold, FontStyle.Normal),

    /** 无衬线（黑体，最清晰） */
    SANS(FontFamily.SansSerif, FontWeight.SemiBold, FontStyle.Normal),

    /** 衬线（宋体感，更有「歌词」气质） */
    SERIF(FontFamily.Serif, FontWeight.Normal, FontStyle.Normal),

    /** 等宽（机械感，偏小众） */
    MONO(FontFamily.Monospace, FontWeight.Normal, FontStyle.Normal),

    /** 手写体（Compose 的 Cursive，中文会回落到系统手写/默认字体） */
    CURSIVE(FontFamily.Cursive, FontWeight.Medium, FontStyle.Italic),

    /**
     * 用户导入的字体。实际 FontFamily 在运行时从私有目录加载，
     * 这里给 Default 占位 —— 取值时必须走 resolveFamily()。
     */
    CUSTOM(FontFamily.Default, FontWeight.Normal, FontStyle.Normal),
}

internal fun LyricFont.displayName(): String = when (this) {
    LyricFont.DEFAULT -> "默认"
    LyricFont.SANS -> "黑体"
    LyricFont.SERIF -> "宋体"
    LyricFont.MONO -> "等宽"
    LyricFont.CURSIVE -> "手写"
    LyricFont.CUSTOM -> "自定义"
}

/** 从偏好里的字符串安全还原枚举。 */
internal fun lyricFontFromName(name: String?): LyricFont =
    runCatching { LyricFont.valueOf(name.orEmpty()) }.getOrDefault(LyricFont.DEFAULT)

/**
 * 取得实际使用的 FontFamily。
 *
 * CUSTOM 需要运行时从文件加载（可能失败，此时回退 Default），
 * 其它枚举直接返回自带字体族。
 */
fun LyricFont.resolveFamily(
    context: android.content.Context,
    customFontId: String? = null,
): FontFamily =
    if (this == LyricFont.CUSTOM) {
        // 支持多个自定义字体：按 id 取具体那个；id 为空时退回清单第一个
        val id = customFontId?.takeIf { it.isNotBlank() }
            ?: CustomFontStore.list(context).firstOrNull()?.id
        id?.let { CustomFontStore.fontFamily(context, it) } ?: FontFamily.Default
    } else family

/**
 * 把 Compose 的 FontFamily 解析成 Android 的 Typeface。
 *
 * 为什么需要：`BlurredText` 走的是「把文字画成位图再模糊」的路径，
 * 用的是 Android 原生 `TextPaint` + `Typeface`，拿不到 Compose 的字体解析器。
 * 而自定义字体是运行时从文件加载的，必须显式转成 Typeface 才能用上。
 *
 * 处理原则：
 *   · 系统内置族（Default/SansSerif/Serif/Monospace/Cursive）→ 对应常量；
 *   · 自定义字体 → 从私有目录的文件直接 createFromFile；
 *   · 任何失败都返回 null，由调用方回退到 Typeface.DEFAULT。
 */
fun resolveTypeface(
    context: android.content.Context,
    fontFamily: FontFamily,
    weight: FontWeight,
    style: FontStyle,
): android.graphics.Typeface? {
    val bold = weight.weight >= 600
    val italic = style == FontStyle.Italic
    val base: android.graphics.Typeface = when (fontFamily) {
        FontFamily.SansSerif -> android.graphics.Typeface.SANS_SERIF
        FontFamily.Serif -> android.graphics.Typeface.SERIF
        FontFamily.Monospace -> android.graphics.Typeface.MONOSPACE
        // Android 没有 CURSIVE 常量，手写体回退到默认（Compose 侧仍用 Cursive）
        FontFamily.Cursive -> android.graphics.Typeface.DEFAULT
        FontFamily.Default -> android.graphics.Typeface.DEFAULT
        else -> {
            // 自定义字体：按当前选中的 id 从私有目录加载
            val id = CustomFontStore.list(context).firstOrNull()?.id ?: return null
            val f = java.io.File(context.filesDir, "fonts").listFiles()?.firstOrNull {
                it.name.startsWith(id + ".") || it.name == "$id.ttf"
            }
            return f?.let {
                runCatching { android.graphics.Typeface.createFromFile(it) }.getOrNull()
            } ?: android.graphics.Typeface.DEFAULT
        }
    }
    return runCatching {
        android.graphics.Typeface.create(
            base,
            when {
                bold && italic -> android.graphics.Typeface.BOLD_ITALIC
                bold -> android.graphics.Typeface.BOLD
                italic -> android.graphics.Typeface.ITALIC
                else -> android.graphics.Typeface.NORMAL
            }
        )
    }.getOrDefault(base)
}
