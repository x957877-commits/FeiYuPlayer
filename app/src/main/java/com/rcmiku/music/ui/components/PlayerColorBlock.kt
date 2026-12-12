package com.rcmiku.music.ui.components

import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.music.ui.components.progressbar.CustomProgressBar
import com.rcmiku.music.constants.miuixDp
import com.rcmiku.music.constants.MiuixCapsule
import android.os.Bundle
import androidx.activity.compose.BackHandler
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.music.ui.icons.AudioLines
import com.rcmiku.music.ui.icons.Down
import com.rcmiku.music.ui.components.DownloadQualityDialog
import com.rcmiku.music.ui.icons.Comment
import com.rcmiku.music.ui.navigation.CommentsNav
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
import com.rcmiku.music.utils.makeTimeString
import kotlinx.coroutines.flow.map

private val SPEED_STEPS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)

/**
 * 「大色块」播放页。
 *
 * 与 Material 3 版并列，供用户在设置中选择。背景为专辑封面模糊后的色块，
 * 前景保留原有播放能力：进度、上下首、播放/暂停、循环、随机、倍速、收藏、更多。
 */
@Composable
fun PlayerColorBlock(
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
    val speed = playerState?.playbackParameters?.speed ?: 1f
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
    // 横屏时高度只有 360~420dp，原来的 artSize 只按 compact 分 200/280 两档，
    // 封面就会把歌名、进度条、控件整排挤出屏幕（用户反馈的「糊我脸上」）。
    // 进度条外观（与其它播放页共用同一套设置）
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
    val compact = screenHeight < 700.dp
    val artSize = when {
        landscape -> (screenHeight * 0.40f).coerceIn(84.dp, 180.dp)
        compact -> 200.dp
        else -> 280.dp
    }

    Box(modifier = modifier.fillMaxSize()) {

        // ---------- 背景：封面模糊 ----------
        // 自己实现盒式模糊，Android 12 以下（Modifier.blur 无效）同样能出效果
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
            // 模糊图准备好之前先铺原图，避免闪白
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
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                        )
                    )
                )
        )

        // ---------- 前景 ----------
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = miuixDp(20.dp, 18.dp)),
            // ★ 同 MD3：横屏不能套 verticalScroll，
            //   否则 Column 高度无界、weight 失效 → 双栏被撑出屏幕。
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            // 顶栏
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundIconButton(
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    onClick = onBackPressed
                ) {
                    Icon(
                        imageVector = com.rcmiku.music.ui.icons.Down,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.now_playing),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.weight(1f))
                RoundIconButton(
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    onClick = onOpenLyric
                ) {
                    Icon(
                        imageVector = AudioLines,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Spacer(Modifier.width(8.dp))
                RoundIconButton(
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    onClick = onOpenQueue
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.List,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            if (landscape) {
                // ── 横屏：左右双栏 ──
                // 大色块页原本是一路纵向堆叠（封面→信息→进度→主控→功能栏），
                // 横屏高度只有 360~420dp，光靠缩小封面治标不治本：
                // 控件依然会溢出（用户截图里播放键被裁掉一半）。
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 左栏：封面 + 歌曲信息
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.height(8.dp))

                        // 封面
                        // 注意：圆角 clip 必须写在 imageModifier 链里 —— 共享元素动画期间封面会被画到
                        // 独立图层上，父级 Clip 不生效，否则会出现“先是正方形、随后才变圆角”的闪烁。
                        // MIUIX：HyperOS 的封面圆角更大
                        val coverShape = RoundedCornerShape(miuixDp(20.dp, 26.dp))
                        Box(
                            modifier = Modifier
                                .size(artSize)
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

                        Spacer(Modifier.height(if (compact) 12.dp else miuixDp(20.dp, 24.dp)))

                        // 歌曲信息 + 更多
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = (mediaMetadata.extras?.getString("originalTitle") ?: mediaMetadata.title?.toString()).orEmpty(),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = mediaMetadata.artist?.toString().orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            RoundIconButton(
                                container = MaterialTheme.colorScheme.secondaryContainer,
                                onClick = {
                                    if ((mediaId?.toLongOrNull() ?: 0L) > 0L) showDownloadDialog = true
                                }
                            ) {
                                Icon(
                                    imageVector = Down,
                                    contentDescription = "下载",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            RoundIconButton(
                                container = MaterialTheme.colorScheme.secondaryContainer,
                                onClick = {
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
                                }
                            ) {
                                Icon(
                                    imageVector = Comment,
                                    contentDescription = "评论",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            RoundIconButton(
                                container = MaterialTheme.colorScheme.secondaryContainer,
                                onClick = { showMoreSheet = true }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }

                        Spacer(Modifier.height(if (compact) 8.dp else miuixDp(16.dp, 20.dp)))

                    }

                    // 右栏：进度 + 主控 + 功能栏
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // 进度条 + 时间 / 音频信息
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = makeTimeString(sliderPosition ?: position),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = formatAudioInfo(playerState?.tracks),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = makeTimeString(duration),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.weight(1f))

                        // 主控制：上一首 / 播放 / 下一首
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PillButton(
                                container = MaterialTheme.colorScheme.secondaryContainer,
                                width = 96.dp,
                                height = 56.dp,
                                onClick = { mediaController?.seekToPrevious() }
                            ) {
                                Icon(
                                    imageVector = SkipPrevious,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            PillButton(
                                container = MaterialTheme.colorScheme.primary,
                                width = 120.dp,
                                height = 68.dp,
                                onClick = { if (isPlaying) mediaController?.pause() else mediaController?.play() }
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Pause else PlayArrow,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                            PillButton(
                                container = MaterialTheme.colorScheme.secondaryContainer,
                                width = 96.dp,
                                height = 56.dp,
                                onClick = { mediaController?.seekToNext() }
                            ) {
                                Icon(
                                    imageVector = SkipNext,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(if (compact) 12.dp else miuixDp(20.dp, 24.dp)))

                        // 底部功能栏：倍速 / 随机 / 循环 / 收藏
                        Surface(
                            shape = RoundedCornerShape(miuixDp(24.dp, 28.dp)),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // 倍速
                                Box(
                                    modifier = Modifier
                                        .clip(MiuixCapsule)
                                        .focusable()
                                        .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                        .clickable {
                                            val index = SPEED_STEPS.indexOfFirst { kotlin.math.abs(it - speed) < 0.01f }
                                            val next = SPEED_STEPS[(if (index < 0) 1 else index + 1) % SPEED_STEPS.size]
                                            mediaController?.setPlaybackSpeed(next)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = formatSpeed(speed),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }

                                // 随机
                                IconButton(onClick = {
                                    mediaController?.shuffleModeEnabled = !shuffleMode
                                },
                                    modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Shuffle,
                                        contentDescription = null,
                                        tint = if (shuffleMode) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }

                                // 循环
                                IconButton(onClick = {
                                    mediaController?.repeatMode = when (repeatMode) {
                                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                        else -> Player.REPEAT_MODE_OFF
                                    }
                                },
                                    modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                                ) {
                                    val repeatIcon = when (repeatMode) {
                                        Player.REPEAT_MODE_ONE -> RepeatOneOn
                                        Player.REPEAT_MODE_ALL -> RepeatOn
                                        else -> Repeat
                                    }
                                    Icon(
                                        imageVector = repeatIcon,
                                        contentDescription = null,
                                        tint = if (repeatMode == Player.REPEAT_MODE_OFF)
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        else MaterialTheme.colorScheme.primary
                                    )
                                }

                                // 收藏
                                IconButton(onClick = {
                                    mediaController?.sendCustomCommand(
                                        MediaSessionConstants.CommandToggleLike,
                                        Bundle.EMPTY
                                    )
                                },
                                    modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                                ) {
                                    Icon(
                                        imageVector = if (isFavorite) FavoriteFill else Favorite,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // ── 竖屏：保持原来的纵向排布 ──
            Spacer(Modifier.weight(1f))

            // 封面
            // 注意：圆角 clip 必须写在 imageModifier 链里 —— 共享元素动画期间封面会被画到
            // 独立图层上，父级 Clip 不生效，否则会出现“先是正方形、随后才变圆角”的闪烁。
            // MIUIX：HyperOS 的封面圆角更大
            val coverShape = RoundedCornerShape(miuixDp(20.dp, 26.dp))
            Box(
                modifier = Modifier
                    .size(artSize)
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

            Spacer(Modifier.height(if (compact) 12.dp else miuixDp(20.dp, 24.dp)))

            // 歌曲信息 + 更多
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = (mediaMetadata.extras?.getString("originalTitle") ?: mediaMetadata.title?.toString()).orEmpty(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = mediaMetadata.artist?.toString().orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                RoundIconButton(
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    onClick = {
                        if ((mediaId?.toLongOrNull() ?: 0L) > 0L) showDownloadDialog = true
                    }
                ) {
                    Icon(
                        imageVector = Down,
                        contentDescription = "下载",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Spacer(Modifier.width(8.dp))
                RoundIconButton(
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    onClick = {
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
                    }
                ) {
                    Icon(
                        imageVector = Comment,
                        contentDescription = "评论",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Spacer(Modifier.width(8.dp))
                RoundIconButton(
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    onClick = { showMoreSheet = true }
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            Spacer(Modifier.height(if (compact) 8.dp else miuixDp(16.dp, 20.dp)))

            // 进度条 + 时间 / 音频信息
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = makeTimeString(sliderPosition ?: position),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = formatAudioInfo(playerState?.tracks),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = makeTimeString(duration),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.weight(1f))

            // 主控制：上一首 / 播放 / 下一首
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PillButton(
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    width = 96.dp,
                    height = 56.dp,
                    onClick = { mediaController?.seekToPrevious() }
                ) {
                    Icon(
                        imageVector = SkipPrevious,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(30.dp)
                    )
                }
                PillButton(
                    container = MaterialTheme.colorScheme.primary,
                    width = 120.dp,
                    height = 68.dp,
                    onClick = { if (isPlaying) mediaController?.pause() else mediaController?.play() }
                ) {
                    Icon(
                        imageVector = if (isPlaying) Pause else PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(36.dp)
                    )
                }
                PillButton(
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    width = 96.dp,
                    height = 56.dp,
                    onClick = { mediaController?.seekToNext() }
                ) {
                    Icon(
                        imageVector = SkipNext,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Spacer(Modifier.height(if (compact) 12.dp else miuixDp(20.dp, 24.dp)))

            // 底部功能栏：倍速 / 随机 / 循环 / 收藏
            Surface(
                shape = RoundedCornerShape(miuixDp(24.dp, 28.dp)),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 倍速
                    Box(
                        modifier = Modifier
                            .clip(MiuixCapsule)
                            .focusable()
                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .clickable {
                                val index = SPEED_STEPS.indexOfFirst { kotlin.math.abs(it - speed) < 0.01f }
                                val next = SPEED_STEPS[(if (index < 0) 1 else index + 1) % SPEED_STEPS.size]
                                mediaController?.setPlaybackSpeed(next)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = formatSpeed(speed),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }

                    // 随机
                    IconButton(onClick = {
                        mediaController?.shuffleModeEnabled = !shuffleMode
                    },
                        modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                    ) {
                        Icon(
                            imageVector = Shuffle,
                            contentDescription = null,
                            tint = if (shuffleMode) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }

                    // 循环
                    IconButton(onClick = {
                        mediaController?.repeatMode = when (repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                    },
                        modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                    ) {
                        val repeatIcon = when (repeatMode) {
                            Player.REPEAT_MODE_ONE -> RepeatOneOn
                            Player.REPEAT_MODE_ALL -> RepeatOn
                            else -> Repeat
                        }
                        Icon(
                            imageVector = repeatIcon,
                            contentDescription = null,
                            tint = if (repeatMode == Player.REPEAT_MODE_OFF)
                                MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.primary
                        )
                    }

                    // 收藏
                    IconButton(onClick = {
                        mediaController?.sendCustomCommand(
                            MediaSessionConstants.CommandToggleLike,
                            Bundle.EMPTY
                        )
                    },
                        modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                    ) {
                        Icon(
                            imageVector = if (isFavorite) FavoriteFill else Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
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

@Composable
private fun RoundIconButton(
    container: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = container,
        modifier = Modifier
            .size(miuixDp(44.dp, 48.dp))
            .clip(CircleShape)
            .focusable()
            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun PillButton(
    container: Color,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        shape = MiuixCapsule,
        color = container,
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(MiuixCapsule)
            .focusable()
            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

private fun formatSpeed(speed: Float): String =
    if (kotlin.math.abs(speed - speed.toInt()) < 0.01f) "${speed.toInt()}x"
    else "${speed}x"

/**
 * 把**实际播放轨道**的信息拼成 "48.0 kHz · 320 kbps · MP3"。
 *
 * 注意：这是从 ExoPlayer 的 Tracks 读当前解码中的音频格式，
 * 反映的是「真正在放的文件」；不要拿歌曲元数据里的 maxbr 代替 ——
 * 那是「这首歌最高支持多少」，与实际播放的文件常常不一致
 * （用户实测：元数据 320k，实际是 flac）。
 */
internal fun formatAudioInfo(tracks: Tracks?): String {
    val format = tracks?.groups
        ?.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
        ?.let { group -> (0 until group.length).map { group.getTrackFormat(it) }.firstOrNull() }
        ?: return ""
    val parts = mutableListOf<String>()
    if (format.sampleRate > 0) {
        parts.add(String.format(java.util.Locale.US, "%.1f kHz", format.sampleRate / 1000f))
    }

    val codec = codecLabel(format.sampleMimeType, format.codecs)
    val isFlac = codec == "FLAC"

    // ── 码率 ──
    //   FLAC 是 VBR，ExoPlayer 给的 bitrate 恒为 -1，直接用会显示「-1 kbps」。
    //   这里按无损理论码率估算：采样率 × 位深 × 声道数。
    //   位深在 ExoPlayer 里拿不到，取 16bit（FLAC 最常见）——
    //   估算值只用于给用户一个量级参考，不参与音质判定。
    val kbps = when {
        format.bitrate > 0 -> format.bitrate / 1000
        isFlac && format.sampleRate > 0 -> {
            val ch = format.channelCount.coerceAtLeast(1)
            // 16bit FLAC 理论码率（实际因压缩会更低，这里只作量级参考）
            (format.sampleRate * 16 * ch / 1000)
        }
        else -> 0
    }
    if (kbps > 0) parts.add("$kbps kbps")

    // ── 编码 / 无损标注 ──
    //
    //   只要 ExoPlayer 解出来的容器是 FLAC，就说明**正在播放的音频流是无损的**
    //   （解码器不认识 mp3 数据当 flac 播）。所以容器判断就足够，标注「无损」。
    //   文件头探测（AudioFormatCache）用于解析阶段提前识别「假 flac」，
    //   那一步已经在解析日志里体现，播放页这里按容器判断即可。
    if (isFlac) {
        parts.add("FLAC 无损")
    } else {
        codec?.let { parts.add(it) }
    }
    return parts.joinToString(" · ")
}

private fun codecLabel(mimeType: String?, codecs: String?): String? {
    val mime = mimeType?.lowercase().orEmpty()
    val codec = codecs?.lowercase().orEmpty()
    return when {
        mime.contains("mpeg") || codec.contains("mp3") -> "MP3"
        mime.contains("mp4a") || codec.contains("aac") -> "AAC"
        mime.contains("flac") -> "FLAC"
        mime.contains("opus") -> "Opus"
        mime.contains("vorbis") -> "Vorbis"
        mime.contains("alac") -> "ALAC"
        mime.contains("pcm") -> "PCM"
        mime.isBlank() -> null
        else -> mime.substringAfter('/').uppercase()
    }
}
