package com.rcmiku.music.ui.components

import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.rcmiku.music.ui.icons.Comment
import com.rcmiku.music.ui.icons.Favorite
import com.rcmiku.music.ui.icons.FavoriteFill
import com.rcmiku.music.ui.icons.LibraryMusic
import com.rcmiku.music.ui.icons.Pause
import com.rcmiku.music.ui.icons.PlayArrow
import com.rcmiku.music.ui.icons.Repeat
import com.rcmiku.music.ui.icons.Shuffle
import com.rcmiku.music.ui.icons.ChevronDown
import com.rcmiku.music.ui.icons.SongListAdd
import com.rcmiku.music.ui.icons.SkipNext
import com.rcmiku.music.ui.icons.SkipPrevious
import kotlinx.coroutines.delay

/**
 * 播放页 —— Classic 样式（移植自像素播放器 Pixel Player 的 CLASSIC）。
 *
 * 结构（对照源项目 FullPlayerPortraitContent）：
 *   封面区（weight 吸收全部剩余空间，封面居中、正方形）
 *   歌曲信息（标题 + 歌手）
 *   进度条（时间 + 拖拽）
 *   控制栏（随机 / 上一首 / 播放 / 下一首 / 循环）
 *   功能行（喜欢 / 评论 / 歌词 / 队列）
 *
 * 和本项目的 MD3 页面的区别：
 *   · 封面区用 weight 吸收多余空间 → 长屏不会在进度条和控制栏之间留大空白
 *   · 底部内容自然高度紧凑排列，不做 SpaceBetween 硬撑
 */
