package com.rcmiku.music.ui.components

import com.rcmiku.music.constants.SmallCornerRadius
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import com.rcmiku.music.constants.ThemePresets
import kotlin.math.roundToInt

/**
 * 主题色选择对话框：
 * - 6 个预设色块
 * - 「+」打开调色盘（可视化取色 + 十六进制输入）
 * - 恢复默认
 */
@Composable
fun ThemeColorDialog(
    currentHex: String,
    onPick: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showPicker by remember { mutableStateOf(false) }

    if (showPicker) {
        ColorPickerDialog(
            initial = parseHex(currentHex) ?: Color(0xFF6750A4),
            onConfirm = {
                onPick(it.toArgb().toHex())
                showPicker = false
                onDismiss()
            },
            onDismiss = { showPicker = false }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("主题色") },
        text = {
            Column {
                Text(
                    text = "选择界面主题色（播放页按钮不受影响，始终取自封面）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ThemePresets.presets.forEach { (hex, _) ->
                        val selected = currentHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(parseHex(hex) ?: Color.Gray)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape
                                )
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable { onPick(hex); onDismiss() },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    // 「+」：打开调色盘
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .focusable()
                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .clickable { showPicker = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "自定义颜色")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onReset(); onDismiss() }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("恢复默认") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("取消") }
        }
    )
}

/** 可视化取色器：色相条 + 饱和度/明度面板 + 十六进制输入 */
@Composable
private fun ColorPickerDialog(
    initial: Color,
    onConfirm: (Color) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialHsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) } }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }
    var hexText by remember {
        mutableStateOf(
            String.format("%02X%02X%02X", (initial.red * 255).roundToInt(), (initial.green * 255).roundToInt(), (initial.blue * 255).roundToInt())
        )
    }
    val current = Color.hsv(hue, sat, value)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义颜色") },
        text = {
            Column {
                // 饱和度 / 明度面板
                var panelSize by remember { mutableStateOf(IntSize.Zero) }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))))
                        .onSizeChanged { panelSize = it }
                        .pointerInput(hue) {
                            fun update(pos: Offset) {
                                sat = (pos.x / panelSize.width).coerceIn(0f, 1f)
                                value = 1f - (pos.y / panelSize.height).coerceIn(0f, 1f)
                                hexText = Color.hsv(hue, sat, value).toArgb().toHex()
                            }
                            detectDragGestures(
                                onDragStart = { update(it) }
                            ) { change, _ -> update(change.position) }
                        }
                ) {
                    // 纵向黑色渐变叠层（提升明度控制）
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    )
                    // 指示点
                    Box(
                        modifier = Modifier
                            .offset {
                                androidx.compose.ui.unit.IntOffset(
                                    (sat * panelSize.width).roundToInt() - 9,
                                    ((1f - value) * panelSize.height).roundToInt() - 9
                                )
                            }
                            .size(18.dp)
                            .clip(CircleShape)
                            .border(2.dp, Color.White, CircleShape)
                            .background(current)
                    )
                }

                Spacer(Modifier.height(12.dp))
                // 色相条
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.horizontalGradient(
                                (0..12).map { Color.hsv(it * 30f % 360f, 1f, 1f) }
                            )
                        )
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { pos ->
                                    hue = (pos.x / size.width).coerceIn(0f, 1f) * 360f
                                }
                            ) { change, _ ->
                                hue = (change.position.x / size.width).coerceIn(0f, 1f) * 360f
                            }
                        }
                )

                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(SmallCornerRadius))
                            .background(current)
                    )
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { input ->
                            val clean = input.filter { it.isLetterOrDigit() }.take(6).uppercase()
                            hexText = clean
                            if (clean.length == 6) {
                                parseHex(clean)?.let { c ->
                                    val hsv = FloatArray(3)
                                    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
                                    hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                                }
                            }
                        },
                        label = { Text("十六进制") },
                        prefix = { Text("#") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(current) }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("确定") } },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("取消") } }
    )
}

fun parseHex(hex: String): Color? {
    val clean = hex.trim().removePrefix("#").uppercase()
    if (clean.length != 6) return null
    return runCatching { Color(0xFF000000L.or(clean.toLong(16))).copy(alpha = 1f) }.getOrNull()
}

private fun Int.toHex(): String = String.format("%06X", this and 0xFFFFFF)
