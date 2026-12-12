package com.rcmiku.music.ui.components

import com.rcmiku.music.constants.miuixDp
import androidx.activity.compose.BackHandler
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.animation.core.EaseInOutBack
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.MediaMetadata
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.constants.MediaItemHeight
import com.rcmiku.music.constants.lyricBlurEnabledKey
import com.rcmiku.music.utils.alignTranslation
import com.rcmiku.music.utils.parseLrc
import com.rcmiku.music.utils.parseYrc
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.music.viewModel.LyricViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun Lyric(
    /** 进度提供者：歌词页自己按需读取，避免父级每秒更新 position 导致整页重组 */
    positionProvider: () -> Long,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier,
    mediaMetadata: MediaMetadata,
    onBackPressed: () -> Unit = {},
    lyricViewModel: LyricViewModel = hiltViewModel()
) {
    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current
    val currentMediaId = playerState?.currentMediaItem?.mediaId
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val lyric by lyricViewModel.lyric.collectAsState()
    // 解析只在歌词变化时执行，避免每秒进度更新都重新解析
    val lrcLine = remember(lyric?.lrc?.lyric) { lyric?.lrc?.lyric?.parseLrc() }
    // 逐字歌词（klyric）。接口一直有请求（kv=-1），但此前从未消费过。
    // 拿到后按时间对齐到 lrcLine 的同一行，供逐字高亮使用。
    // 逐字歌词已停用。
    //
    // 实测结论：网易云的逐字歌词（yrc）只覆盖约 40% 的曲目 ——
    //   赵雷《署前街少年》整张、陈奕迅《孤勇者》有；
    //   周杰伦、Beyond、以及大部分老歌/翻唱版都没有。
    // 覆盖率太低，显示效果参差不齐（有的歌逐字、有的整行），反而显得不统一，
    // 因此这里恒返回空列表，渲染自动走回退分支（整行显示，与之前完全一致）。
    //
    // 代码保留（parseYrc / KaraokeText / LrcWord 等），将来若想启用，
    // 把下面这行换成 parseYrc() 即可。接口也已保留 v1 版本（它给的 lrc 更完整）。
    val kLines: List<com.rcmiku.music.utils.LrcKLine> = remember { emptyList() }
    val translations = remember(lrcLine, lyric?.tlyric?.lyric) {
        lrcLine?.alignTranslation(lyric?.tlyric?.lyric?.parseLrc().orEmpty())
    }
    var showTranslation by remember { mutableStateOf(true) }
    // 歌词模糊开关（可在歌词页直接切换）
    var lyricBlur by rememberPreference(lyricBlurEnabledKey, true)
    // 歌词字体（设置里可选：默认/黑体/宋体/等宽/手写）
    val context = androidx.compose.ui.platform.LocalContext.current
    val lyricFontName by rememberPreference(com.rcmiku.music.constants.lyricFontKey, "DEFAULT")
    val lyricFont = remember(lyricFontName) { lyricFontFromName(lyricFontName) }
    // 选中了哪个自定义字体（支持导入多个，这里只记住当前用的那个）
    val lyricCustomFontId by rememberPreference(
        com.rcmiku.music.constants.lyricCustomFontIdKey, ""
    )
    // 自定义字体需要运行时从私有目录加载，所以单独解析一次（失败时自动回退 Default）
    val lyricFontFamily = remember(lyricFont, lyricFontName, lyricCustomFontId) {
        lyricFont.resolveFamily(context, lyricCustomFontId)
    }
    // 深度参数：模糊随「离当前行的距离」递增；整体调轻，避免过度模糊产生灰雾感
    val density = LocalDensity.current
    // 每远一行 1.2dp、上限 4.5dp：在 3x 屏上约 3.3px / 12px，
    // 之前 1.5dp/6dp（最大 16px）真高斯下已经糊成灰雾了
    val blurStepPx = with(density) { 1.2.dp.toPx() }
    val maxBlurPx = with(density) { 4.5.dp.toPx() }
    // 位移 / 透明度 / 模糊共用同一时长与缓动，三者天然同步
    val depthDurationMs = 480
    var currentIndex by remember { mutableIntStateOf(0) }
    // ★ 逐字高亮需要一个**会触发重组**的播放位置。
    //   positionProvider() 是普通函数调用 —— 在组合里读它不会建立订阅，
    //   位置变了也不会重组，逐字进度就永远停在画上去的那一刻。
    //   这里用 State 承载，由轮询循环每 100ms 更新一次（只在当前行需要逐字时）。
    var karaokePosition by remember { mutableLongStateOf(0L) }
    var autoScrollEnabled by remember { mutableStateOf(true) }

    // 唯一的滚动作业：新动画开始前先取消上一个。
    // 之前每次 position 变化都新 launch 一个 animateScrollBy，多个动画同时争夺
    // 同一个 ScrollableState，是「一抽一抽 / 机械感」的主因。
    var scrollJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(currentMediaId) {
        currentIndex = 0
        coroutineScope.launch {
            currentMediaId?.toLongOrNull()?.let {
                lyricViewModel.fetchLyric(it)
            }
        }
    }

    BackHandler {
        onBackPressed()
    }

    KeepScreenOn()

    Box(modifier = Modifier.fillMaxHeight()) {

        // 背景：专辑封面模糊 + 渐变压暗，保证歌词可读
        val blurredArtwork = rememberBlurredArtwork(mediaMetadata.artworkUri)
        if (blurredArtwork != null) {
            Image(
                bitmap = blurredArtwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Low,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AsyncImage(
                model = mediaMetadata.artworkUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .statusBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(12.dp)
                    .clip(MaterialTheme.shapes.small)
                    .focusable()
                    .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .clickable { onBackPressed() }
            ) {
                AsyncImage(
                    model = mediaMetadata.artworkUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = imageModifier
                        .size(MediaItemHeight)
                        .graphicsLayer(shape = MaterialTheme.shapes.small, clip = true)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .then(modifier)
                ) {
                    Text(
                        text = (mediaMetadata.extras?.getString("originalTitle") ?: mediaMetadata.title?.toString()).orEmpty(),
                        maxLines = 1,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.basicMarquee(iterations = 1)
                    )
                    Text(
                        text = mediaMetadata.artist?.toString().orEmpty(),
                        maxLines = 1,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.basicMarquee(iterations = 1)
                    )
                }
                TextButton(onClick = { showTranslation = !showTranslation }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) {
                    Text(
                        text = if (showTranslation) "译 开" else "译 关",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (showTranslation) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { lyricBlur = !lyricBlur }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) {
                    Text(
                        text = if (lyricBlur) "模糊 开" else "模糊 关",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (lyricBlur) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            lrcLine?.let { lrcLines ->

                LaunchedEffect(listState.isScrollInProgress) {
                    autoScrollEnabled = !listState.isScrollInProgress
                }

                // 自己轮询进度：只有在「当前行真正变化」时才更新状态与滚动，
                // 因此整页不会随播放进度每秒重组（模糊/动画的开销也随之消失）
                LaunchedEffect(lrcLines) {
                    while (true) {
                        val currentPosition = positionProvider()

                        // 逐字进度：仅当这首歌确实有 klyric 时才更新这个 State，
                        // 否则每帧写一个没人读的 State 纯属浪费。
                        if (kLines.isNotEmpty()) karaokePosition = currentPosition
                        val index = lrcLines.indexOfLast { it.time <= currentPosition }
                        if (index != currentIndex) {
                            currentIndex = index
                            if (autoScrollEnabled && index > 0) {
                                val targetIndex = maxOf(currentIndex - 2, 0)
                                // 先停掉上一次滚动，保证同一时刻只有一个滚动动画在跑
                                scrollJob?.cancel()
                                scrollJob = coroutineScope.launch {
                                    val visibleItem = listState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.index == targetIndex }
                                    if (visibleItem == null) {
                                        // 目标不在视口内（多为拖动进度条后的长距离跳转）：
                                        // 瞬时对齐，避免长时间"追赶"动画
                                        listState.scrollToItem(targetIndex)
                                    } else {
                                        listState.animateScrollBy(
                                            visibleItem.offset.toFloat(),
                                            animationSpec = tween(
                                                durationMillis = 500,
                                                easing = EaseInOutCubic
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        delay(250)
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(
                        count = lrcLines.size,
                    ) { index ->
                        val isCurrent = index == currentIndex
                        val currentText = lrcLines[index].text.isNotEmpty()

                        val mainText = lrcLines[index].text
                        val translationText = translations?.getOrNull(index)
                            ?.takeIf { showTranslation && it != mainText }

                        // 非当前行按「离当前行的距离」递增模糊；当前行半径为 0（保持清晰）
                        // 每行只用一个动画值（focus 0=背景态 1=当前态），
                        // 模糊/透明度都由它推导 —— 动画对象从 3 个/行降到 1 个/行，
                        // 且三者天然同步（同一时钟、同一缓动）。
                        val focus by animateFloatAsState(
                            targetValue = if (isCurrent) 1f else 0f,
                            animationSpec = tween(depthDurationMs, easing = EaseInOutCubic),
                            label = "lineFocus"
                        )
                        val distance = kotlin.math.abs(index - currentIndex)
                        // 只对**远离当前行**的歌词做模糊。
                        // 原先每一行都跑 animateFloatAsState，且 blurRadius 随动画每帧变化，
                        // 而 BlurredText 的缓存 key 里含 blurRadius —— 于是动画期间
                        // 每行每帧都要重新做一次 CPU 位图模糊（一屏十几行 × 几十帧）。
                        // 这是歌词页功耗偏高的主因。
                        // 优化：distance == 0（当前行）模糊恒为 0，直接跳过计算与动画。
                        val targetBlur = if (lyricBlur && distance > 0) {
                            (distance * blurStepPx).coerceAtMost(maxBlurPx)
                        } else 0f
                        // 当前行距离为 0 → 始终清晰（不参与模糊）
                        val lineBlur = targetBlur * (1f - focus)
                        val lineAlpha = 0.5f + 0.5f * focus
                        val translationAlpha = 0.45f + 0.4f * focus

                        if (currentText)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    // 注意：这里不能 clip，否则模糊向外扩散的部分会被裁成硬边
                                    .focusable()
                                    .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                    .clickable {
                                        lrcLines[index].time.let {
                                            mediaController?.seekTo(it)
                                            coroutineScope.launch {
                                                currentIndex = index
                                            }
                                        }
                                    }
                                    // MIUIX：HyperOS 歌词行间距更疏朗
                                    .padding(
                                        vertical = miuixDp(8.dp, 11.dp),
                                        horizontal = miuixDp(4.dp, 6.dp)
                                    )
                            ) {
                                // ── 当前行优先用逐字高亮 ──
                                // 只有当「这一行是当前行」且「klyric 里能找到对应行」时才走逐字，
                                // 否则回退到原来的整行模糊渲染 —— 保证没有逐字数据的歌
                                // 观感与之前完全一致，不会突然变成一坨灰色。
                                val kLine = if (isCurrent) {
                                    kLines.firstOrNull {
                                        kotlin.math.abs(it.time - lrcLines[index].time) <= 120
                                    }
                                } else null

                                if (kLine != null && kLine.words.isNotEmpty()) {
                                    KaraokeText(
                                        line = kLine,
                                        // 读 State 而不是调 positionProvider()：
                                        // 只有读 State 才会在位置变化时触发重组，
                                        // 否则逐字高亮会停在画上去的那一刻不动。
                                        positionMs = karaokePosition,
                                        activeColor = MaterialTheme.colorScheme.primary,
                                        inactiveColor = MaterialTheme.colorScheme.secondary
                                            .copy(alpha = 0.55f),
                                        isCurrentLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    BlurredText(
                                        text = mainText,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontFamily = lyricFontFamily,
                                            fontWeight = lyricFont.weight,
                                            fontStyle = lyricFont.style,
                                            fontSize = 32.sp,
                                            lineHeight = 1.2.em
                                        ),
                                        color = (if (isCurrent) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.secondary).copy(alpha = lineAlpha),
                                        blurRadiusPx = lineBlur,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (!translationText.isNullOrBlank())
                                    BlurredText(
                                        text = translationText,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            // 翻译行跟随所选字体，但保持正体（不跟随斜体，
                                            // 否则中文翻译用斜体会很怪）
                                            fontFamily = lyricFontFamily,
                                            fontWeight = FontWeight.Normal,
                                            fontSize = 20.sp,
                                            lineHeight = 1.25.em
                                        ),
                                        color = (if (isCurrent) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant)
                                            .copy(alpha = translationAlpha),
                                        blurRadiusPx = lineBlur,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 2.dp)
                                    )
                                }
                            }
                        else
                            Row(modifier = Modifier.padding(horizontal = 12.dp)) {
                                if (isCurrent) {
                                    lrcLines.getOrNull(index + 1)?.time?.let { time ->
                                        ThreeDotsAnimation(
                                            times = lrcLines[index].time to time,
                                        )
                                    }
                                }
                            }
                    }
                    item {
                        Spacer(Modifier.padding(vertical = miuixDp(24.dp, 30.dp)))
                    }
                }
            }
        }
    }
}

@Composable
fun ThreeDotsAnimation(
    modifier: Modifier = Modifier,
    dotColor: Color = MaterialTheme.colorScheme.primary,
    dotSize: Dp = 10.dp,
    times: Pair<Long, Long>,
) {
    if (times.let { it.second - it.first } < 6000L)
        return

    val duration = times.second - times.first
    val transition = rememberInfiniteTransition()
    val scale by
    transition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 3000
                1f at 0 using EaseInOutBack
                1.2f at 1500 using EaseInOutBack
                1f at 3000 using EaseInOutBack
            },
            repeatMode = RepeatMode.Reverse
        )
    )

    val alphaAnimations = List(3) { index ->
        transition.animateFloat(
            initialValue = 0.4f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = keyframes {
                    durationMillis = duration.toInt()
                    val start = index * (duration.toInt() / 3)
                    0.5f at start
                    1.0f at start + duration.toInt() / 6
                },
                repeatMode = RepeatMode.Restart
            )
        )
    }

    Canvas(
        modifier = modifier
            .size(48.dp, 16.dp)
            .scale(scale)
    ) {
        val space = 16.dp.toPx()
        val centerY = size.height / 2
        val baseRadius = dotSize.toPx() / 2

        repeat(3) { i ->
            drawCircle(
                color = dotColor.copy(alpha = alphaAnimations[i].value),
                radius = baseRadius,
                center = Offset(
                    x = size.width / 2 - space + i * space,
                    y = centerY
                )
            )
        }
    }
}
