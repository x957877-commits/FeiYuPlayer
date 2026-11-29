package com.rcmiku.music.ui.components

import android.widget.Toast
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rcmiku.music.constants.miuixDp
import com.rcmiku.music.data.SongDownloader
import com.rcmiku.ncmapi.api.player.SongLevel
import kotlinx.coroutines.launch

/** 下载音质选择：标准 / 较高 / 极高 / 无损 */
@Composable
fun DownloadQualityDialog(
    songId: Long,
    title: String,
    artist: String,
    coverUrl: String?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    /**
     * 主动申请媒体/存储权限。
     * 注意：不能在这里用 rememberLauncherForActivityResult —— Dialog 的 Compose 子树
     * 取不到 ActivityResultRegistryOwner，launch() 会抛异常（表现就是"从来不弹窗"）。
     * 这里直接从 context 里解包出 Activity，用 ActivityCompat 请求。
     */
    fun requestStorage(ctx: android.content.Context) {
        val perms = when {
            android.os.Build.VERSION.SDK_INT >= 33 -> arrayOf(
                android.Manifest.permission.READ_MEDIA_AUDIO,
                android.Manifest.permission.POST_NOTIFICATIONS
            )
            else -> arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        var c: android.content.Context = ctx
        while (c is android.content.ContextWrapper) {
            if (c is android.app.Activity) break
            c = c.baseContext
        }
        (c as? android.app.Activity)?.let { activity ->
            runCatching { androidx.core.app.ActivityCompat.requestPermissions(activity, perms, 1001) }
        }
    }
    val tasks by SongDownloader.tasks.collectAsState()
    val current = tasks[songId]

    AlertDialog(
        // HyperOS 的弹层圆角更大（与通用 Dialog 保持一致）
        shape = androidx.compose.foundation.shape.RoundedCornerShape(miuixDp(24.dp, 28.dp)),
        onDismissRequest = onDismiss,
        title = { Text("选择下载音质") },
        text = {
            Column {
                listOf(
                    SongLevel.STANDARD to "标准",
                    SongLevel.HIGHER to "较高",
                    SongLevel.EXHIGH to "极高",
                    SongLevel.LOSSLESS to "无损"
                ).forEach { (level, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusable()
                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .clickable {
                                requestStorage(context)
                                SongDownloader.download(
                                        context = context,
                                        songId = songId,
                                        title = title,
                                        artist = artist,
                                        coverUrl = coverUrl,
                                        level = level,
                                    qualityLabel = label
                                )
                                Toast.makeText(context, "已开始下载（$label）", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = label, style = MaterialTheme.typography.titleMedium)
                    }
                }
                current?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = it.note.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("取消") } }
    )
}
