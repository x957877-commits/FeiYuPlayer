package com.rcmiku.music.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.extensions.playMediaAtId
import com.rcmiku.music.extensions.setPlaylist
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import com.rcmiku.music.ui.components.SongListItem
import com.rcmiku.music.ui.components.TopBar
import com.rcmiku.music.viewModel.FmViewModel

/**
 * 私人 FM 页。
 *
 * 为什么独立成页而不是放在探索页里当卡片：
 *   它是「打开就听」的高频入口，做成底栏 Tab 才够快；
 *   而且卡片形态放不下歌单列表，用户看不到这批都推了什么。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FmScreen(
    navController: NavHostController,
    fmViewModel: FmViewModel = hiltViewModel(),
) {
    val songs by fmViewModel.songs.collectAsState()
    val loading by fmViewModel.loading.collectAsState()
    val loadedOnce by fmViewModel.loadedOnce.collectAsState()
    val message by fmViewModel.message.collectAsState()

    val mediaController = LocalPlayerController.current.controller
    // 高亮当前播放的那首。播放状态不在 PlayerController 上，
    // 而在 LocalPlayerState（与 AlbumScreen/歌单页同一写法）。
    val playerState = com.rcmiku.music.LocalPlayerState.current
    val isPlaying = playerState?.isPlaying == true
    val currentMediaId = playerState?.currentMediaItem?.mediaId?.toLongOrNull()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            fmViewModel.consumeMessage()
        }
    }

    // 首次进入自动拉一批 —— 用户点进 Tab 就是想听歌，不必再点一次按钮
    LaunchedEffect(Unit) {
        if (!loadedOnce && songs.isEmpty()) {
            fmViewModel.refresh { list ->
                mediaController?.setPlaylist(list)
                list.firstOrNull()?.let { mediaController?.playMediaAtId(it.id) }
            }
        }
    }

    Scaffold(
        // 与其他 Tab 页保持一致：不消费系统栏 inset。
        // 页面用 enableEdgeToEdge，保留默认 inset 会让内容被往上顶，
        // 悬浮胶囊就变成「贴着底部」而不是浮在内容之上。
        contentWindowInsets = WindowInsets(0),
        snackbarHost = {
            com.rcmiku.music.ui.components.FloatingSafeSnackbarHost(snackbarHostState)
        },
        topBar = {
            TopBar(navController = navController, titleRes = com.rcmiku.music.R.string.fm_title)
        }
    ) { padding ->
        if (songs.isEmpty()) {
            // 空态：首次加载中 / 没拿到歌。两种情况都给「换一批」按钮，避免死等。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (loading) {
                        CircularProgressIndicator(Modifier.size(28.dp))
                        Text(
                            text = "正在为你挑选…",
                            modifier = Modifier.padding(top = 12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "还没有推荐内容",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "私人 FM 会按你的听歌口味推荐，登录后更准",
                            modifier = Modifier.padding(top = 6.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = {
                                fmViewModel.refresh { list ->
                                    mediaController?.setPlaylist(list)
                                    list.firstOrNull()?.let { mediaController?.playMediaAtId(it.id) }
                                }
                            },
                            modifier = Modifier
                                .padding(top = 16.dp)
                                .tvFocusOutline(RoundedCornerShape(12.dp))
                        ) {
                            Text("换一批")
                        }
                    }
                }
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(
                top = 6.dp,
                // ★ 必须给悬浮胶囊留出让位高度，否则列表最后一行会被底栏永久压住，
                //   表现为「内容直接并到屏幕底部、底栏像是贴着内容而不是浮在上面」。
                //   其它 Tab 页（首页/探索/搜索/我的）都用了同一个 CompositionLocal。
                bottom = 6.dp +
                    com.rcmiku.music.ui.components.LocalFloatingNavContentPadding.current
            )
        ) {
            // 顶部操作行：换一批 / 播放全部
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            fmViewModel.refresh { list ->
                                mediaController?.setPlaylist(list)
                                list.firstOrNull()?.let { mediaController?.playMediaAtId(it.id) }
                            }
                        },
                        enabled = !loading,
                        modifier = Modifier
                            .weight(1f)
                            .tvFocusOutline(RoundedCornerShape(12.dp))
                    ) {
                        if (loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text("换一批")
                        }
                    }
                    Button(
                        onClick = {
                            mediaController?.setPlaylist(songs)
                            songs.firstOrNull()?.let { mediaController?.playMediaAtId(it.id) }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .tvFocusOutline(RoundedCornerShape(12.dp))
                    ) {
                        Text("播放全部")
                    }
                }
            }

            items(songs, key = { it.id }) { song ->
                SongListItem(
                    song = song,
                    // SongListItem 本身没有 onClick 参数，点击挂在 modifier 上
                    // （与 AlbumScreen / 歌单页同一写法）
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            // 单独点某首：把整批设为队列，再从这首开始播
                            mediaController?.setPlaylist(songs)
                            mediaController?.playMediaAtId(song.id)
                        },
                    isActive = currentMediaId == song.id,
                    isPlaying = isPlaying,
                )
            }
        }
    }
}
