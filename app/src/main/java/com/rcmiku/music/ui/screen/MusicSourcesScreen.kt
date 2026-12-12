package com.rcmiku.music.ui.screen

import com.rcmiku.music.ui.navigation.Screen
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import androidx.compose.foundation.focusable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.R
import com.rcmiku.music.constants.activeSourceIdKey
import com.rcmiku.music.constants.sourcePlaybackEnabledKey
import com.rcmiku.music.constants.sourceQualityKey
import com.rcmiku.music.data.SourceUrlCache
import com.rcmiku.music.data.MusicSource
import com.rcmiku.music.data.MusicSourceResolver
import com.rcmiku.music.data.MusicSourceStore
import com.rcmiku.music.data.SourceDiagnostics
import com.rcmiku.music.data.SourcePlayback
import com.rcmiku.music.data.importedSource
import com.rcmiku.music.data.sourceMediaItem
import com.rcmiku.music.data.toPlatformMap
import com.rcmiku.music.data.toQualityMap
import com.rcmiku.music.ui.icons.LibraryMusic
import com.rcmiku.music.utils.rememberPreference
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val DEFAULT_QUALITY = SourcePlayback.AUTO

private suspend fun runSourceHealthCheck(
    context: android.content.Context,
    source: MusicSource,
    songId: String,
    quality: String,
    vipPath: Boolean
): String {
    val checks = mutableListOf<String>()
    val init = try {
        MusicSourceResolver.initialize(context, source)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        checks += "❌ 初始化失败：${e.message ?: e.javaClass.simpleName}"
        null
    }
    if (init != null) {
        val platforms = init.optJSONObject("sources").toPlatformMap()
        checks += if (platforms.isNotEmpty()) {
            "✅ 初始化成功，声明平台：${platforms.keys.joinToString()}"
        } else {
            "⚠️ 收到初始化事件，但没有 sources 平台声明"
        }
    }

    if (source.supportsSearch) {
        try {
            val songs = MusicSourceResolver.search(context, source, "稻香", page = 1, pageSize = 3)
            checks += "✅ 搜索接口有响应（返回 ${songs.size} 条）"
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            checks += "❌ 搜索失败：${e.message ?: e.javaClass.simpleName}"
        }
    } else {
        checks += "⏭️ 音源未声明搜索能力，跳过搜索"
    }

    if (songId.isBlank()) {
        checks += "⏭️ 未填写歌曲 ID，跳过地址解析"
    } else {
        val musicInfo = JSONObject()
            .put("id", songId)
            .put("songmid", songId)
            .put("name", "音源健康检查")
            .put("singer", "")
            .put("fee", if (vipPath) 1 else 0)
        try {
            val timeoutMs = if (vipPath) 20_000L else 8_000L
            val url = MusicSourceResolver.resolve(context, source, musicInfo, quality, timeoutMs)
            checks += if (url != null) {
                val host = Uri.parse(url).host ?: "未知主机"
                "✅ ${if (vipPath) "VIP" else "普通"}地址解析成功（$host）；仅验证取址，未实际播放"
            } else {
                "❌ ${if (vipPath) "VIP" else "普通"}地址解析失败，请查看下方诊断日志"
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            checks += "❌ ${if (vipPath) "VIP" else "普通"}解析异常：${e.message ?: e.javaClass.simpleName}"
        }
    }
    return checks.joinToString("\n")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicSourcesScreen(navController: NavHostController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val sources = remember { mutableStateListOf<MusicSource>() }
    val results = remember { mutableStateListOf<JSONObject>() }
    val mediaController = LocalPlayerController.current.controller

    var query by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<MusicSource?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var diagTick by remember { mutableStateOf(0) }
    var showDiagnostics by remember { mutableStateOf(false) }
    // 调试工具区默认折叠（健康检查/解析测试/搜索/诊断都不是日常操作）
    var showDebugTools by remember { mutableStateOf(false) }

    // ── 脚本订阅源状态 ──
    var showMarket by remember { mutableStateOf(false) }
    var marketLoading by remember { mutableStateOf(false) }
    var marketSources by remember { mutableStateOf<List<com.rcmiku.music.data.MusicSourceMarket.MarketSource>>(emptyList()) }
    var marketReleaseTag by remember { mutableStateOf("") }
    var marketError by remember { mutableStateOf<String?>(null) }
    var marketQuery by remember { mutableStateOf("") }
    // 免责声明：首次进入订阅源时必须同意，之后不再弹
    var disclaimerAccepted by rememberPreference(
        com.rcmiku.music.constants.sourceMarketDisclaimerAcceptedKey, false
    )
    var showDisclaimer by remember { mutableStateOf(false) }
    var testSongId by remember { mutableStateOf("") }
    var testResult by remember { mutableStateOf("") }
    var healthCheckResult by remember { mutableStateOf("") }
    var healthCheckVip by remember { mutableStateOf(false) }
    val diagLines = remember(diagTick) { SourceDiagnostics.snapshot() }

    var sourcePlayback by rememberPreference(sourcePlaybackEnabledKey, false)
    var activeSourceId by rememberPreference(activeSourceIdKey, "")
    var sourceQuality by rememberPreference(sourceQualityKey, DEFAULT_QUALITY)

    // ★ 音源列表刷新：不能只在页面首次进入时读一次。
    //
    //   原来 LaunchedEffect(Unit) 只在首帧跑一次，之后：
    //     · 在别的页面导入/删除音源 → 回来还是旧列表
    //     · 修改路由/启停音源后列表状态不同步
    //   现在用 refreshTick 控制，任何会改变音源的操作都 bump 一次。
    var refreshTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(refreshTick) {
        val latest = MusicSourceStore.all(context)
        sources.clear()
        sources.addAll(latest)
        // 列表变化后同步运行时状态，保证「当前音源」指向的确实是启用中的那个
        SourcePlayback.refresh(context)
    }

    fun bumpDiagnostics() {
        diagTick++
    }

    fun searchableSource(): MusicSource? = sources.firstOrNull { it.enabled && it.supportsSearch }

    fun activeSource(): MusicSource? =
        sources.firstOrNull { it.id == activeSourceId } ?: sources.firstOrNull { it.enabled }

    fun enableSource(source: MusicSource) {
        activeSourceId = source.id
        sourcePlayback = true
        SourcePlayback.apply(true, source.id, sourceQuality)
        // ★ 释放已加载的旧音源运行时。
        //
        //   不释放的话，解析器会继续用上一次加载的脚本（loadedSourceId 缓存），
        //   新装的音源要等 App 重启才会真正生效（用户实测反馈）。
        //   释放后下一次解析会重新加载当前 activeSourceId 对应的脚本。
        MusicSourceResolver.release()
        // 直链缓存也清掉：旧音源解析出的地址不适用于新音源
        SourceUrlCache.clear()
    }

    fun playResults(index: Int) {
        val source = searchableSource() ?: run { status = "当前没有支持搜索的音源"; return }
        if (results.isEmpty()) return
        val player = mediaController ?: return
        val items = results.map { song ->
            sourceMediaItem(
                source = source,
                musicInfo = JSONObject(song.toString()),
                title = song.optString("name", "未知歌曲"),
                artist = song.optString("singer", song.optString("artist", "未知歌手")),
                artwork = song.optString("pic").ifBlank { song.optString("cover") }.ifBlank { null },
                quality = sourceQuality
            )
        }
        player.setMediaItems(items, index.coerceIn(0, items.lastIndex), 0L)
        player.prepare()
        player.play()
        status = "正在播放：${results[index].optString("name", "")}"
        bumpDiagnostics()
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            runCatching {
                val script = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("无法读取音源文件")
                require(script.isNotBlank()) { "音源文件为空" }
                status = "正在加载并验证音源..."
                val initial = importedSource(script)
                val info = MusicSourceResolver.initialize(context, initial)
                val declared = info.optJSONObject("sources")
                val platforms = declared.toPlatformMap()
                require(platforms.isNotEmpty()) {
                    "该脚本没有声明可用音源。inited 内容：${info.toString().take(200)}"
                }
                // ★ 名称坚持用脚本头部的 @name（importedSource 已解析好）。
                //
                //   之前这里用 `declared` 里第一个平台的 name 覆盖它，
                //   而第一个平台几乎总是 wy（网易云音乐），
                //   结果无论导入什么脚本，列表里一律显示「网易云音乐」
                //   （用户截图确认：星海/全豆要/墨澜 全都变成同一个名字）。
                //   平台名只用于「提供平台」那一行，不该当音源名。
                val source = initial.copy(
                    platforms = platforms,
                    // ★ 保存脚本声明的音质能力，解析时按它生成降级链
                    qualitys = declared.toQualityMap(),
                    enabled = true
                )
                val existing = sources.indexOfFirst { it.id == source.id }
                if (existing >= 0) sources[existing] = source else sources.add(source)
                MusicSourceStore.save(context, source)
                // 导入即生效：设为当前解析音源并打开开关
                enableSource(source)
                status = "已导入并启用：${source.name}（${platforms.keys.joinToString()}）"
            }.onFailure { status = it.message ?: "导入失败" }
            busy = false
            bumpDiagnostics()
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.music_sources)) },
            navigationIcon = {
                IconButton(onClick = { navController.navigateUp() }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            },
            actions = {
                IconButton(
                    onClick = { picker.launch(arrayOf("application/javascript", "text/javascript", "text/plain", "*/*")) },
                    modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "导入 JS 音源")
                }
            }
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            LazyColumn(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                // 悬浮迷你条让位
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    bottom = com.rcmiku.music.ui.components.LocalFloatingNavContentPadding.current
                )
            ) {

                // ── 顶部头图卡（参考 HyperOS 设置页：图标 + 大标题 + 说明 + 已加载数）
                item {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(percent = 50))
                                    .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f))
                            ) {
                                Icon(
                                    Icons.Default.PlayArrow, null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Text(
                                "JavaScript 自定义音源",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                "导入洛雪 user-api v2 脚本，扩展播放地址、歌词和封面解析。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                            Text(
                                "已加载 ${sources.size} 个脚本" +
                                    if (sources.isNotEmpty()) "：${sources.joinToString(" + ") { it.name }}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("音源解析播放", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        if (activeSourceId.isBlank()) "尚未选择音源"
                                        else "当前：${sources.firstOrNull { it.id == activeSourceId }?.name ?: activeSourceId}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(checked = sourcePlayback, onCheckedChange = { enabled ->
                                    sourcePlayback = enabled
                                    SourcePlayback.apply(enabled, activeSourceId, sourceQuality)
                                    // ★ 启停音源会改变解析链路，必须释放旧运行时 + 刷新列表
                                    MusicSourceResolver.release()
                                    refreshTick++
                                    bumpDiagnostics()
                                })
                            }
                            Text(
                                "音质：默认跟随设置里的「音质」，音源不支持时由其自动降级",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            // ★ 用横向滚动而不是普通 Row：
                            //   音质选项数量随脚本能力变化（可能 8~9 个），
                            //   普通 Row 会把它们挤成竖排文字（用户截图确认）。
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                run {
                                    // ★★ 音质选项按当前音源**实际支持的能力**动态生成
                                    //   （参考像素播放器：读脚本 inited 的 qualitys）。
                                    //   之前写死 5 档，脚本不支持时选了就失败。
                                    val activeSrc = sources.firstOrNull { it.id == activeSourceId }
                                    val declared = activeSrc?.qualitys
                                        ?.values?.flatten()?.distinct().orEmpty()
                                    val qOrder = listOf(
                                        "jymaster", "sky", "jyeffect", "atmos", "master",
                                        "24bit", "flac24bit", "hires", "flac",
                                        "320k", "192k", "128k"
                                    )
                                    val opts = if (declared.isNotEmpty()) {
                                        listOf(SourcePlayback.AUTO) + declared.sortedBy {
                                            qOrder.indexOf(it).let { i -> if (i >= 0) i else 999 }
                                        }
                                    } else {
                                        listOf(
                                            SourcePlayback.AUTO, "128k", "320k",
                                            "flac", "flac24bit"
                                        )
                                    }
                                    opts.forEach { option ->
                                    FilterChip(
                                        selected = sourceQuality == option,
                                        onClick = {
                                            sourceQuality = option
                                            SourcePlayback.apply(sourcePlayback, activeSourceId, option)
                                            // 音质变了，直链缓存里的旧档位地址不能再用
                                            SourceUrlCache.clear()
                                            refreshTick++
                                            bumpDiagnostics()
                                        },
                                        label = {
                                            Text(
                                                text = if (option == SourcePlayback.AUTO) "跟随" else option,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    )
                                }
                                }
                            }
                        }
                    }
                }

                // ── 脚本订阅源入口 ──
                item {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .focusable()
                            .tvFocusOutline(RoundedCornerShape(20.dp))
                            .clickable {
                                if (disclaimerAccepted) showMarket = true
                                else showDisclaimer = true
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(com.rcmiku.music.ui.components.miuix.MiuixTileColors.Orange)
                            ) {
                                Icon(
                                    Icons.Default.ShoppingCart, null,
                                    tint = Color.White, modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "脚本订阅源",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "从 GitHub 订阅社区音源脚本，一键安装",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // ── 平台路由入口 ──
                //   多个音源时才有意义：让用户按平台给音源排序，
                //   某个平台某个音源不给力时自动下探下一个。
                if (sources.size >= 2) {
                    item { Spacer(Modifier.height(10.dp)) }
                    item {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .focusable()
                                .tvRowHighlight(RoundedCornerShape(14.dp))
                                .clickable {
                                    navController.navigate(Screen.PlatformRoutes.route)
                                }
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(com.rcmiku.music.ui.components.miuix.MiuixTileColors.Blue)
                            ) {
                                Icon(
                                    com.rcmiku.music.ui.icons.GraphicEq, null,
                                    tint = Color.White, modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "平台路由",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "按平台指定音源优先级，失败自动下探备用",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                com.rcmiku.music.ui.icons.ChevronRight, null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                item {
                    Text("已安装音源（${sources.size}）", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }

                if (sources.isEmpty()) {
                    item {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(LibraryMusic, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("尚未导入音源", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = { picker.launch(arrayOf("application/javascript", "text/javascript", "text/plain", "*/*")) }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) {
                                Text("选择 JS 文件")
                            }
                            // 内置音源已移除（改为脚本订阅源提供）。
                            // 这里引导用户去市场里挑一个装上。
                            OutlinedButton(
                                onClick = { showMarket = true },
                                modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            ) {
                                Text("从脚本订阅源安装")
                            }
                        }
                    }
                } else {
                    items(sources, key = { it.id }) { source ->
                        // 参考 HyperOS 音源卡：圆形首字徽标 + 名称 + 使用中标记 +
                        // 平台行 + 可折叠简介 + 启用开关 / 设为当前
                        val palette = listOf(
                            com.rcmiku.music.ui.components.miuix.MiuixTileColors.Orange,
                            com.rcmiku.music.ui.components.miuix.MiuixTileColors.Orange,
                            com.rcmiku.music.ui.components.miuix.MiuixTileColors.Blue,
                            com.rcmiku.music.ui.components.miuix.MiuixTileColors.Green,
                            com.rcmiku.music.ui.components.miuix.MiuixTileColors.Purple,
                            com.rcmiku.music.ui.components.miuix.MiuixTileColors.Pink,
                        )
                        val tint = palette[sources.indexOf(source) % palette.size]
                        val isActive = activeSourceId == source.id
                        var expanded by remember { mutableStateOf(false) }

                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    com.rcmiku.music.ui.components.SourceAvatarBadge(
                                        name = source.name, tint = tint
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                source.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isActive) {
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    "使用中",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        // 副标题：版本号（脚本 @version）+ 类型
                                        // 有版本时优先显示 "v3.2.14"，比裸 "music" 有意义
                                        val subtitle = buildString {
                                            if (source.version.isNotBlank()) {
                                                append(if (source.version.startsWith("v", true)) source.version else "v${source.version}")
                                            }
                                            if (source.type.isNotBlank()) {
                                                if (isNotEmpty()) append(" · ")
                                                append(source.type)
                                            }
                                        }
                                        if (subtitle.isNotBlank()) {
                                            Text(
                                                subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { deleting = source },
                                        modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete, "删除音源",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                // 音源简介（脚本 @description）
                                // 例：「GDAPI | 聚合 | ChKSz API | 全平台支持24FLAC…」
                                if (source.description.isNotBlank()) {
                                    Text(
                                        source.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (source.platforms.isNotEmpty()) {
                                    Text(
                                        "提供平台：${source.platforms.keys.joinToString(" · ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .focusable()
                                        .tvFocusOutline(RoundedCornerShape(12.dp))
                                        .clickable { expanded = !expanded }
                                ) {
                                    Icon(
                                        if (expanded) androidx.compose.material.icons.Icons.Default.KeyboardArrowUp else androidx.compose.material.icons.Icons.Default.KeyboardArrowDown,
                                        null,
                                        tint = tint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        if (expanded) "收起简介" else "查看简介",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tint
                                    )
                                }
                                if (expanded) {
                                    Text(
                                        "支持动作：${source.allActions.joinToString(" · ").ifBlank { "无" }}；" +
                                            (if (source.supportsSearch) "支持直接搜歌" else "仅解析播放地址"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("启用", style = MaterialTheme.typography.bodyMedium)
                                    Spacer(Modifier.width(8.dp))
                                    Switch(source.enabled, onCheckedChange = { enabled ->
                                        val updated = source.copy(enabled = enabled)
                                        val index = sources.indexOfFirst { it.id == source.id }
                                        if (index >= 0) sources[index] = updated
                                        scope.launch { MusicSourceStore.save(context, updated) }
                                    })
                                    Spacer(Modifier.weight(1f))
                                    if (!isActive) {
                                        TextButton(
                                            onClick = { enableSource(source); bumpDiagnostics() },
                                            modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                        ) { Text("设为当前") }
                                    }
                                }
                            }
                        }
                    }
                    // ── 音源调试工具（默认折叠）：健康检查 / 解析测试 / 搜索 / 诊断
                    item {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .focusable()
                                .tvFocusOutline(RoundedCornerShape(20.dp))
                                .clickable { showDebugTools = !showDebugTools }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "音源调试工具",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    if (showDebugTools) "收起" else "展开",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    if (showDebugTools) androidx.compose.material.icons.Icons.Default.KeyboardArrowUp else androidx.compose.material.icons.Icons.Default.KeyboardArrowDown,
                                    null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    if (showDebugTools) {
                    item {
                        val source = activeSource()
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("音源健康检查", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "检查脚本初始化、可用接口和播放地址解析。VIP 检查只验证音源是否返回地址，不会下载或播放歌曲。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("VIP 路径", modifier = Modifier.weight(1f))
                                    Switch(checked = healthCheckVip, onCheckedChange = { healthCheckVip = it })
                                }
                                Button(
                                    enabled = source != null && !busy,
                                    onClick = {
                                        val selected = source ?: return@Button
                                        busy = true
                                        healthCheckResult = "检查中…"
                                        SourceDiagnostics.log("开始健康检查：${selected.name}，VIP=${healthCheckVip}")
                                        scope.launch {
                                            healthCheckResult = runSourceHealthCheck(
                                                context = context,
                                                source = selected,
                                                songId = testSongId.trim(),
                                                quality = sourceQuality,
                                                vipPath = healthCheckVip
                                            )
                                            busy = false
                                            bumpDiagnostics()
                                        }
                                    },
                                    modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                ) { Text(if (source == null) "没有可检查的音源" else "开始检查：${source.name}") }
                                if (healthCheckResult.isNotBlank()) {
                                    Text(
                                        healthCheckResult,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }


                    // 手动解析测试
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("普通歌曲解析测试", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "填一个网易云歌曲 ID，直接看这个音源能否解析出普通歌曲播放地址。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        testSongId, { testSongId = it }, Modifier.weight(1f),
                                        singleLine = true, label = { Text("歌曲 ID") }
                                    )
                                    IconButton(enabled = testSongId.isNotBlank() && !busy, onClick = {
                                        val source = activeSource() ?: run { testResult = "没有可用音源"; return@IconButton }
                                        busy = true
                                        testResult = "解析中…"
                                        scope.launch {
                                            runCatching {
                                                val info = JSONObject()
                                                    .put("id", testSongId.trim())
                                                    .put("songmid", testSongId.trim())
                                                    .put("name", "测试歌曲")
                                                    .put("singer", "")
                                                MusicSourceResolver.resolve(context, source, info, sourceQuality)
                                            }.onSuccess { url ->
                                                testResult = url ?: "解析失败（请看下方诊断）"
                                            }.onFailure { testResult = "解析异常：${it.message}" }
                                            busy = false
                                            bumpDiagnostics()
                                        }
                                    }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) { Icon(Icons.Default.PlayArrow, contentDescription = "解析") }
                                }
                                if (testResult.isNotBlank()) {
                                    Text(testResult, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                item {
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("搜索音源", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (results.isNotEmpty()) TextButton(onClick = { playResults(0) }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("全部播放") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            query, { query = it }, Modifier.weight(1f), singleLine = true, label = { Text("歌曲或歌手") }
                        )
                        IconButton(enabled = query.isNotBlank() && !busy, onClick = {
                            val source = searchableSource() ?: run { status = "当前没有支持搜索的音源（musicSearch）"; return@IconButton }
                            busy = true
                            results.clear()
                            status = "正在搜索..."
                            scope.launch {
                                runCatching { MusicSourceResolver.search(context, source, query, 1, 30) }
                                    .onSuccess { list ->
                                        results.addAll(list)
                                        status = if (list.isEmpty()) "没有找到歌曲" else "找到 ${list.size} 首歌曲"
                                    }
                                    .onFailure { status = it.message ?: "搜索失败" }
                                busy = false
                                bumpDiagnostics()
                            }
                        }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) { Icon(Icons.Default.Search, contentDescription = "搜索") }
                    }
                }

                if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                if (status.isNotBlank()) {
                    item {
                        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                items(results.size) { index ->
                    val song = results[index]
                    Row(
                        Modifier.fillMaxWidth().focusable().tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).clickable { playResults(index) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(song.optString("name", "未知歌曲"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                song.optString("singer", song.optString("artist", "未知歌手")),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { playResults(index) }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "播放")
                        }
                    }
                }

                // 诊断日志
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showDiagnostics = !showDiagnostics; bumpDiagnostics() }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) {
                            Text(if (showDiagnostics) "收起诊断" else "查看诊断")
                        }
                        TextButton(onClick = { diagTick++ }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("刷新") }
                        TextButton(onClick = {
                            clipboard.setText(AnnotatedString(SourceDiagnostics.snapshot().joinToString("\n")))
                        }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("复制") }
                        TextButton(onClick = { SourceDiagnostics.clear(); bumpDiagnostics() }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("清空") }
                    }
                }

                if (showDiagnostics) {
                    val lines = diagLines
                    if (lines.isEmpty()) {
                        item { Text("暂无日志", style = MaterialTheme.typography.bodySmall) }
                    } else {
                        items(lines.size) { i ->
                            Text(
                                lines[lines.size - 1 - i],
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                    }
            }
        }
    }

    // ── 免责声明（首次进入，必须先同意）──
    if (showDisclaimer) {
        com.rcmiku.music.ui.components.SourceMarketDisclaimerDialog(
            onAgree = {
                disclaimerAccepted = true
                showDisclaimer = false
                showMarket = true
            },
            onDecline = {
                showDisclaimer = false
                // 「不同意，退出」：直接退出音源管理页
                navController.navigateUp()
            }
        )
    }

    // ── 脚本订阅源对话框 ──
    if (showMarket) {
        com.rcmiku.music.ui.components.MusicSourceMarketDialog(
            installedNames = sources.map { it.name }.toSet(),
            onDismiss = { showMarket = false },
            onInstall = { marketSrc ->
                // 复用现有导入链路：解析 → 初始化验证 → 保存 → 启用
                busy = true
                status = "正在安装：${marketSrc.name}"
                scope.launch {
                    runCatching {
                        val script = marketSrc.script
                        require(script.isNotBlank()) { "脚本内容为空" }
                        val initial = importedSource(script)
                        val info = MusicSourceResolver.initialize(context, initial)
                        val declared = info.optJSONObject("sources")
                        val platforms = declared.toPlatformMap()
                        require(platforms.isNotEmpty()) {
                            "该脚本没有声明可用音源。inited 内容：${info.toString().take(200)}"
                        }
                        // 同上方手动导入：名称用脚本 @name，不要被第一个平台名覆盖
                        val source = initial.copy(
                            platforms = platforms,
                            qualitys = declared.toQualityMap(),
                            enabled = true
                        )
                        val existing = sources.indexOfFirst { it.id == source.id }
                        if (existing >= 0) sources[existing] = source else sources.add(source)
                        MusicSourceStore.save(context, source)
                        enableSource(source)
                        status = "已安装并启用：${source.name}"
                        showMarket = false
                    }.onFailure { status = "安装失败：${it.message}" }
                    busy = false
                    bumpDiagnostics()
                }
            }
        )
    }

    deleting?.let { source ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除音源") },
            text = { Text("确定删除“${source.name}”？") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { MusicSourceStore.remove(context, source.id) }
                    sources.removeAll { it.id == source.id }
                    if (activeSourceId == source.id) {
                        activeSourceId = ""
                        SourcePlayback.apply(sourcePlayback, "", sourceQuality)
                    }
                    MusicSourceResolver.release()
                    deleting = null
                    bumpDiagnostics()
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("取消") } }
        )
    }
}
