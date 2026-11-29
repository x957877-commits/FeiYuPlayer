package com.rcmiku.music.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.renderscript.Allocation
import android.renderscript.Element
import android.renderscript.RenderScript
import android.renderscript.ScriptIntrinsicBlur
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import kotlin.math.max

/**
 * 专辑封面模糊图（用于大色块播放页背景）。
 *
 * 为什么不用 `Modifier.blur`：它依赖 RenderEffect，**Android 12 以下完全无效**。
 * 这里改成自己实现：小尺寸解码 → 盒式模糊（横竖各两轮，近似高斯）→ 交给 GPU 双线性放大。
 * 全版本效果一致，而且因为只处理 48×48 的图，开销可以忽略。
 */
@Composable
fun rememberBlurredArtwork(
    model: Any?,
    radius: Int = 7,
    downscale: Int = 48
): ImageBitmap? {
    val key = "$model|$radius|$downscale"
    val context = LocalContext.current
    var result by remember(key) { mutableStateOf(CACHE[key]) }

    LaunchedEffect(key) {
        if (model == null || result != null) return@LaunchedEffect
        result = runCatching {
            val request = ImageRequest.Builder(context)
                .data(model)
                .size(downscale)
                .build()
            val image = SingletonImageLoader.get(context).execute(request).image
            val loaded = (image as? BitmapImage)?.bitmap ?: return@runCatching null
            // 硬件位图不能 getPixels，先转成软件位图。
            // Bitmap.Config.HARDWARE 是 API 26 才有的常量 —— 低版本直接引用会抛
            // NoSuchFieldError，导致背景模糊永远拿不到图（表现为「整个播放页没有模糊」）。
            val bitmap = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                loaded.config == Bitmap.Config.HARDWARE
            ) {
                loaded.copy(Bitmap.Config.ARGB_8888, false) ?: return@runCatching null
            } else loaded
            blurBitmap(context, bitmap, radius).asImageBitmap().also { CACHE[key] = it }
        }.getOrNull()
    }
    return result
}

/**
 * 悬浮控件的背景 —— **与歌词页完全同一种模糊**：
 *
 *   1. 封面 → [rememberBlurredArtwork]（默认 radius=7 / downscale=48，
 *      与歌词页同一个缓存 key，所以两者共用同一张模糊图）；
 *   2. 用 [FilterQuality.Low] 放大铺满（双线性，柔和不发块）；
 *   3. 叠一层**垂直渐变**表面色压暗保证可读性。
 *
 * 之前的错：downscale 24 + radius 22 会把图糊成一块纯色，再叠 0.6 的实心蒙层，
 * 结果完全看不出模糊；蒙层也必须用渐变而不是整片实色。
 */
@Composable
fun androidx.compose.foundation.layout.BoxScope.BlurredSurfaceBackground(
    model: Any?,
    scrimTopAlpha: Float = 0.42f,
    scrimBottomAlpha: Float = 0.68f
) {
    val blurred = rememberBlurredArtwork(model)
    if (blurred != null) {
        androidx.compose.foundation.Image(
            bitmap = blurred,
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
            modifier = androidx.compose.ui.Modifier.matchParentSize()
        )
    } else {
        androidx.compose.foundation.layout.Box(
            modifier = androidx.compose.ui.Modifier
                .matchParentSize()
                .background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh)
        )
    }
    androidx.compose.foundation.layout.Box(
        modifier = androidx.compose.ui.Modifier
            .matchParentSize()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(
                        androidx.compose.material3.MaterialTheme.colorScheme.surface.copy(alpha = scrimTopAlpha),
                        androidx.compose.material3.MaterialTheme.colorScheme.surface.copy(alpha = scrimBottomAlpha)
                    )
                )
            )
    )
}

/** 只保留最近几张，避免一直增长。 */
private val CACHE = object : LinkedHashMap<String, ImageBitmap>(4, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 3
}

/**
 * 模糊入口：优先使用 RenderScript 的 [ScriptIntrinsicBlur]（真高斯模糊，
 * Android 11 可用且比手写盒式模糊更细腻、更快），不可用时退回 [boxBlur]。
 */
internal fun blurBitmap(context: Context, source: Bitmap, radius: Int): Bitmap {
    if (radius <= 0) return source
    val work = if (source.config == Bitmap.Config.ARGB_8888 && source.isMutable) {
        source
    } else {
        source.copy(Bitmap.Config.ARGB_8888, true) ?: return source
    }
    return runCatching { renderScriptBlur(context, work, radius) }.getOrElse { boxBlur(work, radius) }
}

@Suppress("DEPRECATION")
private var cachedRenderScript: RenderScript? = null

@Suppress("DEPRECATION")
private fun getRenderScript(context: Context): RenderScript =
    cachedRenderScript ?: RenderScript.create(context.applicationContext)
        .also { cachedRenderScript = it }

