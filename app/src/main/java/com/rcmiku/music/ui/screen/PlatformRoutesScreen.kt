package com.rcmiku.music.ui.screen

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.rcmiku.music.data.MusicSource
import com.rcmiku.music.data.MusicSourceStore
import com.rcmiku.music.data.PlatformRoutes
import kotlinx.coroutines.launch

/**
 * 平台路由设置页。
 *
 * 左侧是音乐平台，右侧是已安装的音源。每个平台可以配置一串音源优先级：
 * 第一个是首选（实线），后面是备用（虚线）。解析时依次尝试，第一个给出地址的就赢。
 *
 * 为什么需要：聚合音源各有强项 —— 星海擅长 QQ/酷狗，墨澜擅长酷我。
 * 之前只能设一个全局音源，某个平台它不给力就整首歌失败。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlatformRoutesScreen(navController: NavHostController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var sources by remember { mutableStateOf<List<MusicSource>>(emptyList()) }
    var table by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    // 当前选中的平台（点平台 → 再点音源来连线）
    var selectedPlatform by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        sources = runCatching { MusicSourceStore.all(context) }.getOrDefault(emptyList())
        runCatching { PlatformRoutes.refresh(context) }
        table = PlatformRoutes.current()
    }

    /** 点音源：把该音源追加到选中平台的链条里（已在链条里则移除）。 */
    fun toggleSource(platform: String, sourceId: String) {
        val current = table[platform].orEmpty()
        val next = if (sourceId in current) current - sourceId else current + sourceId
        val newTable = table.toMutableMap().apply {
            if (next.isEmpty()) remove(platform) else put(platform, next)
        }
        table = newTable
        scope.launch {
            runCatching { PlatformRoutes.save(context, newTable) }
            snackbar.showSnackbar(
                if (next.isEmpty()) "已清空 ${PlatformRoutes.platformLabel(platform)} 的路由"
                else "${PlatformRoutes.platformLabel(platform)}：${next.size} 个音源"
            )
        }
    }

    Scaffold(
        snackbarHost = {
            com.rcmiku.music.ui.components.FloatingSafeSnackbarHost(snackbar)
        },
        topBar = {
            TopAppBar(
                title = { Text("平台路由") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                    }
                },
            )
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(8.dp))

            // ── 说明卡 ──
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "平台路由",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "点平台 → 点右侧音源连线；实线为首选，虚线为备用",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (table.isNotEmpty()) {
                            TextButton(onClick = {
                                table = emptyMap()
                                scope.launch {
                                    runCatching { PlatformRoutes.save(context, emptyMap()) }
                                    snackbar.showSnackbar("已清空全部路由")
                                }
                            }) { Text("清空") }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            if (sources.isEmpty()) {
                Text(
                    "还没有安装任何音源。请先在「脚本订阅源」里安装至少一个。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                // ── 路由可视化 ──
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                ) {
                    RouteGraph(
                        platforms = PlatformRoutes.KNOWN_PLATFORMS,
                        sources = sources,
                        table = table,
                        onConnect = { plat, srcId -> toggleSource(plat, srcId) },
                        onDisconnect = { plat, srcId ->
                            val cur = table[plat].orEmpty()
                            val next = table.toMutableMap().apply {
                                if (cur.size <= 1) remove(plat) else put(plat, cur - srcId)
                            }
                            table = next
                            scope.launch { runCatching { PlatformRoutes.save(context, next) } }
                        },
                    )
                }

                Spacer(Modifier.height(16.dp))

                // ── 操作提示 ──
                selectedPlatform?.let { plat ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                "正在配置：${PlatformRoutes.platformLabel(plat)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "点击右侧音源添加/移除。顺序即优先级：先点的先尝试。",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                // ── 各平台详情（也能用按钮微调）──
                Text(
                    "已配置的路由",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                if (table.isEmpty()) {
                    Text(
                        "还没有配置任何路由。没配置的平台会用「当前激活音源」解析。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    table.forEach { (plat, ids) ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        PlatformRoutes.platformLabel(plat),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = {
                                        val t = table.toMutableMap()
                                        t.remove(plat)
                                        table = t
                                        scope.launch {
                                            runCatching { PlatformRoutes.save(context, t) }
                                        }
                                    }) { Text("清除", fontSize = 12.sp) }
                                }
                                Spacer(Modifier.height(4.dp))
                                ids.forEachIndexed { i, srcId ->
                                    val name = sources.firstOrNull { it.id == srcId }?.name ?: "（已卸载）"
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            Modifier
                                                .size(20.dp)
                                                .background(
                                                    if (i == 0) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                                                    CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                "${i + 1}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (i == 0) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (i == 0) MaterialTheme.colorScheme.onSurface
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (i == 0) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                "首选",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(
                Modifier.height(
                    32.dp + com.rcmiku.music.ui.components
                        .LocalFloatingNavContentPadding.current
                )
            )
        }
    }
}

/**
 * 可拖拽连线的路由图。
 *
 * 交互：按住左侧平台旁的圆点往右拖 → 拖到某个音源上松手 = 建立连线（追加到链尾）。
 * 已存在的连线可以点它的终点圆点删除。
 *
 * 相比「点平台 → 点音源」，拖拽更直观（就是用户看到的那个「拉一根线过去」的动作）。
 */
@Composable
private fun RouteGraph(
    platforms: List<String>,
    sources: List<MusicSource>,
    table: Map<String, List<String>>,
    onConnect: (platform: String, sourceId: String) -> Unit,
    onDisconnect: (platform: String, sourceId: String) -> Unit,
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val targetHighlight = MaterialTheme.colorScheme.tertiary
    val rowHeight = 56.dp
    val dotRadius = 7.dp

    // 拖拽中的状态：起点平台 + 当前指针位置（null = 没在拖）
    var dragPlatform by remember { mutableStateOf<String?>(null) }
    var dragPos by remember { mutableStateOf<Offset?>(null) }
    // 悬停中的目标音源索引（松手就连接到它）
    var hoveredSource by remember { mutableStateOf<Int?>(null) }

    val density = androidx.compose.ui.platform.LocalDensity.current
    val rowHeightPx = with(density) { rowHeight.toPx() }
    val dotRadiusPx = with(density) { dotRadius.toPx() }

    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(rowHeight * maxOf(platforms.size, sources.size))
            .padding(horizontal = 12.dp)
    ) {
        // 整图宽度（px）。连线层的 Canvas 和拖拽回调都用它换算坐标。
        val graphWidthPx = with(density) { maxWidth.toPx() }
        val leftXpx = graphWidthPx * 0.40f
        // ── 连线层 ──
        Canvas(Modifier.fillMaxSize()) {
            val leftX = size.width * 0.40f
            val rightX = size.width * 0.60f

            // 已建立的连线
            platforms.forEachIndexed { pi, plat ->
                val fromY = rowHeightPx * pi + rowHeightPx / 2
                table[plat].orEmpty().forEachIndexed { ci, srcId ->
                    val si = sources.indexOfFirst { it.id == srcId }
                    if (si < 0) return@forEachIndexed
                    val toY = rowHeightPx * si + rowHeightPx / 2
                    drawBezier(
                        from = Offset(leftX, fromY),
                        to = Offset(rightX, toY),
                        color = if (ci == 0) lineColor else lineColor.copy(alpha = 0.5f),
                        dashed = ci > 0,
                        width = if (ci == 0) 3.5f else 2.5f,
                    )
                }
            }

            // 拖拽中的预览线
            val startPlat = dragPlatform
            val cur = dragPos
            if (startPlat != null && cur != null) {
                val fromY = rowHeightPx * platforms.indexOf(startPlat) + rowHeightPx / 2
                drawBezier(
                    from = Offset(leftX, fromY),
                    to = cur,
                    color = targetHighlight.copy(alpha = 0.85f),
                    dashed = true,
                    width = 3f,
                )
            }
        }

        // ── 左列：平台（原点 = 拖拽起点）──
        Column(Modifier.fillMaxHeight().width(with(density) { 132.dp })) {
            platforms.forEachIndexed { pi, plat ->
                val inChain = table[plat].orEmpty().isNotEmpty()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(rowHeight),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        PlatformRoutes.platformLabel(plat),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    // 拖拽把手：在这里按下并拖动
                    Box(
                        Modifier
                            .size(28.dp)
                            .pointerInput(plat) {
                                detectDragGestures(
                                    onDragStart = {
                                        dragPlatform = plat
                                        dragPos = Offset(leftXpx, rowHeightPx * pi + rowHeightPx / 2)
                                    },
                                    onDrag = { change, _ ->
                                        dragPos = change.position.let { p ->
                                            // change.position 是相对把手的，换算成整图的坐标
                                            Offset(
                                                x = leftXpx + p.x,
                                                y = rowHeightPx * pi + rowHeightPx / 2 + p.y
                                            )
                                        }
                                        // 判断是否悬停在某个音源行上
                                        val py = (dragPos?.y ?: 0f) / rowHeightPx
                                        val idx = py.toInt()
                                        hoveredSource = idx.takeIf {
                                            it in sources.indices &&
                                                (dragPos?.x ?: 0f) > graphWidthPx * 0.55f
                                        }
                                    },
                                    onDragEnd = {
                                        val plat2 = dragPlatform
                                        val target = hoveredSource
                                        if (plat2 != null && target != null) {
                                            onConnect(plat2, sources[target].id)
                                        }
                                        dragPlatform = null
                                        dragPos = null
                                        hoveredSource = null
                                    },
                                    onDragCancel = {
                                        dragPlatform = null
                                        dragPos = null
                                        hoveredSource = null
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier
                                .size(if (dragPlatform == plat) dotRadius * 2.4f else dotRadius * 2)
                                .background(
                                    if (inChain || dragPlatform == plat) lineColor else lineColor.copy(alpha = 0.3f),
                                    CircleShape
                                )
                        )
                    }
                }
            }
        }

        // ── 右列：音源（拖到这里的圆点上松手 = 连线）──
        Column(
            Modifier
                .fillMaxHeight()
                .width(with(density) { 150.dp })
                .align(Alignment.TopEnd)
        ) {
            sources.forEachIndexed { si, src ->
                val hovered = hoveredSource == si
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .background(
                            if (hovered) targetHighlight.copy(alpha = 0.25f) else Color.Transparent,
                            RoundedCornerShape(10.dp)
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(if (hovered) dotRadius * 2.4f else dotRadius * 2)
                            .background(
                                if (hovered) targetHighlight else lineColor.copy(alpha = 0.3f),
                                CircleShape
                            )
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        src.name,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/** 画一条从 from 到 to 的贝塞尔曲线（与参考图一致的柔和弧线）。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBezier(
    from: Offset,
    to: Offset,
    color: Color,
    dashed: Boolean,
    width: Float,
) {
    val path = Path().apply {
        moveTo(from.x, from.y)
        val midX = (from.x + to.x) / 2
        cubicTo(midX, from.y, midX, to.y, to.x, to.y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = width,
            pathEffect = if (dashed) {
                androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 9f))
            } else null
        )
    )
}
