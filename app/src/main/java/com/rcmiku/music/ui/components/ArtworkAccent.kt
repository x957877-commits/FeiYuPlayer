package com.rcmiku.music.ui.components

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 莫奈取色：从当前歌曲封面提取主色调，供**播放页按钮**使用。
 *
 * 与用户自定义主题色互不影响 —— 主题色只作用于其他界面，播放页按钮始终以封面取色为准；
 * 切换歌曲时会自动重新取色。
 *
 * 实现：小尺寸解码（32×32）→ 按色相分桶统计 → 取出现最多且足够鲜艳的桶的平均色，
 * 再把饱和度/明度收敛到适合做按钮色/前景色的范围。开销极小（一次 32×32 采样）。
 */
@Composable
fun rememberArtworkAccent(model: Any?, fallback: Color): Color {
    val context = LocalContext.current
    var color by remember(model) { mutableStateOf(fallback) }

    LaunchedEffect(model) {
        if (model == null) {
            color = fallback
            return@LaunchedEffect
        }
        color = withContext(Dispatchers.Default) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(model)
                    .size(48)
                    .build()
                val image = SingletonImageLoader.get(context).execute(request).image
                val loaded = (image as? BitmapImage)?.bitmap ?: return@runCatching fallback
                // Bitmap.Config.HARDWARE 是 API 26 才有的枚举常量。
                // 在 Android 5.0~7.1 上直接引用会抛 NoSuchFieldError（被 runCatching 吞掉后
                // 表现为「封面取色永远失败」）。所以先判版本再引用。
                val bitmap = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                    loaded.config == Bitmap.Config.HARDWARE
                ) {
                    loaded.copy(Bitmap.Config.ARGB_8888, false) ?: return@runCatching fallback
                } else loaded
                dominantColor(bitmap) ?: fallback
            }.getOrDefault(fallback)
        }
    }
    return color
}

private fun dominantColor(source: Bitmap): Color? {
    val size = 32
    val bitmap = Bitmap.createScaledBitmap(source, size, size, false)
    val pixels = IntArray(size * size)
    bitmap.getPixels(pixels, 0, size, 0, 0, size, size)

    // key -> [数量, r和, g和, b和]
    val vivid = HashMap<Int, IntArray>()
    val dull = HashMap<Int, IntArray>()
    val hsv = FloatArray(3)

    pixels.forEach { p ->
        val alpha = (p ushr 24) and 0xFF
        if (alpha < 200) return@forEach
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        android.graphics.Color.RGBToHSV(r, g, b, hsv)
        val key = (hsv[0] / 30f).toInt()
        val target = if (hsv[1] > 0.18f && hsv[2] > 0.15f) vivid else dull
        val bucket = target.getOrPut(key) { IntArray(4) }
        bucket[0]++; bucket[1] += r; bucket[2] += g; bucket[3] += b
    }

    val pool = if (vivid.isNotEmpty()) vivid else dull
    val best = pool.maxByOrNull { it.value[0] }?.value ?: return null
    val count = best[0].coerceAtLeast(1)
    val avg = Color(best[1] / count / 255f, best[2] / count / 255f, best[3] / count / 255f)

    // 收敛到适合做按钮色的范围：保证一定饱和度与可用明度
    val out = FloatArray(3)
    android.graphics.Color.colorToHSV(
        android.graphics.Color.rgb(
            (avg.red * 255).toInt(), (avg.green * 255).toInt(), (avg.blue * 255).toInt()
        ), out
    )
    out[1] = out[1].coerceAtLeast(0.45f)
    out[2] = out[2].coerceIn(0.45f, 0.92f)
    return Color(
        android.graphics.Color.HSVToColor(out) or (0xFF shl 24)
    )
}

/** 用封面主色调覆盖配色方案的主色系（仅作用于播放页，不影响其他界面） */
fun androidx.compose.material3.ColorScheme.withAccent(color: Color): androidx.compose.material3.ColorScheme {
    val onColor = if (color.luminance() > 0.55f) Color.Black else Color.White
    return copy(
        primary = color,
        onPrimary = onColor,
        primaryContainer = color.copy(alpha = 0.20f).compositeOver(surface),
        onPrimaryContainer = color,
        // 歌词页的「非当前行」用的是 secondary，一并纳入取色，
        // 否则歌词只有当前行跟着封面变色
        secondary = color,
        onSecondary = onColor,
        secondaryContainer = color.copy(alpha = 0.14f).compositeOver(surface),
        onSecondaryContainer = color,
        tertiary = color,
        surfaceTint = color
    )
}
