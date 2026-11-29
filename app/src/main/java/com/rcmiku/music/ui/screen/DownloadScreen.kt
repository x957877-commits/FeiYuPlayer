package com.rcmiku.music.ui.screen

import com.rcmiku.music.constants.SmallCornerRadius
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.constants.miuixDp
import com.rcmiku.music.data.CacheManager
import com.rcmiku.music.data.SongDownloader
import com.rcmiku.music.viewModel.DownloadViewModel

/** 我的下载：查看 / 播放 / 删除已下载歌曲，并管理进行中与失败的任务 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadScreen(
    navController: NavHostController,
    downloadViewModel: DownloadViewModel = hiltViewModel()
) {
    val items by downloadViewModel.items.collectAsState()
    val loading by downloadViewModel.loading.collectAsState()
    val totalBytes by downloadViewModel.totalBytes.collectAsState()
    // 下载任务（进行中/失败原因）—— 放在 composable 顶层，不能放进 LazyColumn 作用域
    val downloadTasks by SongDownloader.tasks.collectAsState()
    var confirmClearAll by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { downloadViewModel.refresh() }
    // 下载完成后自动刷新本地文件列表
    // ★ 只在「任务集合实质变化」时刷新，不要跟着下载进度跳。
    //
    //   原写法 LaunchedEffect(downloadTasks) { refresh() }：
    //   downloadTasks 是 Map<songId, Task>，而 Task.progress 每下载一小块就变一次
    //   （每秒好几次）→ 每次都触发 refresh()；而 refresh() 第一步就把 loading 置 true，
    //   界面于是在「加载态 ↔ 列表」之间反复横跳。
    //   这就是「下载中点进我的下载会疯狂闪烁」的直接原因。
    //
    //   现在把进度从触发条件里剔除，只保留任务数量与 status 的变化。
    val taskSignature = remember(downloadTasks) {
        downloadTasks.values
            .map { "${it.songId}:${it.status}" }
            .sorted()
            .joinToString("|")
    }
    LaunchedEffect(taskSignature) { downloadViewModel.refresh() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("我的下载") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    if (items.isNotEmpty()) {
                        IconButton(onClick = { confirmClearAll = true }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) {
                            Icon(Icons.Default.Delete, contentDescription = "清空全部下载")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (loading && items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("加载中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }
        if (items.isEmpty() && downloadTasks.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(
                    "还没有下载的歌曲\n可在播放页点下载按钮保存到 Download/FYMusic",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(
                top = 6.dp,
                bottom = 6.dp + com.rcmiku.music.ui.components.LocalFloatingNavContentPadding.current
            )
        ) {
            // ── 下载任务（进行中 / 失败原因）──
            if (downloadTasks.isNotEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = miuixDp(12.dp, 16.dp), vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "下载任务",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { downloadViewModel.clearFinishedTasks() }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) {
                                Text("清除已结束")
                            }
                        }
                        downloadTasks.values.sortedByDescending { it.songId }.take(8).forEach { task ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(task.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                        Text(
                                            text = when (task.status) {
                                                SongDownloader.Status.WAITING -> "等待中"
                                                SongDownloader.Status.DOWNLOADING ->
                                                    "下载中 ${(task.progress * 100).toInt()}%"
                                                SongDownloader.Status.DONE -> "已完成"
                                                SongDownloader.Status.FAILED ->
                                                    "失败：${task.note ?: "未知原因"}"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (task.status == SongDownloader.Status.FAILED)
                                                MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    // 进行中 → 取消；失败 → 重试
                                    when (task.status) {
                                        SongDownloader.Status.DOWNLOADING,
                                        SongDownloader.Status.WAITING -> TextButton(
                                            onClick = { downloadViewModel.cancel(task.songId) }
                                        ) { Text("取消") }

                                        SongDownloader.Status.FAILED -> TextButton(
                                            onClick = { downloadViewModel.retry(task.songId) }
                                        ) { Text("重试") }

                                        else -> Unit
                                    }
                                }
                                if (task.status == SongDownloader.Status.DOWNLOADING) {
                                    LinearProgressIndicator(
                                        progress = { task.progress.coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "已下载文件 · 共 ${items.size} 首 · 占用 ${CacheManager.formatSize(totalBytes)}",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
            } else if (items.isNotEmpty()) {
                item {
                    Text(
                        "共 ${items.size} 首 · 占用 ${CacheManager.formatSize(totalBytes)}",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = miuixDp(12.dp, 16.dp), vertical = 6.dp)
                    )
                }
            }

            items(items, key = { it.uri.toString() }) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = miuixDp(12.dp, 16.dp), vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = item.coverUri,
                        contentDescription = null,
                        modifier = Modifier.size(52.dp).clip(RoundedCornerShape(SmallCornerRadius))
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (item.sizeBytes > 0L) {
                                "${item.artist} · ${CacheManager.formatSize(item.sizeBytes)}"
                            } else item.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { downloadViewModel.play(item) }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "播放")
                    }
                    IconButton(onClick = { downloadViewModel.delete(item) }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) {
                        Icon(Icons.Default.Delete, contentDescription = "删除")
                    }
                }
            }
        }
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("清空全部下载") },
            text = {
                Text("将删除 ${items.size} 首已下载歌曲（含封面与歌词），共占用 ${CacheManager.formatSize(totalBytes)}。此操作不可撤销。")
            },
            confirmButton = {
                TextButton(onClick = {
                    downloadViewModel.deleteAll()
                    confirmClearAll = false
                }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("取消") }
            }
        )
    }
}
