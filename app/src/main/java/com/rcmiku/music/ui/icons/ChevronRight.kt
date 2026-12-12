package com.rcmiku.music.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 朝右的细箭头（chevron）。
 *
 * 用途：HyperOS 的列表项 / 设置项末尾都有一个朝右的箭头，表示「可以进入下一级」。
 * 这是 HyperOS 列表最显眼的视觉特征之一 —— Material 3 的列表项通常不带箭头。
 *
 * 为什么不复用项目里已有的 ArrowInsert：那个是「斜向箭头」（↙ 形状），
 * 语义是"插入/导入"，不是"进入下一级"。
 */
val ChevronRight: ImageVector
    get() {
        if (_ChevronRight != null) {
            return _ChevronRight!!
        }
        _ChevronRight = ImageVector.Builder(
            name = "ChevronRight",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 960f,
            viewportHeight = 960f
        ).apply {
            path(fill = SolidColor(Color(0xFF000000))) {
                // 路径取自 Google Material 的 chevron_right（24dp 视口），等比放大到 960 视口：
                //   M10 6 L8.59 7.41 L13.17 12 L8.59 16.59 L10 18 L16 12 Z
                //   ×40 → M400 240 L344 296 L527 480 L344 664 L400 720 L640 480 Z
                moveTo(400f, 240f)
                lineTo(344f, 296f)
                lineTo(527f, 480f)
                lineTo(344f, 664f)
                lineTo(400f, 720f)
                lineTo(640f, 480f)
                close()
            }
        }.build()

        return _ChevronRight!!
    }

@Suppress("ObjectPropertyName")
private var _ChevronRight: ImageVector? = null
