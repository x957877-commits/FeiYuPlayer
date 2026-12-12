package com.rcmiku.music.ui.components.progressbar

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * 自定义播放进度条。
 *
 * 为什么不用 Material 的 `Slider`：它的轨道与滑块外观是固定实现，
 * 无法换成菱形/胶囊等异形滑块、也无法做渐变轨道。
 * 这里用 `Canvas` 自绘 + `pointerInput` 自己处理拖动手势。
 *
 * 交互与原 `Slider` 保持一致：
 *   · 按下即开始拖动（并把位置外传）
 *   · 拖动中持续上报
 *   · 抬手时上报一次「结束」，由调用方去 seek
 *
 * @param value       当前进度（毫秒）
 * @param valueRange  进度范围（0..总时长）
 * @param onValueChange 拖动中回调（毫秒）
 * @param onValueChangeFinished 抬手回调（毫秒）
 * @param enabled     是否可交互（总时长未知时通常禁用）
 */
@Composable
fun CustomProgressBar(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** 是否正在播放：为 true 且 style.spinWhilePlaying 时滑块持续旋转 */
    isPlaying: Boolean = false,
    style: ProgressBarStyle = ProgressBarStyle(),
    onValueChange: (Float) -> Unit = {},
    onValueChangeFinished: (Float) -> Unit = {},
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
    val gradientAlt = MaterialTheme.colorScheme.secondary

    // 轨道基准高度：22dp 的可触控高度里画一条 4dp 的条
    val trackHeightPx = with(LocalDensity.current) { 4.dp.toPx() }
    val barHeight = with(LocalDensity.current) { 22.dp.toPx() }

    val metrics = style.track.metrics(trackHeightPx)
    val thumbRadius = trackHeightPx * style.thumb.radiusFactor()

    // 播放中旋转角度。只在「正在播放 且 开了旋转」时启动无限动画，
    // 否则 Animatable 不会创建 —— 静止时零开销（不占帧回调）。
    val spin = style.spinWhilePlaying && isPlaying
    val rotation = if (spin) {
        val t = rememberInfiniteTransition(label = "thumbSpin")
        val a by t.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "thumbSpinAngle"
        )
        a
    } else 0f

    var dragValue by remember { mutableStateOf<Float?>(null) }
    val shownValue = dragValue ?: value

    val rangeStart = valueRange.start
    val rangeEnd = valueRange.endInclusive
    val span = (rangeEnd - rangeStart).takeIf { it > 0f } ?: 1f
    val fraction = ((shownValue - rangeStart) / span).coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp)
            .pointerInput(enabled, rangeStart, rangeEnd) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // 按下即定位到点击处（与原 Slider 一致的「点哪跳哪」）
                    val x = down.position.x.coerceIn(0f, size.width.toFloat())
                    val f = if (size.width > 0) x / size.width else 0f
                    dragValue = rangeStart + f * span
                    onValueChange(dragValue!!)
                    down.consume()

                    // 跟手拖动
                    var lastX = x
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        val cx = change.position.x.coerceIn(0f, size.width.toFloat())
                        if (cx != lastX) {
                            lastX = cx
                            val cf = if (size.width > 0) cx / size.width else 0f
                            dragValue = rangeStart + cf * span
                            onValueChange(dragValue!!)
                        }
                        change.consume()
                    }

                    dragValue?.let { onValueChangeFinished(it) }
                    dragValue = null
                }
            }
            .let { if (enabled) it else it }
    ) {
        val w = size.width
        if (w <= 0f) return@Canvas
        val centerY = size.height / 2f
        val trackTop = centerY - metrics.height / 2f

        // ── 轨道底（未播放部分）──
        drawRoundRect(
            color = inactiveColor,
            topLeft = Offset(0f, trackTop),
            size = Size(w, metrics.height),
            cornerRadius = CornerRadius(metrics.corner, metrics.corner)
        )

        // ── 已播放部分 ──
        val activeW = (w * fraction).coerceAtLeast(0f)
        if (activeW > 0f) {
            when (style.track) {
                TrackStyle.GRADIENT -> {
                    val (c1, c2) = style.track.gradientColors(activeColor, gradientAlt)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(c1, c2),
                            startX = 0f,
                            endX = w
                        ),
                        topLeft = Offset(0f, trackTop),
                        size = Size(activeW, metrics.height),
                        cornerRadius = CornerRadius(metrics.corner, metrics.corner)
                    )
                }
                else -> drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, trackTop),
                    size = Size(activeW, metrics.height),
                    cornerRadius = CornerRadius(metrics.corner, metrics.corner)
                )
            }
        }

        // ── 滑块 ──
        if (thumbRadius > 0f) {
            // 滑块位置：保持在轨道范围内，避免拖到头时半个滑块探出容器
            val cx = (w * fraction).coerceIn(thumbRadius, (w - thumbRadius).coerceAtLeast(thumbRadius))
            drawThumb(style.thumb, Offset(cx, centerY), thumbRadius, activeColor, rotation)
        }
    }
}

/** 按样式画滑块。 */
private fun DrawScope.drawThumb(
    style: ThumbStyle,
    center: Offset,
    r: Float,
    color: Color,
    rotationDeg: Float,
) {
    // 对称形状（圆/方/胶囊）旋转看不出变化，但仍统一处理，逻辑简单。
    // 用 rotate() 包裹整段绘制，围绕滑块中心旋转。
    rotate(degrees = rotationDeg, pivot = center) {
        when (style) {
        ThumbStyle.NONE -> Unit

        ThumbStyle.DEFAULT, ThumbStyle.CIRCLE ->
            drawCircle(color = color, radius = r, center = center)

        ThumbStyle.SQUARE ->
            drawRoundRect(
                color = color,
                topLeft = Offset(center.x - r, center.y - r),
                size = Size(r * 2, r * 2),
                cornerRadius = CornerRadius(r * 0.22f, r * 0.22f)
            )

        ThumbStyle.CAPSULE ->
            // 横向长圆：宽 2.4r、高 1.4r
            drawRoundRect(
                color = color,
                topLeft = Offset(center.x - r * 1.2f, center.y - r * 0.7f),
                size = Size(r * 2.4f, r * 1.4f),
                cornerRadius = CornerRadius(r * 0.7f, r * 0.7f)
            )

        ThumbStyle.DIAMOND -> {
            val path = Path().apply {
                moveTo(center.x, center.y - r)          // 上
                lineTo(center.x + r, center.y)          // 右
                lineTo(center.x, center.y + r)          // 下
                lineTo(center.x - r, center.y)          // 左
                close()
            }
            drawPath(path, color)
        }
        }
    }
}
