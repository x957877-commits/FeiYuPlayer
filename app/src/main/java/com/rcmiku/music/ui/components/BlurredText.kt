package com.rcmiku.music.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.isSpecified
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** 位图相对文字区域向外多出的边距（位图像素），避免模糊被裁成硬边。 */
private const val EDGE_PADDING_PX = 2

/**
 * 文字位图按 1:1 渲染。
 *
 * 之前为了省性能用了 0.5 倍再放大，结果模糊后的字发虚、有块状感 ——
 * 因为模糊是在低分辨率图上做的。RenderScript 模糊本身很快，
 * 加上位图在后台线程渲染并有缓存，所以这里改回全分辨率，模糊才干净。
 */
private const val RENDER_SCALE = 0.6f

/**
 * 模糊半径量化步长（节点像素）。
 *
 * 半径是随动画连续变化的，若每一帧都按新半径重建位图，会产生大量 100KB 级位图分配，
 * 引发 GC 抖动。量化后动画过程中只会出现少量离散档位，渲染次数大幅下降。
 */
// 模糊半径的量化步长（先量化再取整，减少动画期间的位图重算次数）。
//
// 原来 2.5px：一段 0→20px 的动画会经过约 13 个不同半径档（2.5*0.6≈1.5px/档），
// 每档都是一次新的 CPU 位图模糊。步长放大到 6px 后只剩 5~6 档，
// 视觉上因模糊本就柔和、几乎看不出跳跃，但重算次数减少一半以上。
private const val RADIUS_QUANTUM_PX = 6f

/**
 * 带模糊的文本（歌词页非当前行虚化）。
 *
 * 设计要点：
 * 1. **排版交给真实 [Text]**（仅在位图就绪后把文字设为透明），
 *    因此尺寸/换行与普通文本逐像素一致 —— 不会左右留白，也不会因行高变化打断滚动。
 * 2. **位图在后台线程渲染并按 LRU 缓存**，绘制阶段只做一次 `drawImage`，滚动不掉帧。
 * 3. **透明度用图层（[alpha]）实现、不写进位图**，这样透明度可以逐帧平滑动画，
 *    而不会导致位图缓存失效、每帧重渲染。
 * 4. 位图**四周多留边距再模糊**、按原位 1:1 贴上，模糊能自然向外扩散，边缘不突兀。
 *
 * 不依赖 `Modifier.blur`（其依赖 RenderEffect，Android 12 以下无效）。
 *
 * @param blurRadiusPx 模糊半径（像素，可随动画变化）。小于 1 个位图像素时直接用清晰文本。
 */
@Composable
fun BlurredText(
    text: String,
    style: TextStyle,
    color: Color,
    blurRadiusPx: Float,
    modifier: Modifier = Modifier,
) {
    val alphaValue = color.alpha.coerceIn(0f, 1f)
    // 量化后取整，减少动画期间的重渲染次数
    val quantizedRadius = if (blurRadiusPx <= 0f) 0f
    else (blurRadiusPx / RADIUS_QUANTUM_PX).roundToInt() * RADIUS_QUANTUM_PX
    val bitmapRadius = (quantizedRadius * RENDER_SCALE).roundToInt()

    // 半径很小（约 2px 以内）时模糊几乎看不出，直接走清晰文本，
    // 省掉一次位图渲染与一次绘制
    if (blurRadiusPx < 2f || bitmapRadius <= 0) {
        Text(text = text, style = style.copy(color = color), modifier = modifier)
        return
    }

    val density = LocalDensity.current
    val context = LocalContext.current
    // 位图始终以不透明颜色渲染：透明度由图层负责，cache key 才不会随动画每帧变化
    val opaqueColor = color.copy(alpha = 1f)

    var measured by remember { mutableStateOf<IntSize?>(null) }
    var texture by remember(text, opaqueColor, style, bitmapRadius, measured) {
        mutableStateOf<ImageBitmap?>(null)
    }

    LaunchedEffect(text, opaqueColor, style, bitmapRadius, measured) {
        val size = measured ?: return@LaunchedEffect
        if (size.width <= 0 || size.height <= 0) return@LaunchedEffect
        texture = withContext(Dispatchers.Default) {
            TEXT_CACHE.get(context, text, opaqueColor, style, size, bitmapRadius, density)
        }
    }

    Box(
        modifier = modifier
            // 不再用 Modifier.alpha：它对每一行都会创建离屏图层（一屏十几行就是十几个图层），
            // 改为在绘制时把透明度直接给 drawImage，零额外图层。
            .onSizeChanged { measured = it }
            .drawBehind {
                val image = texture ?: return@drawBehind
                val upscale = 1f / RENDER_SCALE
                // 位图内部为文字预留的边距（位图像素）→ 换算回节点像素，保证文字主体仍落在原位
                val renderedTextWidth = (size.width * RENDER_SCALE).roundToInt()
                val padNode = ((image.width - renderedTextWidth) / 2f * upscale).roundToInt()
                drawImage(
                    image = image,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(image.width, image.height),
                    dstOffset = IntOffset(-padNode, -padNode),
                    dstSize = IntSize(
                        (image.width * upscale).roundToInt(),
                        (image.height * upscale).roundToInt()
                    ),
                    alpha = alphaValue,
                    filterQuality = FilterQuality.Low
                )
            }
    ) {
        // 文字只负责排版；位图就绪后隐藏文字本体，避免与位图叠加产生重影
        Text(
            text = text,
            style = style.copy(
                color = if (texture != null) {
                    Color.Transparent
                } else {
                    // 位图还没算好：先以较淡的清晰文字占位，避免"先很清晰、突然变糊"的跳变
                    opaqueColor.copy(alpha = alphaValue * 0.55f)
                }
            )
        )
    }
}

