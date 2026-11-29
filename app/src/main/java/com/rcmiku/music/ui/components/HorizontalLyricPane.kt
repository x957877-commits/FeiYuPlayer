package com.rcmiku.music.ui.components

import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.constants.miuixDp
import com.rcmiku.music.utils.alignTranslation
import com.rcmiku.music.utils.parseLrc
import com.rcmiku.music.viewModel.LyricViewModel

/**
 * 横屏播放页右栏的**滚动歌词**。
 *
 * 为什么单独写一个而不是复用 `Lyric()`：
 *   `Lyric()` 是整页组件（自带顶栏、模糊背景、返回按钮、返回手势），
 *   塞进播放页右栏会带来重复的返回按钮和错误的背景层。
 *   这里只保留「滚动 + 高亮 + 点击跳转」这三件事，数据与解析完全复用同一套：
 *   `parseLrc()` / `alignTranslation()` / 同一个 LyricViewModel。
 *
 * 与全屏歌词页的差异（有意为之）：
 *   · 不做逐行模糊（横屏空间小，模糊会显得浑浊），改用透明度区分远近；
 *   · 当前行加粗放大并加主色，其余行暗一些；
 *   · 当前行始终自动居中。
 */
@Composable
fun HorizontalLyricPane(
    position: Long,
    mediaId: String?,
    modifier: Modifier = Modifier,
    lyricViewModel: LyricViewModel = hiltViewModel(),
) {
    // position / mediaId 由播放页传入 —— 与进度条、标题使用**同一个数据源**，
    // 保证歌词高亮与音频严格同步（自己去 PlayerState 读会是另一个节拍）。
    val mediaController = LocalPlayerController.current.controller
    val currentMediaId = mediaId

    val lyric by lyricViewModel.lyric.collectAsState()
    // 解析只在歌词变化时执行，避免每秒进度更新都重新解析
    // 歌词字体（与歌词页共用同一项设置）
    val context = androidx.compose.ui.platform.LocalContext.current
    val lyricFontName by com.rcmiku.music.utils.rememberPreference(
        com.rcmiku.music.constants.lyricFontKey, "DEFAULT"
    )
    val lyricFont = androidx.compose.runtime.remember(lyricFontName) {
        com.rcmiku.music.ui.components.lyricFontFromName(lyricFontName)
    }
    val lyricCustomFontId by com.rcmiku.music.utils.rememberPreference(
        com.rcmiku.music.constants.lyricCustomFontIdKey, ""
    )
    val lyricFontFamily = androidx.compose.runtime.remember(
        lyricFont, lyricFontName, lyricCustomFontId
    ) {
        lyricFont.resolveFamily(context, lyricCustomFontId)
    }
    val lrcLines = remember(lyric?.lrc?.lyric) { lyric?.lrc?.lyric?.parseLrc().orEmpty() }
    val translations = remember(lrcLines, lyric?.tlyric?.lyric) {
        lrcLines.alignTranslation(lyric?.tlyric?.lyric?.parseLrc().orEmpty())
    }

    LaunchedEffect(currentMediaId) {
        currentMediaId?.toLongOrNull()?.let { lyricViewModel.fetchLyric(it) }
    }

    // 当前行由播放进度推导（而不是自己维护），保证与音频严格同步
    var currentIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(lrcLines, position) {
        if (lrcLines.isEmpty()) {
            currentIndex = 0
            return@LaunchedEffect
        }
        val idx = lrcLines.indexOfLast { it.time <= position }
        if (idx >= 0 && idx != currentIndex) currentIndex = idx
    }

    val listState = rememberLazyListState()
    // 当前行居中滚动。横屏歌词行数不多，直接按索引滚动即可
    LaunchedEffect(currentIndex) {
        if (currentIndex >= 0) {
            runCatching { listState.animateScrollToItem(currentIndex) }
        }
    }

    if (lrcLines.isEmpty()) {
        Column(
            modifier = modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "暂无歌词",
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(miuixDp(4.dp, 6.dp)),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        items(
            count = lrcLines.size
        ) { index ->
            val isCurrent = index == currentIndex
            val mainText = lrcLines[index].text
            if (mainText.isEmpty()) return@items

            val translationText = translations?.getOrNull(index)
                ?.takeIf { it != mainText }

            // 只有一个动画值（focus 0=背景态 1=当前态），透明度与缩放都由它推导
            val focus by animateFloatAsState(
                targetValue = if (isCurrent) 1f else 0f,
                animationSpec = tween(320, easing = EaseInOutCubic),
                label = "hLyricFocus"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusable()
                    .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .clickable {
                        lrcLines[index].time.let {
                            mediaController?.seekTo(it)
                            currentIndex = index
                        }
                    }
                    .padding(vertical = miuixDp(4.dp, 6.dp), horizontal = 4.dp)
                    .graphicsLayer {
                        alpha = 0.42f + 0.58f * focus
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = mainText,
                    // 当前行放大：15sp → 20sp。
                    // 注意不能写 `15.sp + 5.sp * focus` —— TextUnit 不支持这种乘加，
                    // 必须自己算数值再转 sp。
                    fontSize = (15f + 5f * focus).sp,
                    fontFamily = lyricFontFamily,
                    fontWeight = if (isCurrent) FontWeight.Bold else lyricFont.weight,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (translationText != null) {
                    Text(
                        text = translationText,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }
}
