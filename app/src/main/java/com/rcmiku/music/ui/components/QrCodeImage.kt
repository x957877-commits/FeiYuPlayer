package com.rcmiku.music.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * 把一段文本渲染成二维码。
 *
 * 为什么用 zxing 而不是自己画：二维码的纠错、掩码、版本选择都有规范，
 * 手写极易在部分扫码器上失败。zxing 是纯 Java、无运行时依赖，体积很小。
 *
 * 白底黑码是硬性要求：深色主题下如果按主题色画（浅色码 + 深色底），
 * 不少扫码器识别不出来。所以这里**始终**白底黑码，外面再套圆角。
 */
@Composable
fun QrCodeImage(
    content: String,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp,
) {
    val bitmap = remember(content, size) {
        if (content.isBlank()) null else runCatching {
            val pixels = (size.value * 3).toInt().coerceAtLeast(300)
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 1
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, pixels, pixels, hints)
            val w = matrix.width
            val h = matrix.height
            val px = IntArray(w * h)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    px[y * w + x] = if (matrix.get(x, y)) android.graphics.Color.BLACK
                    else android.graphics.Color.WHITE
                }
            }
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(px, 0, w, 0, 0, w, h)
            }
        }.getOrNull()
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(16.dp))
            // 固定白底：深色主题下保证可扫
            .background(Color.White)
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "登录二维码",
                modifier = Modifier.size(size - 20.dp)
            )
        }
    }
}
