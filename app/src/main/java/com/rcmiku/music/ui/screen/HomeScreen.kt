package com.rcmiku.music.ui.screen

import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.R
import com.rcmiku.music.extensions.playMediaAtId
import com.rcmiku.music.extensions.setPlaylist
import com.rcmiku.music.ui.components.ContinuePlayCard
import com.rcmiku.music.ui.components.DiscoverCard
import com.rcmiku.music.ui.components.HorizontalSongCard
import com.rcmiku.music.constants.miuixDp
import com.rcmiku.music.ui.components.NavigationTitle
import com.rcmiku.music.ui.components.RadarPlaylistCard
import com.rcmiku.music.ui.components.SongListItem
import com.rcmiku.music.ui.components.SongMenuBottomSheet
import com.rcmiku.music.ui.navigation.PlaylistNav
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.viewModel.HomeScreenViewModel
import com.rcmiku.ncmapi.api.home.HomePlaylist
import com.rcmiku.ncmapi.model.Song
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    navController: NavHostController,
    homeScreenViewModel: HomeScreenViewModel = hiltViewModel(),
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope,
    /** 打开全屏播放页（播放页是 MainScreen 的覆盖层，不是路由，需由上层传入） */
    onOpenPlayer: () -> Unit = {},
) {
    val recommendSongsState by homeScreenViewModel.recommendSongs.collectAsState()
    val personalizedState by homeScreenViewModel.personalizedPlaylist.collectAsState()
    val recommendPlaylistState by homeScreenViewModel.recommendPlaylist.collectAsState()
    val favoriteSongs by homeScreenViewModel.favoriteSongs.collectAsState()

    // 心动模式封面预热：只为了卡片显示正确的那首歌。
    // 原先 favoriteSongs 完全按需加载，首页渲染时是空的，
    // 卡片只能拿别的歌凑封面，点进去却播红心第一首 → 封面与播放对不上。
    // 这里轻量拉一次（内部有 uid/playlistId 判空与缓存，重复调用是幂等的）。
    LaunchedEffect(Unit) {
        runCatching { homeScreenViewModel.ensureFavoriteSongs() }
    }
    val similarSongs by homeScreenViewModel.similarSongs.collectAsState()
    val relaxSongs by homeScreenViewModel.relaxSongs.collectAsState()
    val styleTitle by homeScreenViewModel.styleTitle.collectAsState()
    val styleSongs by homeScreenViewModel.styleSongs.collectAsState()
    val radarTitle by homeScreenViewModel.radarTitle.collectAsState()
    val homeRadarPlaylists by homeScreenViewModel.radarPlaylists.collectAsState()
    val blocks by homeScreenViewModel.blocks.collectAsState()

    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current
    val isPlaying = playerState?.isPlaying == true
    val currentMediaId = playerState?.currentMediaItem?.mediaId?.toLongOrNull()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var isRefreshing by remember { mutableStateOf(false) }
    var selectSong by remember { mutableStateOf<Song?>(null) }
    var openBottomSheet by rememberSaveable { mutableStateOf(false) }

    val dailySongs = recommendSongsState?.getOrNull()?.data?.dailySongs.orEmpty()

    // 风格推荐板块的标题由服务端下发（「猜你喜欢的「欧美」好歌」/「专属你的「放松」精选」…），
    // 所以每次都不一样；取不到时用固定标题兜底。
    val relaxTitle = styleTitle?.takeIf { it.isNotBlank() } ?: "专属你的「放松」精选"

    // 雷达歌单：优先用首页板块里真实的雷达歌单（私人雷达/乐迷雷达/新歌雷达…），失败时退回推荐歌单
    val radarItems = remember(homeRadarPlaylists, personalizedState, recommendPlaylistState) {
        homeRadarPlaylists.ifEmpty {
        (personalizedState?.getOrNull()?.result ?: recommendPlaylistState?.getOrNull()?.recommend)
            .orEmpty()
                .map { HomePlaylist(id = it.id, rawName = it.name, coverUrl = it.picUrl ?: it.coverImgUrl) }
        }
    }
    // 其余板块（含「网易云音乐的雷达歌单」等）：标题和内容都由服务端下发，按顺序渲染
    val extraSections = remember(blocks) {
        blocks.filter { block ->
        block.code != "HOMEPAGE_BLOCK_STYLE_RCMD" &&
            block.code != "HOMEPAGE_BLOCK_VIDEO_PLAYLIST" &&
                (block.playlists.isNotEmpty() || block.songs.isNotEmpty())
        }
    }
    // 「专属你的精选」优先用轮换歌单的歌曲，未就绪时先用每日推荐占位
    val relaxList = remember(styleSongs, relaxSongs, dailySongs) {
        (styleSongs + relaxSongs).distinctBy { it.id }.ifEmpty { dailySongs.take(6) }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    val onRefresh: () -> Unit = {
        if (!isRefreshing) {
            isRefreshing = true
            coroutineScope.launch {
                homeScreenViewModel.refresh()
                delay(900)
                isRefreshing = false
                // 明确反馈：每日推荐按天固定，但推荐歌单/精选列表会换一批
                snackbarHostState.showSnackbar("已刷新（每日推荐按天更新）")
            }
        }
    }

    val state = rememberPullToRefreshState()

    Scaffold(
        // 关键：不要消费系统栏 inset。
        // 页面用 enableEdgeToEdge()，若这里保留默认内容 inset，内容底部会被
        // 系统导航栏顶住，导致「页面铺不到屏幕最底部」。
        // 顶部由 TopAppBar 自己处理，底部交给列表的 contentPadding。
        contentWindowInsets = WindowInsets(0),
        snackbarHost = {
            com.rcmiku.music.ui.components.FloatingSafeSnackbarHost(snackbarHostState)
        },
        topBar = {
            // MIUIX：HyperOS 大标题顶栏（动作按钮不变）；M3：原生 TopAppBar
            if (com.rcmiku.music.ui.theme.LocalIsMiuix.current) {
                com.rcmiku.music.ui.components.miuix.MiuixTopBar(
                    title = stringResource(R.string.home),
                    actions = {
                        IconButton(onClick = onRefresh, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) {
                            Icon(imageVector = Icons.Default.Refresh, contentDescription = null)
                        }
                        IconButton(onClick = { navController.navigate(Screen.Settings.route) }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.settings)
                            )
                        }
                    }
                )
            } else {
            TopAppBar(
                title = { Text(stringResource(R.string.home)) },
                actions = {
                    IconButton(onClick = onRefresh, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = null)
                    }
                    IconButton(onClick = { navController.navigate(Screen.Settings.route) }) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.settings)
                        )
                    }
                }
            )
            }
        }
    ) { padding ->
        PullToRefreshBox(
            // ★ 顺序必须是 fillMaxSize 在前、padding 在后。
            //
            //   原来写成 padding(top) 再 fillMaxSize：
            //   padding 先把可用区域缩小（顶部让出顶栏高度），
            //   紧接着 fillMaxSize 又去取**父级的最大约束**把高度撑满整屏，
            //   于是内容在纵向被多撑了一份顶栏高度 —— 首屏第一个 item（继续播放卡）
            //   被推到可视区之外，表现为「要下滑才看得到」。
            //   反过来（先撑满、再让位）才是正确的：内容高度 = 整屏 - 顶栏。
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
            state = state,
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            indicator = {
                Indicator(
                    modifier = Modifier.align(Alignment.TopCenter),
                    isRefreshing = isRefreshing,
                    state = state
                )
            }
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                // 让位 = 胶囊 92dp + 系统栏 + 迷你条高度（由 MainScreen 下发）
                contentPadding = PaddingValues(
                    bottom = miuixDp(24.dp, 20.dp) +
                        com.rcmiku.music.ui.components.LocalFloatingNavContentPadding.current
                )
            ) {
                // ---------------- 继续播放（首屏主视觉）----------------
                // 原首页一上来就是「精选推荐」横向小卡，所有区块权重相同，
                // 看不出「我现在在听什么」。这张大卡占首屏最显眼位置：
                // 形成视觉主次，也让「回到正在播放」只需一次点击。
                item {
                    val meta = playerState?.currentMediaItem?.mediaMetadata
                    val heroTitle = meta?.title?.toString().orEmpty()
                    if (heroTitle.isNotBlank()) {
                        ContinuePlayCard(
                            title = heroTitle,
                            artist = meta?.artist?.toString().orEmpty(),
                            artworkUrl = meta?.artworkUri?.toString(),
                            isPlaying = isPlaying,
                            progress = 0f,
                            onOpen = onOpenPlayer,
                            modifier = Modifier.padding(
                                start = miuixDp(12.dp, 16.dp),
                                end = miuixDp(12.dp, 16.dp),
                                // 顶部不留额外空白：顶栏本身已占 64dp+，
                                // 再加间距会把大卡挤出首屏（用户反馈「要下滑才看到」）。
                                top = 0.dp,
                                bottom = 4.dp
                            )
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }


                // ---------------- 精选推荐 ----------------
                item {
                    NavigationTitle(title = "精选推荐")
                }
                item {
                    LazyRow(
                        // HyperOS 的横向卡片流两端留白与卡片间距都比 M3 大
                        contentPadding = PaddingValues(horizontal = miuixDp(12.dp, 16.dp)),
                        horizontalArrangement = Arrangement.spacedBy(miuixDp(10.dp, 12.dp))
                    ) {
                        item {
                            val first = dailySongs.getOrNull(0)
                            DiscoverCard(
                                tag = "每日推荐",
                                title = first?.name ?: "每日推荐",
                                subtitle = "符合你口味的新鲜好歌",
                                imageUrl = first?.al?.picUrl,
                                onClick = {
                                    if (dailySongs.isNotEmpty()) {
                                        mediaController?.setPlaylist(dailySongs)
                                        mediaController?.playMediaAtId(dailySongs.first().id)
                                    }
                                }
                            )
                        }
                        item {
                            // 心动模式：以红心歌曲为主、穿插相似推荐（这里用每日推荐充当相似推荐），
                            // 属于「播放模式」，不是跳转到某个歌单页面。
                            // 心动模式的封面展示。
                            //
                            // 优先用红心歌曲第一首（点进去后队列的第一首就是它，两边天然一致）；
                            // 红心还没加载时（按需加载，首页初次渲染常为空）退而用每日推荐的第一首
                            // —— 但它只是「占位封面」，**点击时不会按它播放**，而是按
                            // 下面 onClick 里真正的队列第一首播，所以不会出现「显示 A 播 B」的错位。
                            val seed = favoriteSongs.firstOrNull() ?: dailySongs.firstOrNull()
                            DiscoverCard(
                                tag = "心动模式",
                                title = seed?.name ?: "心动模式",
                                subtitle = "红心歌曲和相似推荐",
                                imageUrl = seed?.al?.picUrl,
                                onClick = {
                                    // 红心歌曲按需加载（不在启动时拉取，避免无谓开销）
                                    coroutineScope.launch {
                                        val liked = homeScreenViewModel.ensureFavoriteSongs()
                                        // 相似推荐优先用「相似歌曲」接口，拿不到时退化为每日推荐
                                        val queue = buildHeartModeQueue(
                                            liked = liked,
                                            similar = similarSongs.ifEmpty { dailySongs }
                                        )
                                        if (queue.isNotEmpty()) {
                                            mediaController?.setPlaylist(queue)
                                            // 从红心歌曲的第一首开始播。
                                            // ① 有红心歌：它就是队列第一首（buildHeartModeQueue 先取 liked[0]），
                                            //    与卡片封面一致；
                                            // ② 没有红心歌（未登录等）：退化为队列第一首。
                                            val startId = liked.firstOrNull()?.id ?: queue.first().id
                                            val playable = queue.firstOrNull { it.id == startId } ?: queue.first()
                                            mediaController?.playMediaAtId(playable.id)
                                        }
                                    }
                                }
                            )
                        }
                        item {
                            val radar = radarItems.firstOrNull()
                            DiscoverCard(
                                tag = "私人雷达",
                                title = radar?.title ?: "私人雷达",
                                subtitle = "多种风格 · 每日更新",
                                imageUrl = radar?.coverUrl,
                                onClick = {
                                    radar?.id?.let {
                                        navController.navigate(PlaylistNav(playlistId = it))
                                    }
                                }
                            )
                        }
                    }
                }

                // ---------------- 专属你的「放松」精选 ----------------
                item {
                    Spacer(Modifier.height(8.dp))
                    NavigationTitle(title = relaxTitle)
                }
                item {
                    val relaxState = rememberLazyListState()
                    // 滑到末尾自动追加 → 可以一直左右滑（对应 Kanade「宝藏佳作」那种循环不止）
                    val nearEnd by remember {
                        derivedStateOf {
                            val info = relaxState.layoutInfo
                            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                            info.totalItemsCount > 0 && last >= info.totalItemsCount - 2
                        }
                    }
                    LaunchedEffect(nearEnd, relaxList.size) {
                        if (nearEnd) homeScreenViewModel.loadMoreRelaxSongs()
                    }
                    LazyRow(
                        state = relaxState,
                        // HyperOS 的横向卡片流两端留白与卡片间距都比 M3 大
                        contentPadding = PaddingValues(horizontal = miuixDp(12.dp, 16.dp)),
                        horizontalArrangement = Arrangement.spacedBy(miuixDp(10.dp, 12.dp))
                    ) {
                        itemsIndexed(relaxList, key = { _, song -> "relax-${song.id}" }) { index, song ->
                            HorizontalSongCard(
                                song = song,
                                isActive = currentMediaId == song.id,
                                isPlaying = isPlaying,
                                onMore = {
                                    selectSong = song
                                    openBottomSheet = true
                                },
                                onClick = {
                                    mediaController?.setPlaylist(relaxList)
                                    mediaController?.playMediaAtId(song.id)
                                }
                            )
                        }
                    }
                }

                // ---------------- 其余板块 ----------------
                // 标题与内容均来自服务端首页板块（包含「网易云音乐的雷达歌单」「推荐歌单」等）
                extraSections.forEach { block ->
                    item {
                        Spacer(Modifier.height(8.dp))
                        NavigationTitle(title = block.title.ifBlank { "推荐" })
                    }
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (block.playlists.isNotEmpty()) {
                                items(
                                    count = block.playlists.size,
                                    key = { index -> "${block.code}-pl-${block.playlists[index].id}" }
                                ) { index ->
                                    val playlist = block.playlists[index]
                                    RadarPlaylistCard(
                                        // 形如「找自己和更多好听的|华语私人雷达」→ 主标题取竖线后的雷达名
                                        name = playlist.title,
                                        imageUrl = playlist.coverUrl,
                                        subtitle = playlist.subtitle,
                                        onClick = {
                                            navController.navigate(PlaylistNav(playlistId = playlist.id))
                                        }
                                    )
                                }
                            } else {
                                items(
                                    count = block.songs.size,
                                    key = { index -> "${block.code}-sg-${block.songs[index].id}" }
                                ) { index ->
                                    val song = block.songs[index]
                                    HorizontalSongCard(
                                        song = song,
                                        isActive = currentMediaId == song.id,
                                        isPlaying = isPlaying,
                                        onMore = {
                                            selectSong = song
                                            openBottomSheet = true
                                        },
                                        onClick = {
                                            mediaController?.setPlaylist(block.songs)
                                            mediaController?.playMediaAtId(song.id)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    SongMenuBottomSheet(
        navController = navController,
        song = selectSong,
        onDismiss = { openBottomSheet = false },
        openBottomSheet = openBottomSheet
    )
}

/**
 * 心动模式播放队列：红心歌曲为主（每 2 首），穿插 1 首相似推荐，按 id 去重。
 *
 * 相似推荐来自 /weapi/discovery/simiSong（以第一首红心歌曲为种子）；
 * 未登录或取不到时退化为每日推荐。
 */
private fun buildHeartModeQueue(
    liked: List<Song>,
    similar: List<Song>,
    limit: Int = 60
): List<Song> {
    if (liked.isEmpty()) return similar.take(limit)
    if (similar.isEmpty()) return liked.take(limit)
    val seen = HashSet<Long>()
    val queue = ArrayList<Song>(limit)
    var i = 0
    var j = 0
    while (queue.size < limit && (i < liked.size || j < similar.size)) {
        repeat(2) {
            if (i < liked.size && queue.size < limit) {
                val song = liked[i++]
                if (seen.add(song.id)) queue.add(song)
            }
        }
        if (j < similar.size && queue.size < limit) {
            val song = similar[j++]
            if (seen.add(song.id)) queue.add(song)
        }
    }
    return queue
}