@Suppress("DEPRECATION")
private fun renderScriptBlur(context: Context, source: Bitmap, radius: Int): Bitmap {
    val rs = getRenderScript(context)
    val input = Allocation.createFromBitmap(rs, source)
    val output = Allocation.createTyped(rs, input.type)
    val blur = ScriptIntrinsicBlur.create(rs, Element.U8_4(rs))
    try {
        blur.setRadius(radius.coerceIn(1, 25).toFloat())
        blur.setInput(input)
        blur.forEach(output)
        output.copyTo(source)
    } finally {
        runCatching { input.destroy() }
        runCatching { output.destroy() }
        runCatching { blur.destroy() }
    }
    return source
}

/** 盒式模糊（横竖各两轮 ≈ 高斯）。RenderScript 不可用时的兜底实现。 */
internal fun boxBlur(source: Bitmap, radius: Int): Bitmap {
    val width = source.width
    val height = source.height
    if (width <= 1 || height <= 1) return source
    val clampedRadius = radius.coerceIn(1, max(1, minOf(width, height) / 2))

    val pixels = IntArray(width * height)
    source.getPixels(pixels, 0, width, 0, 0, width, height)

    // 预乘 alpha 后再模糊：否则透明像素的 RGB(0) 会被一起平均进来，
    // 导致颜色发灰、边缘出现脏边与黑晕（这是之前「模糊发灰」的根因）。
    premultiply(pixels)

    // 3 轮盒式模糊 ≈ 高斯（参考实现用的是真高斯 ImageFilter.blur；
    // 这里在无法使用 GPU 滤波的 Android 11 上用 3 轮盒式逼近，消除两轮时的方块感）
    var data = pixels
    repeat(3) {
        data = blurPass(data, width, height, clampedRadius, horizontal = true)
        data = blurPass(data, width, height, clampedRadius, horizontal = false)
    }

    unpremultiply(data)
    return Bitmap.createBitmap(data, width, height, Bitmap.Config.ARGB_8888)
}

private fun premultiply(pixels: IntArray) {
    for (i in pixels.indices) {
        val color = pixels[i]
        val a = (color ushr 24) and 0xFF
        if (a == 255) continue
        if (a == 0) {
            pixels[i] = 0
            continue
        }
        val r = ((color ushr 16) and 0xFF) * a / 255
        val g = ((color ushr 8) and 0xFF) * a / 255
        val b = (color and 0xFF) * a / 255
        pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}

private fun unpremultiply(pixels: IntArray) {
    for (i in pixels.indices) {
        val color = pixels[i]
        val a = (color ushr 24) and 0xFF
        if (a == 255) continue
        if (a == 0) {
            pixels[i] = 0
            continue
        }
        val r = (((color ushr 16) and 0xFF) * 255 / a).coerceAtMost(255)
        val g = (((color ushr 8) and 0xFF) * 255 / a).coerceAtMost(255)
        val b = ((color and 0xFF) * 255 / a).coerceAtMost(255)
        pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}

/** 滑动窗口盒式模糊，按行或按列处理一次。 */
private fun blurPass(input: IntArray, width: Int, height: Int, radius: Int, horizontal: Boolean): IntArray {
    val output = IntArray(input.size)
    val outer = if (horizontal) height else width
    val inner = if (horizontal) width else height
    val window = 2 * radius + 1

    fun index(outerIndex: Int, innerIndex: Int) =
        if (horizontal) outerIndex * width + innerIndex else innerIndex * width + outerIndex

    for (o in 0 until outer) {
        var sa = 0
        var sr = 0
        var sg = 0
        var sb = 0

        // 初始化窗口（边界按最近像素补齐）
        for (i in -radius..radius) {
            val c = input[index(o, i.coerceIn(0, inner - 1))]
            sa += (c ushr 24) and 0xFF
            sr += (c ushr 16) and 0xFF
            sg += (c ushr 8) and 0xFF
            sb += c and 0xFF
        }

        for (i in 0 until inner) {
            output[index(o, i)] =
                ((sa / window) shl 24) or ((sr / window) shl 16) or ((sg / window) shl 8) or (sb / window)

            val add = input[index(o, (i + radius + 1).coerceAtMost(inner - 1))]
            val remove = input[index(o, (i - radius).coerceAtLeast(0))]
            sa += ((add ushr 24) and 0xFF) - ((remove ushr 24) and 0xFF)
            sr += ((add ushr 16) and 0xFF) - ((remove ushr 16) and 0xFF)
            sg += ((add ushr 8) and 0xFF) - ((remove ushr 8) and 0xFF)
            sb += (add and 0xFF) - (remove and 0xFF)
        }
    }
    return output
}
