package com.rcmiku.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.filled.Check
import com.rcmiku.music.ui.components.withAccent
import com.rcmiku.music.constants.SmallCornerRadius
import com.rcmiku.music.constants.miuixDp
import com.rcmiku.music.constants.groupCardShape
import android.content.Intent
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.navigation.NavHostController
import com.rcmiku.music.ui.icons.Comment
import com.rcmiku.music.ui.navigation.AlbumNav
import com.rcmiku.music.ui.navigation.ArtistNav
import com.rcmiku.music.ui.icons.Artist
import com.rcmiku.music.ui.icons.Album
import com.rcmiku.music.ui.icons.Copy
import androidx.compose.ui.text.style.TextOverflow
import com.rcmiku.music.ui.navigation.CommentsNav
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.ui.icons.SongListAdd
import com.rcmiku.music.ui.icons.Timelapse
import com.rcmiku.music.ui.icons.Timer
import com.rcmiku.ncmapi.model.Song
import kotlin.time.DurationUnit
import kotlin.time.toDuration

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerMenuBottomSheet(
    currentSong: Song? = null,
    openBottomSheet: Boolean,
    onDismiss: () -> Unit,
    navController: NavHostController,
) {
    val bottomSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboardManager = LocalClipboardManager.current
    var showArtistChooser by remember { mutableStateOf(false) }

    // 封面取色：菜单卡片用 primaryContainer 上色，套一层带封面色系的 ColorScheme
    // 就能和播放页保持同一个色调（用户要求「更多页也应该有封面取色」）。
    val menuArtworkAccent = rememberArtworkAccent(
        currentSong?.al?.picUrl, MaterialTheme.colorScheme.primary
    )
    // 先在组合期取出基础配色，再在 remember 里做纯计算
    val menuBaseScheme = MaterialTheme.colorScheme
    val menuColorScheme = remember(menuArtworkAccent, menuBaseScheme) {
        menuBaseScheme.withAccent(menuArtworkAccent)
    }

    if (showArtistChooser) {
        AlertDialog(
            onDismissRequest = { showArtistChooser = false },
            title = { Text("选择歌手") },
            text = {
                Column {
                    currentSong?.ar.orEmpty().forEach { artist ->
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable {
                                    navController.navigate(ArtistNav(artistId = artist.id))
                                    showArtistChooser = false
                                }
                                .padding(vertical = 12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showArtistChooser = false }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("取消") }
            }
        )
    }
    val scope = rememberCoroutineScope()
    var timePicker by rememberSaveable { mutableStateOf(false) }
    val playerState = LocalPlayerState.current

    val isSleepTimerSet = playerState?.isSleepTimerSet == true
    val context = LocalContext.current
    var cancelSleepTimer by rememberSaveable { mutableStateOf(false) }
    // 播放速度选择器
    var showSpeedDialog by rememberSaveable { mutableStateOf(false) }

    // ── 播放速度选择 ──
    //   ExoPlayer 支持 0.25x~4x，这里取常用档位；0.5x 以下人声会明显失真，不列。
    if (showSpeedDialog) {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        val current = playerState?.playbackParameters?.speed ?: 1f
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("播放速度") },
            text = {
                Column {
                    speeds.forEach { sp ->
                        val selected = kotlin.math.abs(current - sp) < 0.01f
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else androidx.compose.ui.graphics.Color.Transparent
                                )
                                .focusable()
                                .tvRowHighlight(RoundedCornerShape(10.dp))
                                .clickable {
                                    playerState?.player?.setPlaybackSpeed(sp)
                                    showSpeedDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (sp == sp.toInt().toFloat()) "${sp.toInt()}x" else "${sp}x",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                            Spacer(Modifier.weight(1f))
                            if (selected) {
                                Icon(
                                    androidx.compose.material.icons.Icons.Default.Check,
                                    null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) { Text("关闭") }
            }
        )
    }
    var openSongListBottomSheet by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(openBottomSheet) {
        if (openBottomSheet) {
            bottomSheetState.show()
        } else {
            bottomSheetState.hide()
        }
    }

    if (openBottomSheet) {
        androidx.compose.material3.MaterialTheme(colorScheme = menuColorScheme) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = bottomSheetState,
        ) {
            LazyColumn(
                Modifier.padding(horizontal = miuixDp(12.dp, 16.dp)),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item {
                    Card(
                        // HyperOS 用更大更统一的圆角；形状随外观切换
                        shape = groupCardShape(atTop = true, atBottom = false),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable { showSpeedDialog = true },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = com.rcmiku.music.ui.icons.Timer,
                                contentDescription = null,
                                Modifier.padding(horizontal = 12.dp)
                            )
                            Text(
                                text = "播放速度",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.weight(1f))
                            // 当前速度：1x 不显示小数，其余显示一位（1.25x / 1.5x）
                            val curSpeed = playerState?.playbackParameters?.speed ?: 1f
                            Text(
                                text = if (kotlin.math.abs(curSpeed - curSpeed.toInt()) < 0.01f)
                                    "${curSpeed.toInt()}x" else "${curSpeed}x",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 16.dp)
                            )
                        }
                    }
                }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable {
                                    if (isSleepTimerSet)
                                        cancelSleepTimer = true
                                    else
                                        timePicker = true
                                }, verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isSleepTimerSet) Timelapse else Timer,
                                contentDescription = null,
                                Modifier.padding(horizontal = 12.dp)
                            )
                            Text(
                                text = stringResource(if (isSleepTimerSet) R.string.remaining_time else R.string.sleep_timer),
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (isSleepTimerSet) {
                                playerState?.remainingTime?.let {
                                    Text(
                                        text = it.toDuration(DurationUnit.SECONDS)
                                            .toComponents { hours, minutes, seconds, _ ->
                                                if (hours > 0) {
                                                    "%02dh:%02dm:%02ds".format(
                                                        hours,
                                                        minutes,
                                                        seconds
                                                    )
                                                } else {
                                                    "%02dm:%02ds".format(minutes, seconds)
                                                }
                                            },
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                            }
                        }
                    }
                }

                // ① 歌手：点击进入歌手主页（新增）
                item {
                    Card(
                        shape = RoundedCornerShape(SmallCornerRadius),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable {
                                    val artists = currentSong?.ar.orEmpty()
                                    if (artists.size == 1) {
                                        navController.navigate(ArtistNav(artistId = artists[0].id))
                                    } else if (artists.size > 1) {
                                        // 多位歌手：弹出选择框让用户选一位
                                        showArtistChooser = true
                                    }
                                    onDismiss()
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Artist,
                                contentDescription = null,
                                Modifier.padding(horizontal = 12.dp)
                            )
                            Text(
                                text = "歌手：" + currentSong?.ar.orEmpty().joinToString("/") { it.name },
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // ② 专辑：点击进入专辑页（新增）
                item {
                    Card(
                        shape = RoundedCornerShape(SmallCornerRadius),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable {
                                    val albumId = currentSong?.al?.id
                                    if (albumId != null && albumId > 0L) {
                                        navController.navigate(AlbumNav(albumId = albumId))
                                    }
                                    onDismiss()
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Album,
                                contentDescription = null,
                                Modifier.padding(horizontal = 12.dp)
                            )
                            Text(
                                text = "专辑：" + (currentSong?.al?.name ?: ""),
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // ③ 重新解析音源
                //
                // 用途：音源偶尔会返回过期/无效的直链（表现为歌曲播不动、或声音不对）。
                // 以前只能退出重进或换歌才恢复；这里给一个显式入口：
                //   · 清空音源直链缓存（避免下次解析又命中同一份坏地址）
                //   · 清掉该曲的「音源不可用」标记（否则会一直走网易云、不再尝试音源）
                //   · 重新准备当前曲目 → ResolvingDataSource 会重新走一遍解析链路
                item {
                    Card(
                        shape = RoundedCornerShape(SmallCornerRadius),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable {
                                    onDismiss()
                                    val songId = currentSong?.id?.toString().orEmpty()
                                    val sourceSongId = playerState?.currentMediaItem
                                        ?.localConfiguration?.uri
                                        ?.let { com.rcmiku.music.data.parseSourceRequest(it)?.musicInfo?.optString("id") }
                                        .orEmpty()
                                    // 清缓存 + 清失败标记，让下一次解析重新走完整链路
                                    com.rcmiku.music.data.SourceUrlCache.clear()
                                    com.rcmiku.music.data.SourceFallback.clear()
                                    if (songId.isNotBlank() || sourceSongId.isNotBlank()) {
                                        com.rcmiku.music.data.SourceDiagnostics.log(
                                            "手动重新解析音源：$songId / $sourceSongId"
                                        )
                                    }
                                    // 重新准备当前曲目（与播放失败自动回退同一套动作）
                                    playerState?.player?.let { player ->
                                        player.seekToDefaultPosition(player.currentMediaItemIndex)
                                        player.prepare()
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Timelapse,
                                contentDescription = null,
                                Modifier.padding(horizontal = 12.dp)
                            )
                            Text(
                                text = "重新解析音源",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // ③ 复制歌名（新增）
                item {
                    Card(
                        shape = RoundedCornerShape(SmallCornerRadius),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable {
                                    currentSong?.let { song ->
                                        clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(song.name))
                                    }
                                    onDismiss()
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Copy,
                                contentDescription = null,
                                Modifier.padding(horizontal = 12.dp)
                            )
                            Text(
                                text = "复制歌名",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }

                // ④ 歌曲评论（原有功能，保留）
                item {
                    Card(
                        shape = RoundedCornerShape(SmallCornerRadius),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable {
                                    currentSong?.let { s ->
                                        navController.navigate(
                                            CommentsNav(
                                                songId = s.id,
                                                songName = s.name,
                                                artist = s.ar.joinToString("/") { it.name },
                                                coverUrl = s.al.picUrl
                                            )
                                        )
                                    }
                                    onDismiss()
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Comment,
                                contentDescription = null,
                                Modifier.padding(horizontal = 12.dp)
                            )
                            Text(
                                text = "歌曲评论",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }

                // ⑤ 添加到歌单（原有功能，保留）
                item {
                    Card(
                        shape = RoundedCornerShape(SmallCornerRadius),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable {
                                    openSongListBottomSheet = true
                                    onDismiss()
                                }, verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = SongListAdd,
                                contentDescription = null,
                                Modifier.padding(horizontal = 12.dp)
                            )
                            Text(
                                text = stringResource(R.string.add_to_songList),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }

                // ⑥ 分享（原有功能，保留）
                item {
                    Card(
                        shape = RoundedCornerShape(
                            topStart = 8.dp,
                            topEnd = 8.dp,
                            bottomStart = 16.dp,
                            bottomEnd = 16.dp
                        ),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable(onClick = {
                                    currentSong?.id?.let {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "https://music.163.com/#/song?id=${it}"
                                            )
                                        }
                                        context.startActivity(
                                            Intent.createChooser(
                                                shareIntent,
                                                context.getString(R.string.share_link)
                                            )
                                        )
                                    }
                                }), verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                Modifier.padding(horizontal = 12.dp)
                            )
                            Text(
                                text = stringResource(R.string.share),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(12.dp))
                }
            }

            if (timePicker)
                TimePickerDialog(
                    onDismiss = {
                        timePicker = false
                    }, onTimeSet = {
                        playerState?.startTimer(it)
                        timePicker = false
                    }
                )

            if (cancelSleepTimer) {
                Dialog(
                    onConfirmation = {
                        playerState?.cancelTimer()
                        cancelSleepTimer = false
                    },
                    onDismissRequest = {
                        cancelSleepTimer = false
                    },
                    dialogTitle = stringResource(R.string.sleep_timer_cancel),
                )
            }
        }
        }
    }

    SongListBottomSheet(song = currentSong, onDismiss = {
        openSongListBottomSheet = false
    }, openBottomSheet = openSongListBottomSheet)

}