@Composable
fun PlayerClassic(
    mediaMetadata: MediaMetadata,
    isPlaying: Boolean,
    player: Player?,
    /** 用于 PlayerActionBar 的点赞/下载等命令 */
    mediaController: androidx.media3.session.MediaController? = null,
    onDownload: () -> Unit = {},
    shuffleEnabled: Boolean,
    repeatMode: Int,
    isLiked: Boolean,
    onBackPressed: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenMore: () -> Unit,
    /** 封面主色（由外层 artworkAccent 传入）；用于背景与强调色 */
    artworkAccent: Color,
    /** 与 artworkAccent 对比的前景色（黑或白，由亮度决定） */
    onArtworkAccent: Color,
    modifier: Modifier = Modifier,
    /** 封面共享元素（由 PlayerTransform 传入，保证与迷你条/歌词页有连贯转场） */
    imageModifier: Modifier = Modifier,
) {
    // 系统返回键：交给上层把播放页收回迷你条，而不是直接退出应用。
    // （不写这个的话，系统默认行为会 finish 掉 Activity —— 用户实测）
    BackHandler { onBackPressed() }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(artworkAccent)
            // ★ 拦截触摸：播放页是覆盖在首页之上的层，若不消费事件，
            //   点击会「穿透」到下面的首页卡片（用户实测）。
            //   这里吃掉所有手势，确保点播放页不会触发下层。
            // 只在「主容器边界」吃掉事件：onTap 不做事但标记已消费，
            // 从而阻止事件继续冒泡到下层首页；子元素（按钮）仍能正常响应，
            // 因为它们在前面的 pass 里已经处理过了。
            .pointerInput(Unit) {
                detectTapGestures(onTap = { })
            }
    ) {
        val screenH = this.maxHeight
        val screenW = this.maxWidth
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // ── 顶栏 ──
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBackPressed,
                    modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                ) {
                    Icon(
                        ChevronDown,
                        "收起",
                        tint = onArtworkAccent
                    )
                }
                Text(
                    "正在播放",
                    style = MaterialTheme.typography.titleMedium,
                    color = onArtworkAccent,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onOpenQueue,
                    modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                ) {
                    Icon(
                        SongListAdd,
                        "播放队列",
                        tint = onArtworkAccent
                    )
                }
                IconButton(
                    onClick = onOpenMore,
                    modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                ) {
                    Icon(
                        androidx.compose.material.icons.Icons.Default.MoreVert,
                        "更多",
                        tint = onArtworkAccent
                    )
                }
            }

            // ── 封面区：weight 吸收剩余空间，封面居中 ──
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                // 源项目 FullPlayerPortraitContent 的精确算法：
                //   底部区域最低 = 信息/进度 100dp + 控制区 180dp + 20dp
                //   封面 = min(屏高 - 底部最低, 屏宽 - 24dp)
                val metadataProgressHeight = 100.dp
                val controlsSectionMinHeight = 180.dp
                val bottomMinHeight = metadataProgressHeight + controlsSectionMinHeight + 20.dp
                val coverMethod1 = (screenH - bottomMinHeight).coerceAtLeast(100.dp)
                val coverMethod2 = screenW - 24.dp
                val maxCover = minOf(coverMethod1, coverMethod2)
                AsyncImage(
                    model = mediaMetadata.artworkUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = imageModifier
                        .size(maxCover.coerceAtMost(320.dp))
                        .aspectRatio(1f)
                        // 圆角与迷你条封面统一 24dp：共享元素转场时形状必须一致，
                        // 否则会在 16/20/24 之间插值，表现为「先圆后方」。
                        .clip(RoundedCornerShape(24.dp))
                        // 与前几个播放页一致：点封面进歌词页
                        .clickable(onClick = onOpenLyrics)
                )
            }

            // ── 底部：信息 + 进度 + 控制（自然高度，不硬撑）──
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 标题 / 歌手
                Text(
                    // 同迷你条：广播歌词时也要显示歌名，不是歌词
                    text = (mediaMetadata.extras?.getString("originalTitle")
                        ?: mediaMetadata.title?.toString()).orEmpty(),
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = onArtworkAccent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = mediaMetadata.artist?.toString().orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = onArtworkAccent.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                // 进度
                ClassicProgress(player = player, onAccent = onArtworkAccent)

                Spacer(Modifier.height(2.dp))

                Spacer(Modifier.height(8.dp))

                // ── 控制区（对照原版截图：三个等宽大胶囊 + 底部功能胶囊行）──
                Column(
                    Modifier.fillMaxWidth().height(180.dp),
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // 三个大胶囊：上一首 / 播放 / 下一首，等宽、圆角 36dp
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val capH = 72.dp
                        val capShape = RoundedCornerShape(36.dp)

                        // 上一首
                        Box(
                            Modifier.weight(1f).height(capH).clip(capShape)
                                .background(onArtworkAccent.copy(alpha = 0.26f))
                                .tvFocusOutline(capShape)
                                .clickable { player?.seekToPreviousMediaItem() },
                            contentAlignment = Alignment.Center
                        ) { Icon(SkipPrevious, "上一首", tint = onArtworkAccent, modifier = Modifier.size(30.dp)) }

                        // 播放 / 暂停（中间键更亮）
                        Box(
                            Modifier.weight(1f).height(capH).clip(capShape)
                                .background(onArtworkAccent.copy(alpha = 0.42f))
                                .tvFocusOutline(capShape)
                                .clickable { player?.let { if (it.isPlaying) it.pause() else it.play() } },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (isPlaying) Pause else Icons.Default.PlayArrow,
                                if (isPlaying) "暂停" else "播放",
                                tint = onArtworkAccent,
                                modifier = Modifier.size(34.dp)
                            )
                        }

                        // 下一首
                        Box(
                            Modifier.weight(1f).height(capH).clip(capShape)
                                .background(onArtworkAccent.copy(alpha = 0.26f))
                                .tvFocusOutline(capShape)
                                .clickable { player?.seekToNextMediaItem() },
                            contentAlignment = Alignment.Center
                        ) { Icon(SkipNext, "下一首", tint = onArtworkAccent, modifier = Modifier.size(30.dp)) }
                    }

                    // 底部功能胶囊行（收藏 / 随机 / 循环）
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val fxH = 54.dp
                        val fxShape = RoundedCornerShape(60.dp)
                        classicPillSlot(
                            modifier = Modifier.weight(1f), height = fxH, shape = fxShape,
                            active = shuffleEnabled, onAccent = onArtworkAccent,
                            onClick = onToggleShuffle,
                        ) { tint -> Icon(Shuffle, "随机", tint = tint) }
                        classicPillSlot(
                            modifier = Modifier.weight(1f), height = fxH, shape = fxShape,
                            active = repeatMode != 0, onAccent = onArtworkAccent,
                            onClick = onToggleRepeat,
                        ) { tint -> Icon(Repeat, "循环", tint = tint) }
                        classicPillSlot(
                            modifier = Modifier.weight(1f), height = fxH, shape = fxShape,
                            active = isLiked, onAccent = onArtworkAccent,
                            onClick = onToggleLike,
                        ) { tint -> Icon(if (isLiked) FavoriteFill else Favorite, "喜欢", tint = tint) }
                    }
                }  // end Column(180dp 控制区)
            }
        }
    }
}

