package com.rcmiku.music.ui.components

import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.music.ui.components.PlayerControlsRow
import com.rcmiku.music.ui.components.SideButtonStyle
import com.rcmiku.music.ui.components.SkipIconStyle
import com.rcmiku.music.ui.components.progressbar.CustomProgressBar
import com.rcmiku.music.ui.theme.LocalIsMiuix
import com.rcmiku.music.constants.miuixDp
import android.os.Bundle
import androidx.activity.compose.BackHandler
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.music.ui.icons.Down
import com.rcmiku.music.ui.components.DownloadQualityDialog
import com.rcmiku.music.ui.icons.Comment
import com.rcmiku.music.ui.navigation.CommentsNav
import com.rcmiku.music.ui.icons.Album
import com.rcmiku.music.ui.icons.Artist
import com.rcmiku.music.ui.icons.ChevronDown
import com.rcmiku.music.ui.icons.Favorite
import com.rcmiku.music.ui.icons.FavoriteFill
import com.rcmiku.music.ui.icons.PauseFill
import com.rcmiku.music.ui.icons.Repeat
import com.rcmiku.music.ui.icons.RepeatOne
import com.rcmiku.music.ui.icons.Shuffle
import com.rcmiku.music.ui.icons.SkipNextFill
import com.rcmiku.music.ui.icons.SkipPreviousFill
import com.rcmiku.music.ui.navigation.AlbumNav
import com.rcmiku.music.ui.navigation.ArtistNav
import com.rcmiku.music.utils.getItemShape
import com.rcmiku.music.utils.makeTimeString
import com.rcmiku.ncmapi.model.Artist
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.model.SongAlbum
import com.rcmiku.ncmapi.utils.json
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Player(
    mediaMetadata: MediaMetadata,
    position: Long,
    duration: Long,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier,
    onBackPressed: () -> Unit = {},
    onClick: () -> Unit = {},
    onContainerClick: () -> Unit = {},
    onPositionUpdate: (Long) -> Unit,
    navController: NavHostController
) {

    var showDownloadDialog by remember { mutableStateOf(false) }

    BackHandler {
        onBackPressed()
    }

    if (showDownloadDialog) {
        DownloadQualityDialog(
            songId = LocalPlayerState.current?.player?.currentMediaItem?.mediaId?.toLongOrNull() ?: 0L,
            title = (mediaMetadata.extras?.getString("originalTitle") ?: mediaMetadata.title?.toString()).orEmpty(),
            artist = mediaMetadata.artist?.toString().orEmpty(),
            coverUrl = mediaMetadata.artworkUri?.toString(),
            onDismiss = { showDownloadDialog = false }
        )
    }

    var sliderPosition by rememberSaveable {
        mutableStateOf<Long?>(null)
    }

    val playerState = LocalPlayerState.current
    val mediaController = LocalPlayerController.current.controller
    val isPlaying = playerState?.isPlaying == true
    val repeatMode = playerState?.repeatMode ?: 0
    val repeatIcon = when (repeatMode) {
        0 -> Repeat
        1 -> RepeatOne
        else -> Repeat
    }
    val context = LocalContext.current.applicationContext
    val mediaId = playerState?.currentMediaItem?.mediaId
    val songIds by context.favoriteSongIdsDatastore.data.map { it.songIdsList }
        .collectAsState(emptyList())
    var currentSong by remember { mutableStateOf<Song?>(null) }
    var openBottomSheet by rememberSaveable { mutableStateOf(false) }
    var openPlayerBottomSheet by rememberSaveable { mutableStateOf(false) }
    val shuffleMode = playerState?.shuffleModeEnabled == true

    LaunchedEffect(mediaId) {
        // 音源歌曲可能没有 song extras，这里要显式清空，避免沿用上一首的信息
        val songJson = playerState?.currentMediaItem?.mediaMetadata?.extras?.getString("song")
        currentSong = songJson?.let { runCatching { json.decodeFromString(Song.serializer(), it) }.getOrNull() }
    }

    val screenHeight = LocalConfiguration.current.screenHeightDp
    val screenWidth = LocalConfiguration.current.screenWidthDp
    // 横屏判定：宽 > 高。
    // 横屏时高度只有 360~420dp，而封面用的是 aspectRatio(1f) + fillMaxWidth ——
    // 封面高度会等于屏幕宽度，直接把下方内容挤出屏幕（这就是「糊我脸上」的原因）。
    // 进度条外观：从设置读取（轨道/滑块样式）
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
    // 横屏下封面改由高度约束。
    //
    // 原来的上限是 210dp —— 手机横屏够用，但在电视（屏高 ~500dp）上
    // 440 * 0.44 = 218 会被**截断到 210**，封面显得很小、左半屏大片空。
    // 这里按是否有大屏/电视环境放宽上限到 320dp，手机横屏仍然取 44% 不变。
    val artMaxHeight = (
        if (screenHeight >= 600) screenHeight * 0.55f else screenHeight * 0.44f
        ).coerceIn(96f, if (screenHeight >= 600) 320f else 210f).dp

    // 电视（D-pad）模式下**不能**给整页挂 clickable：
    //   它会把整棵树包成一个可点击分区，方向键焦点进不到里面的按钮，
    //   表现就是「换成 MD3 样式后焦点直接消失」。
    //   手机/平板上保留它（点空白处收起播放页的交互）。
    val tvMode = com.rcmiku.music.ui.adaptive.LocalIsTvMode.current
    Surface(
        modifier = modifier
            .then(
                if (tvMode) Modifier else Modifier.clickable { onContainerClick() }
            )
            .fillMaxSize(),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                // ★ 必须 fillMaxSize：原实现只加了 statusBars/navigationBars 的 padding，
                //   没有撑满 — Column 于是按内容尺寸收缩在左上角，
                //   在电视 16:9 上整屏内容挤到左边、右边和下方大片空白（用户实测截图）。
                //   这是「播放页在电视上布局错乱」的直接原因。
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            // ★ 横屏**不能**套 verticalScroll：
            //   它会让 Column 的高度约束变成无限、weight(1f) 失效，
            //   双栏会被撑到屏幕外（「挤出去外面」就是这个原因）。
            verticalArrangement = if (screenHeight.dp < 700.dp) Arrangement.spacedBy(8.dp) else Arrangement.spacedBy(
                24.dp
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackPressed, modifier = Modifier.tvFocusOutline(CircleShape)) {
                    Icon(
                        imageVector = ChevronDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

                // ── 横屏：左右双栏 ──
                // 竖屏那套「封面在上、内容在下」在横屏必然溢出：
                // 高度只有 360~420dp，封面 + 信息 + 进度 + 两排控件根本放不下。
                if (landscape) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 左栏：封面（受高度约束，已在上面算好 artMaxHeight）
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            // 横屏：封面按高度定尺寸（正方形），不再随屏幕宽度铺满
                                            .then(if (landscape) Modifier.size(artMaxHeight) else Modifier.fillMaxWidth())
                                            // MIUIX：HyperOS 的播放页封面更满（左右 20dp），Material 3 是 24dp
                                            .then(if (landscape) Modifier else Modifier.padding(horizontal = miuixDp(24.dp, 20.dp)))
                                            .then(if (landscape) Modifier else Modifier.aspectRatio(1f))
                                            // ★ 封面圆角必须与迷你条、其它播放页**完全一致**（24dp）：
                                            //   共享元素转场时圆角会插值，16/22/24/28 混用会
                                            //   表现为「封面先被裁成圆形再变方形」（用户实测）。
                                            .clip(RoundedCornerShape(24.dp))
                                            .focusable()
                                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                            .focusable()
                                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                            .clickable { onClick() }
                                    ) {
                                        AsyncImage(
                                            model = mediaMetadata.artworkUri,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            // 用 graphicsLayer 裁剪：共享元素动画期间封面会被画到独立图层上，
                                            // 单纯 clip 有时不生效，会出现“先是方形、随后才变圆角”的闪烁
                                            modifier = imageModifier
                                                .graphicsLayer(shape = MaterialTheme.shapes.small, clip = true)
                                                .then(if (landscape) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                                        )
                                    }
                    }

                    // 右栏：歌曲信息 + 进度 + 控件
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(6f)
                                            .fillMaxWidth(),
                                        verticalArrangement = if (screenHeight.dp < 700.dp) Arrangement.spacedBy(0.dp) else Arrangement.spacedBy(
                                            24.dp
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .padding(horizontal = miuixDp(24.dp, 20.dp)),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    (mediaMetadata.extras?.getString("originalTitle") ?: mediaMetadata.title?.toString())?.let {
                                                        Text(
                                                            text = it.toString(),
                                                            maxLines = 1,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier
                                                                .basicMarquee(iterations = 1)
                                                                .focusable()
                                                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                                                .focusable()
                                                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                                                .clickable { openBottomSheet = true }
                                                        )
                                                    }
                                                    mediaMetadata.artist?.let {
                                                        Text(
                                                            text = it.toString(),
                                                            maxLines = 1,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = MaterialTheme.colorScheme.secondary,
                                                            modifier = Modifier
                                                                .basicMarquee(iterations = 1)
                                                                .focusable()
                                                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                                                .focusable()
                                                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                                                .clickable { openBottomSheet = true }
                                                        )
                                                    }
                                                }
                                                FilledIconButton(onClick = {
                                                    val downloadSongId = mediaId?.toLongOrNull()
                                                    if (downloadSongId != null && downloadSongId > 0L) {
                                                        showDownloadDialog = true
                                                    }
                                                }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) {
                                                    Icon(imageVector = Down, contentDescription = "下载")
                                                }
                                                FilledIconButton(onClick = {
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
                                                }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) {
                                                    Icon(imageVector = Comment, contentDescription = "评论")
                                                }
                                                FilledIconButton(
                                                    onClick = {
                                                        mediaController?.sendCustomCommand(
                                                            MediaSessionConstants.CommandToggleLike,
                                                            Bundle.EMPTY
                                                        )
                                                    }
                                                ) {
                                                    Icon(
                                                        if (mediaId?.toLongOrNull()?.let { it in songIds } == true) FavoriteFill else Favorite,
                                                        contentDescription = null
                                                    )
                                                }
                                                FilledIconButton(onClick = { openPlayerBottomSheet = true }, modifier = Modifier.tvFocusOutline(CircleShape)) {
                                                    Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = null)
                                                }
                                            }

                                            if (screenHeight.dp > 700.dp)
                                                Spacer(Modifier.height(miuixDp(24.dp, 28.dp)))

                                            // 自定义进度条：支持更换轨道/滑块样式（设置里可选）
                                            CustomProgressBar(
                                                value = (sliderPosition ?: position).toFloat(),
                                                valueRange = 0f..(if (duration == C.TIME_UNSET) 0f else duration.toFloat()),
                                                enabled = duration != C.TIME_UNSET,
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

                                            Row {
                                                Text(
                                                    text = makeTimeString(sliderPosition ?: position),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.weight(1f))
                                                Text(
                                                    text = makeTimeString(duration),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }

                                        if (screenHeight.dp > 700.dp)
                                            Spacer(Modifier.height(miuixDp(24.dp, 28.dp)))

                                        val buttonSize = Modifier.size(48.dp)

                                        // 主控一排五个：随机 | 上一首 | 播放 | 下一首 | 循环
                                        // 共享组件：三个播放页同一份逻辑（随机/循环方式由回调保留各页面原有实现）
                                        PlayerControlsRow(
                                            player = mediaController,
                                            isPlaying = isPlaying,
                                            shuffleEnabled = shuffleMode,
                                            repeatMode = repeatMode,
                                            mainButtonSize = 68.dp,
                                            landscape = landscape,
                                            sideButtonStyle = SideButtonStyle.TONAL,
                                            skipIconStyle = SkipIconStyle.FILL,
                                            onToggleShuffle = {
                                                mediaController?.sendCustomCommand(
                                                    MediaSessionConstants.CommandToggleShuffle, Bundle.EMPTY
                                                )
                                            },
                                        )
                                    }
                    }
                }
                } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        // 横屏：封面按高度定尺寸（正方形），不再随屏幕宽度铺满
                        .then(if (landscape) Modifier.size(artMaxHeight) else Modifier.fillMaxWidth())
                        // MIUIX：HyperOS 的播放页封面更满（左右 20dp），Material 3 是 24dp
                        .then(if (landscape) Modifier else Modifier.padding(horizontal = miuixDp(24.dp, 20.dp)))
                        .then(if (landscape) Modifier else Modifier.aspectRatio(1f))
                        .clip(
                            if (LocalIsMiuix.current) {
                                // HyperOS 的封面圆角明显更大
                                RoundedCornerShape(miuixDp(12.dp, 22.dp))
                            } else {
                                MaterialTheme.shapes.small
                            }
                        )
                        .focusable()
                        .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .focusable()
                        .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .clickable { onClick() }
                ) {
                    AsyncImage(
                        model = mediaMetadata.artworkUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        // 用 graphicsLayer 裁剪：共享元素动画期间封面会被画到独立图层上，
                        // 单纯 clip 有时不生效，会出现“先是方形、随后才变圆角”的闪烁
                        modifier = imageModifier
                            .graphicsLayer(shape = MaterialTheme.shapes.small, clip = true)
                            .then(if (landscape) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(6f)
                        .fillMaxWidth(),
                    verticalArrangement = if (screenHeight.dp < 700.dp) Arrangement.spacedBy(0.dp) else Arrangement.spacedBy(
                        24.dp
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = miuixDp(24.dp, 20.dp)),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                (mediaMetadata.extras?.getString("originalTitle") ?: mediaMetadata.title?.toString())?.let {
                                    Text(
                                        text = it.toString(),
                                        maxLines = 1,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .basicMarquee(iterations = 1)
                                            .focusable()
                                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                            .focusable()
                                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                            .clickable { openBottomSheet = true }
                                    )
                                }
                                mediaMetadata.artist?.let {
                                    Text(
                                        text = it.toString(),
                                        maxLines = 1,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier
                                            .basicMarquee(iterations = 1)
                                            .focusable()
                                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                            .focusable()
                                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                            .clickable { openBottomSheet = true }
                                    )
                                }
                            }
                            FilledIconButton(onClick = {
                                val downloadSongId = mediaId?.toLongOrNull()
                                if (downloadSongId != null && downloadSongId > 0L) {
                                    showDownloadDialog = true
                                }
                            }) {
                                Icon(imageVector = Down, contentDescription = "下载")
                            }
                            FilledIconButton(onClick = {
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
                            }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) {
                                Icon(imageVector = Comment, contentDescription = "评论")
                            }
                            FilledIconButton(
                                onClick = {
                                    mediaController?.sendCustomCommand(
                                        MediaSessionConstants.CommandToggleLike,
                                        Bundle.EMPTY
                                    )
                                }
                            ) {
                                Icon(
                                    if (mediaId?.toLongOrNull()?.let { it in songIds } == true) FavoriteFill else Favorite,
                                    contentDescription = null
                                )
                            }
                            FilledIconButton(onClick = { openPlayerBottomSheet = true }, modifier = Modifier.tvFocusOutline(CircleShape)) {
                                Icon(imageVector = Icons.Outlined.MoreVert, contentDescription = null)
                            }
                        }

                        if (screenHeight.dp > 700.dp)
                            Spacer(Modifier.height(miuixDp(24.dp, 28.dp)))

                        // 竖屏进度条（同样支持自定义样式）
                        CustomProgressBar(
                            value = (sliderPosition ?: position).toFloat(),
                            valueRange = 0f..(if (duration == C.TIME_UNSET) 0f else duration.toFloat()),
                            enabled = duration != C.TIME_UNSET,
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

                        Row {
                            Text(
                                text = makeTimeString(sliderPosition ?: position),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = makeTimeString(duration),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (screenHeight.dp > 700.dp)
                        Spacer(Modifier.height(miuixDp(24.dp, 28.dp)))

                    val buttonSize = Modifier.size(48.dp)

                        // 主控一排五个（竖屏布局，与横屏共用同一份实现）
                        PlayerControlsRow(
                            player = mediaController,
                            isPlaying = isPlaying,
                            shuffleEnabled = shuffleMode,
                            repeatMode = repeatMode,
                            mainButtonSize = 68.dp,
                            landscape = landscape,
                            sideButtonStyle = SideButtonStyle.TONAL,
                            skipIconStyle = SkipIconStyle.FILL,
                            onToggleShuffle = {
                                mediaController?.sendCustomCommand(
                                    MediaSessionConstants.CommandToggleShuffle, Bundle.EMPTY
                                )
                            },
                        )
                }
                }
        }


        currentSong?.let {
            ArtistBottomSheet(
                currentSong = it,
                onClick = { artist ->
                    navController.navigate(ArtistNav(artistId = artist.id))
                    onBackPressed()
                }, onDismiss = {
                    openBottomSheet = false
                },
                openBottomSheet = openBottomSheet,
                onAlbumClick = { album ->
                    navController.navigate(AlbumNav(albumId = album.id))
                    onBackPressed()
                })
        }

        PlayerMenuBottomSheet(
            currentSong = currentSong,
            onDismiss = { openPlayerBottomSheet = false },
            openBottomSheet = openPlayerBottomSheet,
            navController = navController
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistBottomSheet(
    currentSong: Song,
    onClick: (Artist) -> Unit,
    openBottomSheet: Boolean,
    onDismiss: () -> Unit,
    onAlbumClick: (SongAlbum) -> Unit,
) {
    val bottomSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    LaunchedEffect(openBottomSheet) {
        if (openBottomSheet) {
            bottomSheetState.show()
        } else {
            bottomSheetState.hide()
        }
    }

    if (openBottomSheet) {
        ModalBottomSheet(
            modifier = Modifier.statusBarsPadding(),
            onDismissRequest = onDismiss,
            sheetState = bottomSheetState
        ) {
            LazyColumn(
                Modifier.padding(horizontal = miuixDp(12.dp, 16.dp)),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                itemsIndexed(currentSong.ar) { index, artist ->
                    val shape = getItemShape(
                        prevItem = currentSong.ar.getOrNull(index - 1),
                        nextItem = currentSong.ar.getOrNull(index + 1),
                        corner = 16.dp,
                        subCorner = 4.dp,
                    )
                    Card(
                        shape = shape,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable {
                                    onDismiss()
                                    onClick(artist)
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Artist,
                                contentDescription = null,
                                Modifier.padding(horizontal = 12.dp)
                            )
                            Text(text = artist.name, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(4.dp))
                }
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable {
                                    onDismiss()
                                    onAlbumClick(currentSong.al)
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Album,
                                contentDescription = null,
                                Modifier.padding(horizontal = 12.dp)
                            )
                            Text(
                                text = currentSong.al.name,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}
