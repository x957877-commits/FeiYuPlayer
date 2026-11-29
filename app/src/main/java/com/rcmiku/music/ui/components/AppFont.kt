package com.rcmiku.music.ui.components

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.rcmiku.music.utils.rememberPreference
import java.io.File

/**
 * 应用全局字体。
 *
 * 与「歌词字体」是两套独立设置（用户明确要求）：
 *  · 应用字体 = 整个界面的字体（标题、按钮、列表…）
 *  · 歌词字体 = 只有歌词页用
 *
 * 实现：把用户选的 .ttf/.otf 复制到应用私有目录，通过 [Typeface.createFromFile]
 * 加载成 [FontFamily]，再在主题层通过 `LocalAppFontFamily` 注入。
 *
 * 为什么不用 `Font(resId)`：那是编译期资源，无法支持运行时导入。
 */
object AppFont {

    /** 私有目录下存放导入字体的文件夹 */
    private const val DIR = "app_fonts"

    /** 导入的目标文件名（单一字体，重复导入会覆盖） */
    private const val TARGET = "app_font.ttf"

    fun dir(context: Context): File = File(context.filesDir, DIR).apply { mkdirs() }

    /** 当前已导入字体文件；没有则 null。 */
    fun currentFile(context: Context): File? =
        File(dir(context), TARGET).takeIf { it.exists() && it.length() > 0 }

    /**
     * 从系统文件选择器导入。返回是否成功。
     *
     * 会先校验文件头（ttf/otf 的魔数），避免用户选错文件后界面字体变成方块。
     */
    fun importFrom(context: Context, uri: Uri): Result<String> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("无法读取文件")
        require(bytes.size > 12) { "文件太小，不是有效字体" }

        // 校验魔数：ttf = 00 01 00 00 或 'true'，otf = 'OTTO'
        val magic = String(bytes, 0, 4, Charsets.ISO_8859_1)
        val isTtf = magic == "\u0000\u0001\u0000\u0000" || magic == "true"
        val isOtf = magic == "OTTO"
        require(isTtf || isOtf) { "不是有效的 .ttf / .otf 字体文件" }

        // 落盘
        val target = File(dir(context), TARGET)
        target.outputStream().use { it.write(bytes) }

        // 尝试加载一次，确认系统认这个字体
        runCatching { Typeface.createFromFile(target) }.getOrElse {
            target.delete()
            error("字体文件无法解析（可能已损坏）")
        }

        // 用文件名（去掉后缀）作为显示名
        val displayName = queryDisplayName(context, uri) ?: "自定义字体"
        displayName
    }

    /** 删除已导入的字体。 */
    fun clear(context: Context): Boolean {
        return runCatching { File(dir(context), TARGET).delete() }.getOrDefault(false)
    }

    /** 加载成 Compose 的 FontFamily；没有字体时返回 null。 */
    fun fontFamily(context: Context): FontFamily? {
        val file = currentFile(context) ?: return null
        return runCatching {
            val tf = Typeface.createFromFile(file)
            FontFamily(tf)
        }.getOrNull()
    }

    /** 从 Uri 查询文件显示名。 */
    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) c.getString(idx)?.substringBeforeLast('.') else null
            } else null
        }
    }.getOrNull()
}

/**
 * 当前生效的应用字体 Family。
 *
 * 在主题层调用一次，通过 [androidx.compose.material3.Typography] 注入全局。
 */
@Composable
fun rememberAppFontFamily(): FontFamily? {
    val context = LocalContext.current
    val enabled by rememberPreference(
        com.rcmiku.music.constants.appFontEnabledKey, false
    )
    return remember(enabled) {
        if (enabled) AppFont.fontFamily(context) else null
    }
}
