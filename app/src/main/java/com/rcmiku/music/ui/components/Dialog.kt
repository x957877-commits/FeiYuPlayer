package com.rcmiku.music.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.rcmiku.music.R
import com.rcmiku.music.ui.components.miuix.MiuixDialog
import com.rcmiku.music.ui.theme.LocalIsMiuix

/**
 * 通用确认对话框。
 *
 * HyperOS 与 Material 3 的对话框差异不只是圆角：
 *   · 容器圆角更大（28dp）
 *   · 标题与正文**居中**（M3 左对齐）
 *   · 按钮区与内容之间一条发丝线，两按钮中间一条竖发丝线；
 *     「取消」在左（中性色）、「确定」在右（主色）—— 与 M3 的右下角按钮排布完全不同
 * MIUIX 形态由 [MiuixDialog] 实现；这里是共用入口，改一处 = 全站对话框统一。
 */
@Composable
fun Dialog(
    onDismissRequest: () -> Unit,
    onConfirmation: () -> Unit,
    dialogTitle: String,
    dialogText: String? = null,
) {
    if (LocalIsMiuix.current) {
        MiuixDialog(
            onDismissRequest = onDismissRequest,
            onConfirmation = onConfirmation,
            dialogTitle = dialogTitle,
            dialogText = dialogText
        )
        return
    }
    AlertDialog(
        title = {
            Text(
                text = dialogTitle,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            dialogText?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        onDismissRequest = {
            onDismissRequest()
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirmation()
                }
            ) {
                Text(text = stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onDismissRequest()
                }
            ) {
                Text(text = stringResource(R.string.cancel))
            }
        }
    )
}
