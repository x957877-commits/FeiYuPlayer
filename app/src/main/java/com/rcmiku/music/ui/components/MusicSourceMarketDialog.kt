package com.rcmiku.music.ui.components

import androidx.compose.ui.unit.sp
import androidx.compose.material3.Button
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import com.rcmiku.music.data.MusicSourceMarket
import com.rcmiku.music.ui.components.miuix.MiuixTileColors

/**
 * 脚本订阅源（参考「像素音源市场」的样式）。
 *
 * 结构：
 *   顶栏（返回 + 刷新）
 *   大标题「脚本订阅源」
 *   橙色横幅卡（图标 + 说明 + 已安装数）
 *   Release 列表（标签 / 日期 / 大小 / 更新说明，展开后加载该版本的音源）
 *
 * 为什么做成 release 列表而不是只取最新版：
 *   新版本里某个音源可能挂了，旧版反而可用，用户需要能选特定版本。
 */
@Composable
fun MusicSourceMarketDialog(
    installedNames: Set<String>,
    onDismiss: () -> Unit,
    onInstall: (MusicSourceMarket.MarketSource) -> Unit,
) {
    var loading by remember { mutableStateOf(true) }
    var releases by remember { mutableStateOf<List<MusicSourceMarket.MarketRelease>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    var expandedTag by remember { mutableStateOf<String?>(null) }
    var expandedSources by remember { mutableStateOf<List<MusicSourceMarket.MarketSource>>(emptyList()) }
    var expandedLoading by remember { mutableStateOf(false) }

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        releases = MusicSourceMarket.listReleases(force = reloadKey > 0)
        error = MusicSourceMarket.lastError
        loading = false
    }

    // 展开某条 release 时下载它的 zip
    LaunchedEffect(expandedTag) {
        val tag = expandedTag ?: return@LaunchedEffect
        val release = releases.firstOrNull { it.tag == tag } ?: return@LaunchedEffect
        if (expandedSources.isNotEmpty()) return@LaunchedEffect
        expandedLoading = true
        expandedSources = MusicSourceMarket.loadSourcesOf(release)
        expandedLoading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            expandedTag = null
                            expandedSources = emptyList()
                            reloadKey++
                        },
                        modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    ) { Text("刷新") }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text(
                            "脚本订阅源",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }

                    item {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(MiuixTileColors.Orange.copy(alpha = 0.20f))
                                .padding(16.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(percent = 50))
                                        .background(MiuixTileColors.Orange.copy(alpha = 0.35f))
                                ) {
                                    Icon(
                                        androidx.compose.material.icons.Icons.Default.ShoppingCart, null,
                                        tint = MiuixTileColors.Orange,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column {
                                    Text(
                                        "脚本订阅源",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "从 GitHub 仓库订阅并安装社区音源脚本",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "已安装 ${installedNames.size} 个音源",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    when {
                        loading -> item {
                            Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator()
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        "正在拉取 Release 列表…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        !error.isNullOrBlank() && releases.isEmpty() -> item {
                            Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("加载失败", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        error ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    TextButton(
                                        onClick = { reloadKey++ },
                                        modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                    ) { Text("重试") }
                                }
                            }
                        }

                        else -> items(releases, key = { it.tag }) { release ->
                            val isExpanded = expandedTag == release.tag
                            ReleaseCard(
                                release = release,
                                expanded = isExpanded,
                                sources = if (isExpanded) expandedSources else emptyList(),
                                sourcesLoading = isExpanded && expandedLoading,
                                installedNames = installedNames,
                                onToggle = {
                                    if (isExpanded) {
                                        expandedTag = null
                                        expandedSources = emptyList()
                                    } else {
                                        expandedSources = emptyList()
                                        expandedTag = release.tag
                                    }
                                },
                                onInstall = onInstall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseCard(
    release: MusicSourceMarket.MarketRelease,
    expanded: Boolean,
    sources: List<MusicSourceMarket.MarketSource>,
    sourcesLoading: Boolean,
    installedNames: Set<String>,
    onToggle: () -> Unit,
    onInstall: (MusicSourceMarket.MarketSource) -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(16.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        release.tag,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${release.publishedAt}  ·  ${release.sizeBytes / 1024} KB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onToggle,
                    modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                ) {
                    Text(if (expanded) "收起" else "展开")
                }
            }

            if (release.body.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    release.body.trim(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) 24 else 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (expanded) {
                Spacer(Modifier.height(12.dp))
                when {
                    sourcesLoading -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                    ) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "正在下载该版本音源包…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    sources.isEmpty() -> Text(
                        "该版本没有可用音源（${MusicSourceMarket.lastError ?: "解析为空"}）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )

                    else -> {
                        sources.groupBy { it.category.ifBlank { "其他" } }.forEach { (cat, list) ->
                            Text(
                                "$cat（${list.size}）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                            list.forEach { src ->
                                val installed = installedNames.any {
                                    it == src.name || src.name.contains(it) || it.contains(src.name)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                ) {
                                    Text(
                                        src.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (installed) {
                                        Text(
                                            "已安装",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    } else {
                                        TextButton(
                                            onClick = { onInstall(src) },
                                            modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                        ) {
                                            Text("安装", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 「脚本订阅源」免责声明弹窗。
 *
 * 首次进入订阅源时必须展示，用户点「同意并继续」才放行，之后不再弹出
 * （用 [com.rcmiku.music.constants.sourceMarketDisclaimerAcceptedKey] 记录）。
 *
 * 文案是完整法律声明，不要精简 —— 这是给用户看的风险告知。
 */
@Composable
fun SourceMarketDisclaimerDialog(
    onAgree: () -> Unit,
    onDecline: () -> Unit,
) {
    Dialog(
        onDismissRequest = { /* 必须明确选择，点外部不关闭 */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.86f)
        ) {
            Column(Modifier.padding(24.dp)) {
                Text(
                    "免责声明",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(16.dp))

                LazyColumn(Modifier.weight(1f)) {
                    item {
                        Text(
                            "在访问并导入第三方脚本订阅源前，请您务必仔细阅读以下声明：",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(14.dp))
                    }
                    val clauses = listOf(
                        "1. 技术中立性：本软件仅提供中立的 JavaScript 脚本运行环境（WebView），" +
                            "不内置、不提供、不存储、不分发任何音源数据及版权内容。" +
                            "本软件与任何第三方音乐平台均无隶属或合作关系。",
                        "2. 内容来源与风险：本软件展示的订阅源均由互联网开源社区第三方自行维护。" +
                            "用户通过第三方脚本解析、获取的任何音频内容，本软件无法保证其合法性、安全性与稳定性。",
                        "3. 版权与合规：用户使用第三方脚本产生的任何行为，均属于用户个人行为。" +
                            "请确保您拥有相关内容的合法使用权，并务必在下载后 24 小时内删除。" +
                            "强烈呼吁大家支持正版音乐，请前往官方平台开通会员。",
                        "4. 责任豁免：因使用第三方脚本导致的任何版权纠纷、账号封禁、设备损坏或数据丢失，" +
                            "均由用户自行承担全部法律责任，本软件及开发者不承担任何连带责任。"
                    )
                    items(clauses.size) { i ->
                        Text(
                            clauses[i],
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 22.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(14.dp))
                    }
                }

                Spacer(Modifier.height(12.dp))

                // 两个按钮：不同意退出 / 同意并继续
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        onClick = onDecline,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .tvFocusOutline(RoundedCornerShape(24.dp))
                    ) {
                        Text("不同意，退出", maxLines = 1)
                    }
                    Button(
                        onClick = onAgree,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .tvFocusOutline(RoundedCornerShape(24.dp))
                    ) {
                        Text("同意并继续", maxLines = 1)
                    }
                }
            }
        }
    }
}
