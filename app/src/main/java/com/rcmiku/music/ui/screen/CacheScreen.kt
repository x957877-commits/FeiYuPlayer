package com.rcmiku.music.ui.screen

import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.rcmiku.music.constants.miuixDp
import com.rcmiku.music.constants.SettingItemCorner
import com.rcmiku.music.constants.SettingItemSubCorner
import com.rcmiku.music.data.CacheManager
import com.rcmiku.music.utils.getItemShape
import com.rcmiku.music.utils.rememberPreference
import kotlinx.coroutines.launch

/** 缓存管理：查看占用并清理图片缓存 / 临时缓存 / 音源直链缓存 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CacheScreen(navController: NavHostController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var usage by remember { mutableStateOf(CacheManager.Usage()) }
    var status by remember { mutableStateOf("") }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    suspend fun reload() {
        usage = CacheManager.usage(context)
    }

    LaunchedEffect(Unit) { reload() }

    // 缓存上限（用户自选）
    var diskLimitMb by com.rcmiku.music.utils.rememberPreference(
        com.rcmiku.music.constants.imageCacheLimitMbKey, 0
    )
    var memLimitMb by com.rcmiku.music.utils.rememberPreference(
        com.rcmiku.music.constants.memoryCacheLimitMbKey, 0
    )
    var showDiskDialog by remember { mutableStateOf(false) }
    var showMemDialog by remember { mutableStateOf(false) }
    fun applyLimits() {
        scope.launch {
            val am = context.getSystemService(android.content.Context.ACTIVITY_SERVICE)
                as android.app.ActivityManager
            val dev = am.memoryClass
            val autoMem = if (dev <= 2048) 24L else if (dev <= 4096) 32L else 48L
            val autoDisk = if (dev <= 2048) 160L else if (dev <= 4096) 256L else 384L
            CacheManager.applyCacheLimits(
                context, 
                if (memLimitMb > 0) memLimitMb.toLong() else autoMem,
                if (diskLimitMb > 0) diskLimitMb.toLong() else autoDisk
            )
            status = "缓存上限已更新"
            reload()
        }
    }

    val items = listOf(
        Triple(
            "图片缓存",
            "封面、头像等图片的磁盘缓存，清理后需要重新下载（不影响已下载歌曲）",
            CacheManager.formatSize(usage.imageBytes)
        ),
        Triple(
            "临时缓存",
            "播放与登录过程中产生的临时文件，可安全清理",
            CacheManager.formatSize(usage.tempBytes)
        ),
        Triple(
            "音源直链缓存",
            "内存中已解析的播放地址，清理后下次播放会重新向音源解析",
            "${usage.sourceUrlCount} 条"
        )
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("缓存管理") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            Modifier.padding(horizontal = miuixDp(12.dp, 16.dp)),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            // 叠加悬浮控件让位：否则滚到底时最后一项会被迷你播放条永久遮挡
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + com.rcmiku.music.ui.components.LocalFloatingNavContentPadding.current
            )
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("当前占用", style = MaterialTheme.typography.titleMedium)
                        Text(
                            CacheManager.formatSize(usage.totalBytes),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            "已下载歌曲不计入这里，请在「我的下载」中管理",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("缓存上限", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "限制图片缓存占用；选「自动」按设备内存智能分档",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { showDiskDialog = true }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("图片磁盘缓存", Modifier.weight(1f))
                            Text(
                                if (diskLimitMb == 0) "自动" else "${diskLimitMb} MB",
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { showMemDialog = true }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("图片内存缓存", Modifier.weight(1f))
                            Text(
                                if (memLimitMb == 0) "自动" else "${memLimitMb} MB",
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }


            itemsIndexed(items, key = { _, it -> it.hashCode() }) { index, item ->
                val shape = getItemShape(
                    prevItem = items.getOrNull(index - 1),
                    nextItem = items.getOrNull(index + 1),
                    corner = SettingItemCorner,
                    subCorner = SettingItemSubCorner
                )
                SettingCard(
                    title = item.first,
                    description = item.second,
                    shape = shape,
                    imageVector = Icons.Default.Refresh,
                    trailingContent = {
                        Text(
                            item.third,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    onClick = {
                        pendingAction = when (index) {
                            0 -> ({ scope.launch { CacheManager.clearImageCache(context); reload(); status = "已清理图片缓存" } })
                            1 -> ({ scope.launch { CacheManager.clearTempCache(context); reload(); status = "已清理临时缓存" } })
                            else -> ({ CacheManager.clearSourceUrlCache(); scope.launch { reload() }; status = "已清理音源直链缓存" })
                        }
                    }
                )
            }

            item {
                TextButton(
                    onClick = {
                        scope.launch {
                            CacheManager.clearImageCache(context)
                            CacheManager.clearTempCache(context)
                            CacheManager.clearSourceUrlCache()
                            reload()
                            status = "已清理全部缓存"
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                ) { Text("清理全部缓存") }
            }

            if (status.isNotBlank()) {
                item {
                    Text(
                        status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }

    // ── 磁盘缓存上限选择 ──
    if (showDiskDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDiskDialog = false },
            title = { Text("图片磁盘缓存上限") },
            text = {
                Column {
                    listOf(0, 100, 200, 400, 800).forEach { mb ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    diskLimitMb = mb
                                    showDiskDialog = false
                                    applyLimits()
                                }
                                .padding(vertical = 14.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (mb == 0) "自动（推荐）" else "$mb MB",
                                Modifier.weight(1f)
                            )
                            if (diskLimitMb == mb) {
                                Icon(
                                    androidx.compose.material.icons.Icons.Default.Check,
                                    null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDiskDialog = false }) { Text("取消") }
            }
        )
    }

    // ── 内存缓存上限选择 ──
    if (showMemDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showMemDialog = false },
            title = { Text("图片内存缓存上限") },
            text = {
                Column {
                    listOf(0, 16, 32, 64).forEach { mb ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    memLimitMb = mb
                                    showMemDialog = false
                                    applyLimits()
                                }
                                .padding(vertical = 14.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (mb == 0) "自动（推荐）" else "$mb MB",
                                Modifier.weight(1f)
                            )
                            if (memLimitMb == mb) {
                                Icon(
                                    androidx.compose.material.icons.Icons.Default.Check,
                                    null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMemDialog = false }) { Text("取消") }
            }
        )
    }

    pendingAction?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            title = { Text("确认清理") },
            text = { Text("清理后相关内容需要重新加载，确定继续吗？") },
            confirmButton = {
                TextButton(onClick = {
                    action()
                    pendingAction = null
                }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("清理") }
            },
            dismissButton = {
                TextButton(onClick = { pendingAction = null }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("取消") }
            }
        )
    }
}
