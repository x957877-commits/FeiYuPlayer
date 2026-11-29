package com.rcmiku.music.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.navigation.NavHostController
import com.rcmiku.music.constants.progressThumbSpinKey
import com.rcmiku.music.constants.progressThumbStyleKey
import com.rcmiku.music.constants.progressTrackStyleKey
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import com.rcmiku.music.ui.components.progressbar.CustomProgressBar
import com.rcmiku.music.ui.components.progressbar.ProgressBarStyle
import com.rcmiku.music.ui.components.progressbar.ThumbStyle
import com.rcmiku.music.ui.components.progressbar.TrackStyle
import com.rcmiku.music.ui.components.progressbar.displayName
import com.rcmiku.music.utils.rememberPreference
import androidx.compose.foundation.focusable

/**
 * 「播放进度条」外观设置。
 *
 * 布局参考用户提供的设计：每个样式一张卡片，卡片内是缩略预览 + 名称，
 * 选中的卡片用主色描边 + 淡底色标出。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressBarStyleScreen(navController: NavHostController) {
    var trackName by rememberPreference(progressTrackStyleKey, "STANDARD")
    var thumbName by rememberPreference(progressThumbStyleKey, "DEFAULT")
    var spin by rememberPreference(progressThumbSpinKey, false)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("播放进度条") },
                navigationIcon = {
                    IconButton(
                        onClick = { navController.navigateUp() },
                        modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp, end = 16.dp, top = 16.dp,
                bottom = 16.dp + com.rcmiku.music.ui.components.LocalFloatingNavContentPadding.current
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionTitle("轨道样式", "选择播放进度条的绘制方式。")
            }
            items(trackStyleChunks.size) { rowIndex ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    trackStyleChunks[rowIndex].forEach { track ->
                        StyleCard(
                            selected = trackName == track.name,
                            label = track.displayName(),
                            modifier = Modifier.weight(1f),
                            onClick = { trackName = track.name }
                        ) {
                            CustomProgressBar(
                                value = 40f,
                                valueRange = 0f..100f,
                                enabled = false,
                                style = ProgressBarStyle(track = track, thumb = ThumbStyle.DEFAULT)
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(6.dp)) }
            item {
                SectionTitle("滑块样式", "选择拖动歌曲进度时的手柄形状。")
            }
            items(thumbStyleChunks.size) { rowIndex ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    thumbStyleChunks[rowIndex].forEach { thumb ->
                        StyleCard(
                            selected = thumbName == thumb.name,
                            label = thumb.displayName(),
                            modifier = Modifier.weight(1f),
                            onClick = { thumbName = thumb.name }
                        ) {
                            CustomProgressBar(
                                value = 50f,
                                valueRange = 0f..100f,
                                enabled = false,
                                style = ProgressBarStyle(
                                    track = TrackStyle.STANDARD,
                                    thumb = thumb
                                )
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(6.dp)) }
            item {
                // 「播放时旋转」：第一步只存开关值，等第二步做异形滑块时生效
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusable()
                        .tvRowHighlight(RoundedCornerShape(14.dp))
                        .clickable { spin = !spin }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("播放时旋转", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "播放过程中让滑块持续旋转（对圆形/方形等对称形状无明显效果）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = spin, onCheckedChange = { spin = it })
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column(Modifier.padding(top = 4.dp, bottom = 2.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun StyleCard(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    else MaterialTheme.colorScheme.surfaceContainerHigh
    Box(
        modifier = modifier
            .focusable()
            .tvRowHighlight(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .background(bg, RoundedCornerShape(16.dp))
            .let {
                if (selected) it else it
            }
            .padding(12.dp)
    ) {
        Column {
            content()
            Spacer(Modifier.height(10.dp))
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}

/** 轨道样式按每行 2 个分组。 */
private val trackStyleChunks: List<List<TrackStyle>> = listOf(
    listOf(TrackStyle.STANDARD, TrackStyle.ROUNDED),
    listOf(TrackStyle.THIN, TrackStyle.THICK),
    listOf(TrackStyle.GRADIENT),
)

/** 滑块样式按每行 2 个分组。 */
private val thumbStyleChunks: List<List<ThumbStyle>> = listOf(
    listOf(ThumbStyle.NONE, ThumbStyle.DEFAULT),
    listOf(ThumbStyle.CIRCLE, ThumbStyle.SQUARE),
    listOf(ThumbStyle.CAPSULE, ThumbStyle.DIAMOND),
)