private object TEXT_CACHE {
    /** 按总字节数限制缓存，滚动时不会频繁换出、也就不会反复重算 */
    private const val MAX_BYTES = 5L * 1024 * 1024

    private val entries = LinkedHashMap<String, ImageBitmap>(16, 0.75f, true)
    private var totalBytes = 0L

    private fun sizeOf(image: ImageBitmap) = image.width.toLong() * image.height * 4

    fun get(
        context: Context,
        text: String,
        color: Color,
        style: TextStyle,
        size: IntSize,
        bitmapRadius: Int,
        density: Density
    ): ImageBitmap? {
        // ★ key 必须包含 **字体族与字形样式**：
        //   原先漏了 fontFamily / fontStyle，导致切换歌词字体后
        //   缓存命中旧字体的位图 → 屏幕上一半旧字体一半新字体，并伴随滚动闪烁。
        //   （CustomFontStore 换了文件后 lastModified 变、FontFamily 对象也是新的，
        //     这里用对象的 identityHashCode 作为轻量标识即可区分。）
        val familyKey = style.fontFamily?.let { System.identityHashCode(it) } ?: 0
        val key = "$text|${color.toArgb()}|${style.fontSize}|${style.fontWeight}|" +
            "${style.fontStyle}|${style.lineHeight}|$familyKey|" +
            "${size.width}x${size.height}|$bitmapRadius|${density.density}"
        synchronized(entries) { entries[key] }?.let { return it }
        val bitmap = runCatching { render(context, text, color, style, size, bitmapRadius, density) }
            .getOrNull()
            ?.asImageBitmap()
            ?: return null
        synchronized(entries) {
            entries[key] = bitmap
            totalBytes += sizeOf(bitmap)
            val iterator = entries.iterator()
            while (totalBytes > MAX_BYTES && iterator.hasNext()) {
                val entry = iterator.next()
                totalBytes -= sizeOf(entry.value)
                iterator.remove()
            }
        }
        return bitmap
    }

    private fun render(
        context: Context,
        text: String,
        color: Color,
        style: TextStyle,
        size: IntSize,
        radiusPx: Int,
        density: Density
    ): Bitmap? {
        if (text.isEmpty() || size.width <= 0 || size.height <= 0) return null

        val layoutWidth = (size.width * RENDER_SCALE).roundToInt()
        if (layoutWidth <= 0) return null

        val fontSizePx = with(density) { style.fontSize.toPx() } * RENDER_SCALE
        if (fontSizePx <= 0f || !fontSizePx.isFinite()) return null

        // 行高：Em 不能直接 toPx()（Compose 会抛 "Only Sp can convert to Px"），按倍率乘字号
        val lineHeightMultiplier = when {
            !style.lineHeight.isSpecified -> 1.2f
            style.lineHeight.type == TextUnitType.Em -> style.lineHeight.value
            else -> with(density) { style.lineHeight.toPx() } / (fontSizePx / RENDER_SCALE)
        }.takeIf { it.isFinite() && it >= 1f } ?: 1.2f

        val weight = style.fontWeight ?: FontWeight.Normal
        val paint = TextPaint().apply {
            isAntiAlias = true
            this.color = color.toArgb()
            textSize = fontSizePx
            // ★ 必须用 style 里解析出来的字体，不能写死 Typeface.DEFAULT。
            //
            //   原实现写死 DEFAULT，导致「模糊路径」永远用系统字体，
            //   而「清晰路径」（radius 很小直接走 Text()）会用 style.fontFamily。
            //   换上自定义歌词字体后，就出现用户看到的现象：
            //   高亮的当前行是新字体、其它模糊行还是老字体，两种字混在一起。
            typeface = com.rcmiku.music.ui.components.resolveTypeface(
                context = context,
                fontFamily = style.fontFamily ?: FontFamily.Default,
                weight = weight,
                style = style.fontStyle ?: FontStyle.Normal
            ) ?: Typeface.create(
                Typeface.DEFAULT,
                if (weight.weight >= 600) Typeface.BOLD else Typeface.NORMAL
            )
        }

        // StaticLayout.Builder 是 API 23 才有的。
        // Android 5.0~5.1 上直接调用会抛 NoSuchMethodError → 模糊文字整块崩掉，
        // 所以低版本走已废弃的构造器（功能等价，最多是多一个 API 21 上不生效的 includePad）。
        @Suppress("DEPRECATION")
        val layout = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            StaticLayout.Builder
                .obtain(text, 0, text.length, paint, layoutWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, lineHeightMultiplier)
                .setIncludePad(false)
                .build()
        } else {
            StaticLayout(
                text,
                paint,
                layoutWidth,
                Layout.Alignment.ALIGN_NORMAL,
                lineHeightMultiplier,
                0f,
                false
            )
        }

        val pad = radiusPx + EDGE_PADDING_PX
        val bitmapWidth = layoutWidth + pad * 2
        val bitmapHeight = layout.height.coerceAtLeast(1) + pad * 2

        val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.translate(pad.toFloat(), pad.toFloat())
        layout.draw(canvas)

        return blurBitmap(context, bitmap, radiusPx.coerceAtLeast(1))
    }
}
