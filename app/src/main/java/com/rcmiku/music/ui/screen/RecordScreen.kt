package com.rcmiku.music.ui.screen

import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabIndicatorScope
import androidx.compose.material3.TabPosition
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.constants.miuixDp
import com.rcmiku.music.constants.ListThumbnailSize
import com.rcmiku.music.constants.ThumbnailCornerRadius
import com.rcmiku.music.constants.showSourcePlayRecordKey
import com.rcmiku.music.data.ListenHistoryStore
import com.rcmiku.music.data.ListenStat
import com.rcmiku.music.extensions.playMediaAtId
import com.rcmiku.music.extensions.playSongFromStat
import com.rcmiku.music.extensions.setPlaylist
import com.rcmiku.music.ui.components.ItemThumbnail
import com.rcmiku.music.ui.components.ListItem
import com.rcmiku.music.ui.components.SongListItem
import com.rcmiku.music.ui.icons.Vip
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.music.viewModel.RecordScreenViewModel
import com.rcmiku.ncmapi.api.account.SongRecordType
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(
    navController: NavHostController,
    recordScreenViewModel: RecordScreenViewModel = hiltViewModel()
) {

    var state by remember { mutableIntStateOf(0) }
    val titles = listOf(stringResource(R.string.week_record), stringResource(R.string.all_record))
    val songRecord by recordScreenViewModel.songRecord.collectAsState()
    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current
    val isPlaying = playerState?.isPlaying == true
    val currentMediaId = playerState?.currentMediaItem?.mediaId?.toLongOrNull()

    val context = LocalContext.current
    // 「显示音源播放」：把本机音源播放的次数合并进排行（云端排行拿不到这些记录）
    var showSourcePlayRecord by rememberPreference(showSourcePlayRecordKey, true)
    val localStats by ListenHistoryStore
        .observeStats(context, includeSourceOnly = showSourcePlayRecord)
        .collectAsState(initial = emptyList())
    val localStatsByMediaId = remember(localStats) {
        localStats.filter { it.mediaId.toLongOrNull() != null }.associateBy { it.mediaId.toLong() }
    }
    // 「最近一周」用 weekData，「所有时间」用 allData。
    // 之前两个标签都渲染 weekData，切到「所有时间」时该字段为空 → 表现为空白。
    val recordList = if (state == 0) songRecord?.weekData else songRecord?.allData
    // 只有音源播放记录、云端排行里没有的歌曲：单独列在下方，避免被 cloud 列表漏掉。
    val localOnlyStats = remember(localStats, recordList, showSourcePlayRecord) {
        if (!showSourcePlayRecord) emptyList()
        else {
            val cloudIds = recordList.orEmpty().map { it.song.id }.toSet()
            localStats.filter { stat ->
                val id = stat.mediaId.toLongOrNull()
                id == null || id !in cloudIds
            }
        }
    }

    LaunchedEffect(state) {
        recordScreenViewModel.updateSongRecordType(if (state == 0) SongRecordType.WEEK else SongRecordType.ALL)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.record))
                },
                navigationIcon = {
                    IconButton(onClick = {
                        navController.navigateUp()
                    },
                        modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(// 叠加悬浮控件让位：否则滚到底时最后一项会被迷你播放条永久遮挡
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + com.rcmiku.music.ui.components.LocalFloatingNavContentPadding.current
            )) {
            item {
                Column {
                    SecondaryTabRow(
                        selectedTabIndex = state,
                        indicator = { FancyAnimatedIndicatorWithModifier(state) }
                    ) {
                        titles.forEachIndexed { index, title ->
                            Tab(
                                selected = state == index,
                                onClick = { state = index },
                                text = { Text(title) })
                        }
                    }
                    // 「显示音源播放」：音源播放的次数只存在于本机记录，
                    // 云端排行永远不会包含它们——VIP 歌曲尤其如此。
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = miuixDp(12.dp, 16.dp), vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("显示音源播放", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (localStats.isEmpty()) {
                                    "把本机用音源播放的次数合并进排行"
                                } else {
                                    "本机已记录 ${localStats.size} 首音源播放的歌曲"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = showSourcePlayRecord, onCheckedChange = { showSourcePlayRecord = it })
                    }
                }
            }
            // 「最近一周」用 weekData，「所有时间」用 allData（已在组合作用域解析）。
            recordList?.let { data ->
                itemsIndexed(data) { index, item ->
                    val local = localStatsByMediaId[item.song.id]
                    // 云端次数只含网易云官方播放；音源播放的次数在本机，合并显示避免重复计算。
                    val officialCount = item.playCount
                    val mergedCount = officialCount + (local?.sourceCount ?: 0)
                    SongListItem(
                        song = item.song,
                        isPlaying = isPlaying,
                        isActive = currentMediaId == item.song.id,
                        songIndex = index + 1,
                        modifier = Modifier.clickable {
                            mediaController?.setPlaylist(data.map { it.song })
                            mediaController?.playMediaAtId(item.song.id)
                        },
                        trailingContent = {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = stringResource(R.string.play_count, mergedCount),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (local != null && local.sourceCount > 0) {
                                    Text(
                                        text = "音源 ${local.sourceCount} 次",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                        }
                    )
                }
            }
            // 只有音源播放记录的歌曲：云端排行里根本没有它们（没 VIP 时尤其常见），
            // 单独列在下方，同样套用排行样式。
            if (localOnlyStats.isNotEmpty()) {
                item {
                    Text(
                        "仅音源播放（云端排行没有）",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = miuixDp(12.dp, 16.dp), vertical = 10.dp)
                    )
                }
                itemsIndexed(localOnlyStats) { index, stat ->
                    LocalListenStatRow(
                        stat = stat,
                        index = index + 1,
                        onClick = { playSongFromStat(mediaController, stat) }
                    )
                }
            }
        }
    }
}

