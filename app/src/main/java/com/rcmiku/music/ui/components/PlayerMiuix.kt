package com.rcmiku.music.ui.components

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.ui.focus.onFocusChanged
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.music.ui.components.PlayerActionBar
import com.rcmiku.music.ui.components.PlayerControlsRow
import com.rcmiku.music.ui.components.SideButtonStyle
import com.rcmiku.music.ui.components.SkipIconStyle
import com.rcmiku.music.ui.components.progressbar.CustomProgressBar
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.music.ui.icons.Comment
import com.rcmiku.music.ui.icons.Down
import com.rcmiku.music.ui.icons.Favorite
import com.rcmiku.music.ui.icons.FavoriteFill
import com.rcmiku.music.ui.icons.Pause
import com.rcmiku.music.ui.icons.PlayArrow
import com.rcmiku.music.ui.icons.Repeat
import com.rcmiku.music.ui.icons.RepeatOneOn
import com.rcmiku.music.ui.icons.RepeatOn
import com.rcmiku.music.ui.icons.Shuffle
import com.rcmiku.music.ui.icons.SkipNext
import com.rcmiku.music.ui.icons.SkipPrevious
import com.rcmiku.music.ui.navigation.CommentsNav
import com.rcmiku.music.utils.makeTimeString
import kotlinx.coroutines.flow.map

