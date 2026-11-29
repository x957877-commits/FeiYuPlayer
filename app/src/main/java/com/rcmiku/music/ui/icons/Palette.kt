package com.rcmiku.music.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** 调色盘（主题色） */
val Palette: ImageVector
    get() {
        if (_Palette != null) return _Palette!!
        _Palette = ImageVector.Builder(
            name = "Palette",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color(0xFF000000))) {
                moveTo(12f, 2f)
                curveTo(6.49f, 2f, 2f, 6.49f, 2f, 12f)
                curveTo(2f, 17.51f, 6.49f, 22f, 12f, 22f)
                curveTo(13.38f, 22f, 14.5f, 20.88f, 14.5f, 19.5f)
                curveTo(14.5f, 18.89f, 14.27f, 18.3f, 13.86f, 17.83f)
                curveTo(13.78f, 17.73f, 13.73f, 17.62f, 13.73f, 17.5f)
                curveTo(13.73f, 17.22f, 13.95f, 17f, 14.23f, 17f)
                lineTo(16f, 17f)
                curveTo(19.31f, 17f, 22f, 14.31f, 22f, 11f)
                curveTo(22f, 6.04f, 17.51f, 2f, 12f, 2f)
                close()
                moveTo(6.5f, 11f)
                curveTo(5.67f, 11f, 5f, 10.33f, 5f, 9.5f)
                curveTo(5f, 8.67f, 5.67f, 8f, 6.5f, 8f)
                curveTo(7.33f, 8f, 8f, 8.67f, 8f, 9.5f)
                curveTo(8f, 10.33f, 7.33f, 11f, 6.5f, 11f)
                close()
                moveTo(9.5f, 7f)
                curveTo(8.67f, 7f, 8f, 6.33f, 8f, 5.5f)
                curveTo(8f, 4.67f, 8.67f, 4f, 9.5f, 4f)
                curveTo(10.33f, 4f, 11f, 4.67f, 11f, 5.5f)
                curveTo(11f, 6.33f, 10.33f, 7f, 9.5f, 7f)
                close()
                moveTo(14.5f, 7f)
                curveTo(13.67f, 7f, 13f, 6.33f, 13f, 5.5f)
                curveTo(13f, 4.67f, 13.67f, 4f, 14.5f, 4f)
                curveTo(15.33f, 4f, 16f, 4.67f, 16f, 5.5f)
                curveTo(16f, 6.33f, 15.33f, 7f, 14.5f, 7f)
                close()
                moveTo(17.5f, 11f)
                curveTo(16.67f, 11f, 16f, 10.33f, 16f, 9.5f)
                curveTo(16f, 8.67f, 16.67f, 8f, 17.5f, 8f)
                curveTo(18.33f, 8f, 19f, 8.67f, 19f, 9.5f)
                curveTo(19f, 10.33f, 18.33f, 11f, 17.5f, 11f)
                close()
            }
        }.build()
        return _Palette!!
    }

@Suppress("ObjectPropertyName")
private var _Palette: ImageVector? = null