/** 仅有本机音源播放记录的歌曲行：套用与云端排行一致的样式（序号 + 封面 + 次数）。 */
@Composable
private fun LocalListenStatRow(
    stat: ListenStat,
    index: Int,
    onClick: () -> Unit
) {
    ListItem(
        title = "$index. " + stat.title.ifBlank { "未知歌曲" },
        subtitle = stat.artist.ifBlank { "未知歌手" },
        badges = {
            if (stat.vip) {
                Icon(
                    imageVector = Vip,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp).padding(end = 2.dp)
                )
            }
        },
        thumbnailContent = {
            ItemThumbnail(
                thumbnailUrl = stat.artworkUri,
                cacheKey = stat.artworkUri,
                isActive = false,
                isPlaying = false,
                shape = RoundedCornerShape(ThumbnailCornerRadius),
                modifier = Modifier.size(ListThumbnailSize)
            )
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${stat.count}次",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "音源",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
        },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
fun FancyIndicator(color: Color, modifier: Modifier = Modifier) {    Box(
        modifier
            .padding(5.dp)
            .fillMaxSize()
            .border(BorderStroke(2.dp, color), RoundedCornerShape(5.dp))
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabIndicatorScope.FancyAnimatedIndicatorWithModifier(index: Int) {
    val colors =
        listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.tertiary,
        )
    var startAnimatable by remember { mutableStateOf<Animatable<Dp, AnimationVector1D>?>(null) }
    var endAnimatable by remember { mutableStateOf<Animatable<Dp, AnimationVector1D>?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val indicatorColor: Color by animateColorAsState(colors[index % colors.size], label = "")

    Box(
        Modifier
            .tabIndicatorLayout { measurable: Measurable,
                                  constraints: Constraints,
                                  tabPositions: List<TabPosition> ->
                val newStart = tabPositions[index].left
                val newEnd = tabPositions[index].right
                val startAnim =
                    startAnimatable
                        ?: Animatable(newStart, Dp.VectorConverter).also { startAnimatable = it }

                val endAnim =
                    endAnimatable
                        ?: Animatable(newEnd, Dp.VectorConverter).also { endAnimatable = it }

                if (endAnim.targetValue != newEnd) {
                    coroutineScope.launch {
                        endAnim.animateTo(
                            newEnd,
                            animationSpec =
                                if (endAnim.targetValue < newEnd) {
                                    spring(dampingRatio = 1f, stiffness = 1000f)
                                } else {
                                    spring(dampingRatio = 1f, stiffness = 50f)
                                }
                        )
                    }
                }

                if (startAnim.targetValue != newStart) {
                    coroutineScope.launch {
                        startAnim.animateTo(
                            newStart,
                            animationSpec =
                                if (startAnim.targetValue < newStart) {
                                    spring(dampingRatio = 1f, stiffness = 50f)
                                } else {
                                    spring(dampingRatio = 1f, stiffness = 1000f)
                                }
                        )
                    }
                }

                val indicatorEnd = endAnim.value.roundToPx()
                val indicatorStart = startAnim.value.roundToPx()

                val placeable =
                    measurable.measure(
                        constraints.copy(
                            maxWidth = indicatorEnd - indicatorStart,
                            minWidth = indicatorEnd - indicatorStart,
                        )
                    )
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(indicatorStart, 0)
                }
            }
            .padding(5.dp)
            .fillMaxSize()
            .drawWithContent {
                drawRoundRect(
                    color = indicatorColor,
                    cornerRadius = CornerRadius(5.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
    )
}