/**
 * 「MIUIX」播放页 —— HyperOS 音乐风格。
 *
 * 与 Material 3 版 / 大色块版并列，供用户在设置中选择。
 * 排版特征（区别于另外两个样式）：
 *   · 背景不是重模糊封面，而是封面主色（莫奈取色）向页面底色渐隐的浅色渐变
 *   · 大圆角封面（28dp）+ 软阴影，居中；标题/艺人居中排布
 *   · 细进度轨 + 12dp 小圆钮，时间分居两端
 *   · 主控一排五个：随机 | 上一首 | 72dp 实心主色圆钮 | 下一首 | 循环
 *   · 底部一排灰色功能图标：喜欢 / 下载 / 评论 / 播放队列
 *   · 顶栏全部用裸图标（无圆形底衬），保持 HyperOS 的干净观感
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PlayerMiuix(
    mediaMetadata: MediaMetadata,
    position: Long,
    duration: Long,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier,
    onBackPressed: () -> Unit = {},
    onOpenLyric: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onPositionUpdate: (Long) -> Unit = {},
    navController: NavHostController,
) {
    BackHandler { onBackPressed() }

    var showDownloadDialog by remember { mutableStateOf(false) }
    if (showDownloadDialog) {
        DownloadQualityDialog(
            songId = LocalPlayerState.current?.player?.currentMediaItem?.mediaId?.toLongOrNull() ?: 0L,
            title = (mediaMetadata.extras?.getString("originalTitle") ?: mediaMetadata.title?.toString()).orEmpty(),
            artist = mediaMetadata.artist?.toString().orEmpty(),
            coverUrl = mediaMetadata.artworkUri?.toString(),
            onDismiss = { showDownloadDialog = false }
        )
    }

    val playerState = LocalPlayerState.current
    val mediaController = LocalPlayerController.current.controller
    val context = LocalContext.current.applicationContext

    val isPlaying = playerState?.isPlaying == true
    val repeatMode = playerState?.repeatMode ?: Player.REPEAT_MODE_OFF
    val shuffleMode = playerState?.shuffleModeEnabled == true
    val mediaId = playerState?.currentMediaItem?.mediaId
    val songIds by context.favoriteSongIdsDatastore.data.map { it.songIdsList }
        .collectAsState(emptyList())
    val isFavorite = mediaId?.toLongOrNull()?.let { it in songIds } == true

    var sliderPosition by rememberSaveable { mutableStateOf<Long?>(null) }
    var showMoreSheet by rememberSaveable { mutableStateOf(false) }

    // 音源歌曲可能没有 song extras，显式置空避免沿用上一首信息
    var currentSongJson by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(mediaId) {
        currentSongJson = playerState?.currentMediaItem?.mediaMetadata?.extras?.getString("song")
    }
    val currentSong = currentSongJson?.let {
        runCatching { com.rcmiku.ncmapi.utils.json.decodeFromString(com.rcmiku.ncmapi.model.Song.serializer(), it) }.getOrNull()
    }

    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    // 横屏判定：宽 > 高。
    // 横屏时可用高度常常只有 360~420dp，若仍按「屏宽」算封面，
    // 封面会比屏幕还高 → 歌曲信息与控件被挤出画面（这就是横屏显示异常的原因）。
    // 进度条外观（与 MD3 播放页共用同一套设置）
    val trackStyleName by rememberPreference(com.rcmiku.music.constants.progressTrackStyleKey, "STANDARD")
    val thumbStyleName by rememberPreference(com.rcmiku.music.constants.progressThumbStyleKey, "DEFAULT")
    val thumbSpin by rememberPreference(com.rcmiku.music.constants.progressThumbSpinKey, false)
    val progressBarStyle = androidx.compose.runtime.remember(trackStyleName, thumbStyleName, thumbSpin) {
        com.rcmiku.music.ui.components.progressbar.ProgressBarStyle(
            track = runCatching {
                com.rcmiku.music.ui.components.progressbar.TrackStyle.valueOf(trackStyleName)
            }.getOrDefault(com.rcmiku.music.ui.components.progressbar.TrackStyle.STANDARD),
            thumb = runCatching {
                com.rcmiku.music.ui.components.progressbar.ThumbStyle.valueOf(thumbStyleName)
            }.getOrDefault(com.rcmiku.music.ui.components.progressbar.ThumbStyle.DEFAULT),
            spinWhilePlaying = thumbSpin,
        )
    }
    val landscape = screenWidth > screenHeight
    // 电视盒子 GPU 很弱：大面积阴影（20dp 封面阴影要为整张图做模糊层）
    // 是实打实的掉帧来源，电视模式下直接不画。
    val tvMode = com.rcmiku.music.ui.adaptive.LocalIsTvMode.current
    val compact = screenHeight < 700.dp || landscape
    val artSize = if (landscape) {
        // 横屏：封面受高度约束，取屏高的 38%（留出信息与控件的位置）
        (screenHeight * 0.38f).coerceIn(96.dp, 200.dp)
    } else {
        (if (compact) screenWidth - 120.dp else screenWidth - 96.dp)
            .coerceAtMost(if (compact) 230.dp else 300.dp)
            .coerceAtLeast(140.dp)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            // 封面主色（莫奈取色已写入 colorScheme.primary）从顶部渐隐到页面底色，
            // 比「大色块」的整屏模糊轻得多 —— HyperOS 音乐的干净观感
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                        MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                // 横屏时左右留白收窄，把宽度让给内容
                .padding(horizontal = if (landscape) 16.dp else 24.dp)
                // 横屏兜底可滚动：极端矮的横屏（如平板分屏）也能摸到全部控件
                .then(if (landscape) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            // 顶栏：裸图标，无圆形底衬
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                                            onClick = onBackPressed,
                                            modifier = Modifier.tvFocusOutline(CircleShape)
                                        ) {
                    Icon(
                        imageVector = Down,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                                            onClick = { showMoreSheet = true },
                                            modifier = Modifier.tvFocusOutline(CircleShape)
                                        ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (landscape) Spacer(Modifier.height(4.dp)) else Spacer(Modifier.weight(1f))

            if (landscape) {
                // ── 横屏：左右双栏 ──
                // 目标是「左播放、右信息」的横屏形态（与歌词页横屏观感一致）。
                // 竖屏那套「上下堆叠 + weight 撑开」在横屏行不通：
                // 高度只剩 360~420dp，堆叠必然把控件挤出屏幕。
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 左栏：封面 + 歌曲信息
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                                    // 封面：28dp 大圆角 + 软阴影。
                                    // 圆角 clip 必须写在 imageModifier 链里 —— 共享元素动画期间封面会被画到
                                    // 独立图层上，父级 Clip 不生效。
                                    // 与迷你条及其它播放页统一 24dp（共享元素转场要求形状一致）
                                    val coverShape = RoundedCornerShape(24.dp)
                                    Box(
                                        modifier = Modifier
                                            .size(artSize)
                                            .then(if (tvMode) Modifier else Modifier.shadow(20.dp, coverShape, clip = false))
                                            .clip(coverShape)
                                            .focusable()
                                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                            .clickable { onOpenLyric() }
                                    ) {
                                        AsyncImage(
                                            model = mediaMetadata.artworkUri,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = imageModifier
                                                .fillMaxSize()
                                                .graphicsLayer(shape = coverShape, clip = true)
                                        )
                                    }

                                    Spacer(Modifier.height(if (compact) 16.dp else 26.dp))

                                    // 歌曲信息：居中
                                    Text(
                                        text = (mediaMetadata.extras?.getString("originalTitle") ?: mediaMetadata.title?.toString()).orEmpty(),
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = mediaMetadata.artist?.toString().orEmpty(),
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )


                    }

                    Spacer(Modifier.width(if (compact) 16.dp else 28.dp))

                    // 右栏：滚动歌词（上）+ 进度与控件（下）
                    //
                    // 为什么歌词占大头、控件压到底部：
                    //   横屏下用户最想看的是「这首歌唱到哪了」，
                    //   而播放控件是低频操作 —— 把控件压成底部一条，
                    //   歌词能拿到完整的高度用来滚动。
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                                    // ── 滚动歌词（占右栏主要空间）──
                                    HorizontalLyricPane(
                                        position = position,
                                        mediaId = mediaId,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                    )

                                    // ── 底部控制区 ──
                                    // 细进度轨 + 小圆钮
                                    CustomProgressBar(
                                        value = (sliderPosition ?: position).toFloat(),
                                        valueRange = 0f..(duration.toFloat().coerceAtLeast(1f)),
                                        enabled = duration > 0,
                                        isPlaying = isPlaying,
                                        style = progressBarStyle,
                                        onValueChange = { sliderPosition = it.toLong() },
                                        onValueChangeFinished = {
                                            sliderPosition?.let {
                                                mediaController?.seekTo(it)
                                                onPositionUpdate(it)
                                            }
                                            sliderPosition = null
                                        }
                                    )
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = makeTimeString(sliderPosition ?: position),
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.weight(1f))
                                        Text(
                                            text = makeTimeString(duration),
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Spacer(Modifier.height(if (compact) 6.dp else 14.dp))

                                    // 主控一排五个：随机 | 上一首 | 播放 | 下一首 | 循环
                                    // 已抽出为共享组件（三个播放页共用同一份逻辑，外观由参数保持差异）
                                    PlayerControlsRow(
                                        player = mediaController,
                                        isPlaying = isPlaying,
                                        shuffleEnabled = shuffleMode,
                                        repeatMode = repeatMode,
                                        mainButtonSize = 72.dp,
                                        landscape = landscape,
                                        sideButtonStyle = SideButtonStyle.PLAIN,
                                        skipIconStyle = SkipIconStyle.OUTLINE,
                                    )

                                    Spacer(Modifier.height(if (compact) 8.dp else 18.dp))

                                    // 底部功能栏：喜欢 / 下载 / 评论 / 播放队列（共享组件）
                                    PlayerActionBar(
                                        player = mediaController,
                                        isLiked = isFavorite,
                                        onOpenComments = {
                                            val commentSongId = mediaId?.toLongOrNull()
                                            if (commentSongId != null && commentSongId > 0L) {
                                                navController.navigate(
                                                    CommentsNav(
                                                        songId = commentSongId,
                                                        songName = (mediaMetadata.extras?.getString("originalTitle") ?: mediaMetadata.title?.toString()).orEmpty(),
                                                        artist = mediaMetadata.artist?.toString().orEmpty(),
                                                        coverUrl = mediaMetadata.artworkUri?.toString().orEmpty()
                                                    )
                                                )
                                            }
                                        },
                                        onOpenQueue = onOpenQueue,
                                        onDownload = {
                                            val downloadSongId = mediaId?.toLongOrNull()
                                            if (downloadSongId != null && downloadSongId > 0L) {
                                                showDownloadDialog = true
                                            }
                                        },
                                        iconSize = 26.dp,
                                        sideButtonStyle = SideButtonStyle.PLAIN,
                                    )

                    }
                }
            } else {
                // ── 竖屏：保持原来的纵向排布 ──
                            // 封面：28dp 大圆角 + 软阴影。
                            // 圆角 clip 必须写在 imageModifier 链里 —— 共享元素动画期间封面会被画到
                            // 独立图层上，父级 Clip 不生效。
                            // 与迷你条及其它播放页统一 24dp（共享元素转场要求形状一致）
                                    val coverShape = RoundedCornerShape(24.dp)
                            Box(
                                modifier = Modifier
                                    .size(artSize)
                                    .then(if (tvMode) Modifier else Modifier.shadow(20.dp, coverShape, clip = false))
                                    .clip(coverShape)
                                    .focusable()
                                    .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                    .clickable { onOpenLyric() }
                            ) {
                                AsyncImage(
                                    model = mediaMetadata.artworkUri,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = imageModifier
                                        .fillMaxSize()
                                        .graphicsLayer(shape = coverShape, clip = true)
                                )
                            }

                            Spacer(Modifier.height(if (compact) 16.dp else 26.dp))

                            // 歌曲信息：居中
                            Text(
                                text = (mediaMetadata.extras?.getString("originalTitle") ?: mediaMetadata.title?.toString()).orEmpty(),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = mediaMetadata.artist?.toString().orEmpty(),
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )



            Spacer(Modifier.weight(1f))

                            // 细进度轨 + 小圆钮
                            CustomProgressBar(
                            value = (sliderPosition ?: position).toFloat(),
                            valueRange = 0f..(duration.toFloat().coerceAtLeast(1f)),
                            enabled = duration > 0,
                            isPlaying = isPlaying,
                            style = progressBarStyle,
                            onValueChange = { sliderPosition = it.toLong() },
                            onValueChangeFinished = {
                                sliderPosition?.let {
                                    mediaController?.seekTo(it)
                                    onPositionUpdate(it)
                                }
                                sliderPosition = null
                            }
                        )
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = makeTimeString(sliderPosition ?: position),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.weight(1f))
                                Text(
                                    text = makeTimeString(duration),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(Modifier.height(if (compact) 6.dp else 14.dp))

                            // 主控一排五个：随机 | 上一首 | 播放 | 下一首 | 循环
                            // 共享组件（与横屏布局同一份逻辑）
                            PlayerControlsRow(
                                player = mediaController,
                                isPlaying = isPlaying,
                                shuffleEnabled = shuffleMode,
                                repeatMode = repeatMode,
                                mainButtonSize = 72.dp,
                                landscape = landscape,
                                sideButtonStyle = SideButtonStyle.PLAIN,
                                skipIconStyle = SkipIconStyle.OUTLINE,
                            )

                            Spacer(Modifier.height(if (compact) 8.dp else 18.dp))

                            // 底部功能栏：喜欢 / 下载 / 评论 / 播放队列（共享组件）
                            PlayerActionBar(
                                player = mediaController,
                                isLiked = isFavorite,
                                onOpenComments = {
                                    val commentSongId = mediaId?.toLongOrNull()
                                    if (commentSongId != null && commentSongId > 0L) {
                                        navController.navigate(
                                            CommentsNav(
                                                songId = commentSongId,
                                                songName = (mediaMetadata.extras?.getString("originalTitle") ?: mediaMetadata.title?.toString()).orEmpty(),
                                                artist = mediaMetadata.artist?.toString().orEmpty(),
                                                coverUrl = mediaMetadata.artworkUri?.toString().orEmpty()
                                            )
                                        )
                                    }
                                },
                                onOpenQueue = onOpenQueue,
                                onDownload = {
                                    val downloadSongId = mediaId?.toLongOrNull()
                                    if (downloadSongId != null && downloadSongId > 0L) {
                                        showDownloadDialog = true
                                    }
                                },
                                iconSize = 26.dp,
                                sideButtonStyle = SideButtonStyle.PLAIN,
                            )

            }
        }
    }

    PlayerMenuBottomSheet(
        currentSong = currentSong,
        onDismiss = { showMoreSheet = false },
        openBottomSheet = showMoreSheet,
        navController = navController
    )
}
