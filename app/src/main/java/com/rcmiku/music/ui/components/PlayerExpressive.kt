package com.rcmiku.music.ui.components

import kotlinx.serialization.json.contentOrNull
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.activity.compose.BackHandler
import com.rcmiku.music.ui.icons.AudioLines
import com.rcmiku.music.ui.icons.FavoriteFill
import com.rcmiku.music.ui.icons.Favorite
import com.rcmiku.music.ui.icons.LibraryMusic
import com.rcmiku.music.ui.icons.Pause
import com.rcmiku.music.ui.icons.SkipPrevious
import com.rcmiku.music.ui.icons.SkipNext
import com.rcmiku.music.ui.icons.Shuffle
import com.rcmiku.music.ui.icons.RepeatOn
import com.rcmiku.music.ui.icons.Repeat
import com.rcmiku.music.ui.icons.Comment
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Slider
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.Icons
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.rcmiku.music.ui.adaptive.tvFocusOutline

/**
 * 播放页 —— Expressive 样式（移植自像素播放器 Pixel Player）。
 */
@Composable
fun PlayerExpressive(
    mediaMetadata: MediaMetadata,
    isPlaying: Boolean,
    player: Player?,
    /** 用于 PlayerActionBar 的点赞/下载等命令 */
    mediaController: androidx.media3.session.MediaController? = null,
    onDownload: () -> Unit = {},
    shuffleEnabled: Boolean,
    repeatMode: Int,
    onBackPressed: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenQueue: () -> Unit,
    onToggleLike: () -> Unit,
    isLiked: Boolean,
    onOpenLyrics: () -> Unit,
    onOpenMore: () -> Unit,
    artworkAccent: Color,
    onArtworkAccent: Color,
    modifier: Modifier = Modifier,
    /** 封面共享元素（保证与迷你条/歌词页有连贯转场） */
    imageModifier: Modifier = Modifier,
) {
    // 系统返回键：收回迷你条，而不是退出应用
    BackHandler { onBackPressed() }

    // 进度状态（供进度条与时间标签共用）
    var pxPosition by remember { mutableLongStateOf(0L) }
    var pxDuration by remember { mutableLongStateOf(0L) }
    LaunchedEffect(player) {
        while (true) {
            pxPosition = player?.currentPosition ?: 0L
            pxDuration = player?.duration?.coerceAtLeast(0L) ?: 0L
            delay(300)
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .background(artworkAccent)
            // 拦截触摸，避免点击穿透到下层首页
            .pointerInput(Unit) { detectTapGestures(onTap = { }) }
    ) {
        // 封面图淡叠在主色上
        AsyncImage(
            model = mediaMetadata.artworkUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(0.18f)
        )
        // 上下压暗，保证对比度
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        artworkAccent.copy(alpha = 0.55f),
                        artworkAccent.copy(alpha = 0.86f),
                        artworkAccent.copy(alpha = 0.96f),
                    )
                )
            )
        )

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
        ) {
            // ── 顶栏：收起 / 标题 / 队列 / 更多 ──
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBackPressed,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(onArtworkAccent.copy(alpha = 0.12f))
                        .tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                ) {
                    Icon(Icons.Default.KeyboardArrowDown, "收起", tint = onArtworkAccent)
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    "正在播放",
                    style = MaterialTheme.typography.titleMedium,
                    color = onArtworkAccent,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = onOpenQueue,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(onArtworkAccent.copy(alpha = 0.12f))
                        .tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                ) { Icon(com.rcmiku.music.ui.icons.SongListAdd, "播放队列", tint = onArtworkAccent) }
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = onOpenMore,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(onArtworkAccent.copy(alpha = 0.12f))
                        .tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                ) { Icon(Icons.Default.MoreVert, "更多", tint = onArtworkAccent) }
            }

            Spacer(Modifier.height(14.dp))

            // ── 大封面（点击进歌词页）──
            Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) {
                AsyncImage(
                    model = mediaMetadata.artworkUri,
                    contentDescription = "点击进入歌词页",
                    contentScale = ContentScale.Crop,
                    modifier = imageModifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(onClick = onOpenLyrics)
                )
            }

            Spacer(Modifier.height(16.dp))

            // ── 标题 / 歌手 ──
            Text(
                // 同迷你条：广播歌词时也要显示歌名，不是歌词
                text = (mediaMetadata.extras?.getString("originalTitle")
                    ?: mediaMetadata.title?.toString()) ?: "未知歌曲",
                fontSize = 26.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Bold,
                color = onArtworkAccent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = mediaMetadata.artist?.toString().orEmpty(),
                style = MaterialTheme.typography.titleSmall,
                color = onArtworkAccent.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(Modifier.height(14.dp))

            // ── 控制卡片 ──
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(onArtworkAccent.copy(alpha = 0.10f))
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 第一行：大胶囊播放键 + 圆形下一首
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(66.dp)
                            .clip(RoundedCornerShape(33.dp))
                            .background(onArtworkAccent.copy(alpha = 0.22f))
                            .tvFocusOutline(RoundedCornerShape(33.dp))
                            .clickable { player?.let { if (it.isPlaying) it.pause() else it.play() } },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (isPlaying) Pause else Icons.Default.PlayArrow,
                                null,
                                tint = onArtworkAccent,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (isPlaying) "暂停" else "播放",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = onArtworkAccent
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(
                        Modifier
                            .size(66.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(onArtworkAccent.copy(alpha = 0.14f))
                            .tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                            .clickable { player?.seekToNextMediaItem() },
                        contentAlignment = Alignment.Center
                    ) { Icon(SkipNext, "下一首", tint = onArtworkAccent, modifier = Modifier.size(26.dp)) }
                }

                // 第二行：上一首 + 进度条
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                            .clickable { player?.seekToPreviousMediaItem() },
                        contentAlignment = Alignment.Center
                    ) { Icon(SkipPrevious, "上一首", tint = onArtworkAccent, modifier = Modifier.size(26.dp)) }
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        val style = rememberProgressBarStyle()
                        com.rcmiku.music.ui.components.progressbar.CustomProgressBar(
                            value = pxPosition.toFloat(),
                            valueRange = 0f..(if (pxDuration > 0) pxDuration.toFloat() else 1f),
                            enabled = pxDuration > 0,
                            isPlaying = isPlaying,
                            style = style,
                            onValueChange = { v -> player?.seekTo(v.toLong()) },
                            modifier = Modifier.fillMaxWidth().height(28.dp)
                        )
                    }
                }

                // 时间 + 音质胶囊
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(formatMs(pxPosition), style = MaterialTheme.typography.labelSmall,
                        color = onArtworkAccent.copy(alpha = 0.78f))
                    Spacer(Modifier.weight(1f))
                    // 音质标签用**实际播放轨道**的信息（sampleRate/bitrate/codec），
                    // 而不是歌曲元数据里的 maxbr —— 后者表示"最高支持"，
                    // 与真正在放的文件经常不一致（用户实测：显示 320k MP3，实际已是 flac）。
                    val pxTracks = com.rcmiku.music.LocalPlayerState.current?.tracks
                    // formatAudioInfo 返回 String（空串表示拿不到轨道信息），
                    // 不是 String? —— 之前用 `!= null` 判断，恒为真，胶囊会是空白。
                    val audioMeta = remember(pxTracks) { formatAudioInfo(pxTracks) }
                    if (audioMeta.isNotBlank()) {
                        Text(
                            audioMeta,
                            style = MaterialTheme.typography.labelSmall,
                            color = onArtworkAccent.copy(alpha = 0.85f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(percent = 50))
                                .background(onArtworkAccent.copy(alpha = 0.12f))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(formatMs(pxDuration), style = MaterialTheme.typography.labelSmall,
                        color = onArtworkAccent.copy(alpha = 0.78f))
                }

                // 第三行：功能行 —— 复用现有 PlayerActionBar（喜欢/下载/评论/队列），
                // 再补「歌词」「更多」两个像素样式特有的入口（PlayerActionBar 固定 4 个）。
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayerActionBar(
                        player = mediaController,
                        isLiked = isLiked,
                        onOpenComments = onOpenComments,
                        onOpenQueue = onOpenQueue,
                        onDownload = onDownload,
                        modifier = Modifier.weight(1f),
                        iconSize = 22.dp,
                        tint = onArtworkAccent.copy(alpha = 0.80f),
                        sideButtonStyle = SideButtonStyle.PLAIN,
                    )
                    ExpressiveIconAction(
                        icon = AudioLines, label = "歌词",
                        tint = onArtworkAccent.copy(alpha = 0.80f),
                        onClick = onOpenLyrics,
                    )
                    ExpressiveIconAction(
                        icon = Icons.Default.MoreVert, label = "更多",
                        tint = onArtworkAccent.copy(alpha = 0.80f),
                        onClick = onOpenMore,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}

/** 功能图标按钮 */
@Composable
private fun ExpressiveIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(44.dp).tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
    ) { Icon(icon, label, tint = tint, modifier = Modifier.size(22.dp)) }
}

/** 时间格式化 */
private fun formatMs(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

/** 从 extras 里的 Song JSON 取码率，推断音质标签 */
private fun audioMetaLabel(md: MediaMetadata): String? {
    val json = md.extras?.getString("song") ?: return null
    return runCatching {
        val obj = kotlinx.serialization.json.Json.parseToJsonElement(json)
            as kotlinx.serialization.json.JsonObject
        val br = (obj["maxbr"] as? kotlinx.serialization.json.JsonPrimitive)
            ?.contentOrNull?.toIntOrNull() ?: 0
        val level = (obj["level"] as? kotlinx.serialization.json.JsonPrimitive)
            ?.contentOrNull?.lowercase().orEmpty()
        val fmt = when {
            level.contains("hires") || br >= 999000 -> "Hi-Res"
            level.contains("lossless") || br >= 900000 -> "FLAC"
            level.contains("exhigh") || br >= 320000 -> "320 kbps"
            level.contains("higher") || br >= 192000 -> "192 kbps"
            br > 0 -> "${br / 1000} kbps"
            else -> null
        }
        fmt
    }.getOrNull()
}