/** 功能胶囊：选中态用强调色底 + onPrimary 图标，未选中为淡底。 */
@Composable
private fun classicPillSlot(
    modifier: Modifier,
    height: androidx.compose.ui.unit.Dp,
    shape: androidx.compose.ui.graphics.Shape,
    active: Boolean,
    onAccent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    icon: @Composable (androidx.compose.ui.graphics.Color) -> Unit,
) {
    val bg = if (active) onAccent.copy(alpha = 0.30f)
    else onAccent.copy(alpha = 0.08f)
    val tint = if (active) onAccent
    else onAccent.copy(alpha = 0.70f)
    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(bg)
            .tvFocusOutline(shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { icon(tint) }
}

@Composable
private fun ClassicAction(
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(percent = 50))
            .tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
            .clickable(onClick = onClick)
    ) { icon() }
}

@Composable
private fun ClassicProgress(player: Player?, onAccent: Color) {
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }

    LaunchedEffect(player) {
        while (true) {
            position = player?.currentPosition ?: 0L
            duration = player?.duration?.coerceAtLeast(0L) ?: 0L
            delay(300)
        }
    }
    val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f

    Column {
        // 跟随设置里的进度条样式
        val style = rememberProgressBarStyle()
        com.rcmiku.music.ui.components.progressbar.CustomProgressBar(
            value = (duration * fraction),
            valueRange = 0f..(if (duration > 0) duration.toFloat() else 1f),
            enabled = duration > 0,
            isPlaying = player?.isPlaying == true,
            style = style,
            onValueChange = { v -> player?.seekTo(v.toLong()) },
            modifier = Modifier.fillMaxWidth().height(26.dp)
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                classicFormatMs(position),
                style = MaterialTheme.typography.labelSmall,
                color = onAccent.copy(alpha = 0.72f)
            )
            Spacer(Modifier.weight(1f))
            // 音质胶囊：实际播放轨道信息（采样率 / 码率 / 编码）
            // 与大色块播放页同一套数据源，反映真正在放的文件，
            // 而不是歌曲元数据里声明「最高支持」的 maxbr。
            run {
                val tracks = com.rcmiku.music.LocalPlayerState.current?.tracks
                val audioInfo = formatAudioInfo(tracks)
                if (audioInfo.isNotBlank()) {
                    Text(
                        audioInfo,
                        style = MaterialTheme.typography.labelSmall,
                        color = onAccent.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .background(onAccent.copy(alpha = 0.12f))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                    Spacer(Modifier.weight(1f))
                }
            }
            Text(
                classicFormatMs(duration),
                style = MaterialTheme.typography.labelSmall,
                color = onAccent.copy(alpha = 0.72f)
            )
        }
    }
}

private fun classicFormatMs(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

