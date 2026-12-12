package com.rcmiku.music.ui.screen

import com.rcmiku.music.ui.components.isRealBlurSupported
import androidx.compose.ui.graphics.Color
import dev.chrisbanes.haze.hazeEffect
import com.rcmiku.music.ui.theme.LocalIsMiuix
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.animation.AnimatedVisibility
import kotlinx.serialization.builtins.serializer
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import dev.chrisbanes.haze.hazeSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.media3.common.Player.STATE_READY
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.rememberNavController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.data.MusicSourceResolver
import com.rcmiku.music.constants.MiniPlayerHeight
import com.rcmiku.music.constants.currentPlayMediaIdKey
import com.rcmiku.music.constants.bottomBarStyleKey
import com.rcmiku.music.constants.tabletLayoutKey
import com.rcmiku.music.constants.TabletLayout
import com.rcmiku.music.constants.frostedBottomBarKey
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.constants.BottomBarStyle
import com.rcmiku.music.constants.ncmCookieKey
import com.rcmiku.music.constants.userIdKye
import com.rcmiku.music.ui.components.BlurredSurfaceBackground
import com.rcmiku.music.ui.components.FloatingNavigation
import com.rcmiku.music.ui.components.MiuixSideNavigation
import com.rcmiku.music.ui.components.tabs
import com.rcmiku.music.ui.adaptive.LocalAdaptiveInfo
import com.rcmiku.music.ui.navigation.NavGraph
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.utils.CookieProvider
import com.rcmiku.ncmapi.utils.json
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun MainScreen() {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    // 平板/电视布局开关（AUTO / ON / OFF），由设置页控制
    val tabletLayout by rememberPreference(tabletLayoutKey, TabletLayout.AUTO)
    val adaptive = LocalAdaptiveInfo.current
    // 大屏形态：Expanded 断点 + 开关允许。关掉开关后整站回到手机形态。
    val useSideNav = adaptive.width.isExpanded && tabletLayout != TabletLayout.OFF

    val showNavigationBar =
        !useSideNav &&
            currentDestination?.hierarchy?.any { tabs.any { tab -> it.route == tab.route } } == true
    val ncmCookie by rememberPreference(ncmCookieKey, "")
    // 底栏样式：原版 / 悬浮胶囊（设置里可切换，两套并存互不影响）
    val bottomBarStyle by rememberPreference(bottomBarStyleKey, BottomBarStyle.DEFAULT)
    // 底栏磨砂玻璃（仅悬浮胶囊模式生效）
    val frostedBottomBar by rememberPreference(frostedBottomBarKey, false)
    var userId by rememberPreference(userIdKye, 0)
    val playerState = LocalPlayerState.current
    var position by rememberSaveable(playerState) {
        mutableLongStateOf(playerState?.player?.currentPosition ?: 0)
    }
    var duration by rememberSaveable(playerState) {
        mutableLongStateOf(playerState?.player?.duration ?: 0)
    }
    val playbackState = playerState?.playbackState
    val showMiniPlayer =
        (playerState?.player?.mediaItemCount ?: 0) != 0
    val currentMediaId = playerState?.currentMediaItem?.mediaId
    var currentPlayMediaId by rememberPreference(currentPlayMediaIdKey, 0)
    // 只在「正在播放」时轮询进度：暂停/后台时不再每秒触发重组
    val isPlayingNow = playerState?.isPlaying == true
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(playbackState, isPlayingNow, lifecycleOwner) {
        if (playbackState == STATE_READY) {
            position = playerState.player.currentPosition
            duration = playerState.player.duration
        }
        if (playbackState == STATE_READY && isPlayingNow) {
            // 只在界面可见（RESUMED）时轮询进度。
            // 退到后台/锁屏后不再每秒更新 Compose 状态，避免无谓的 CPU 唤醒（省电）。
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    delay(1000)
                    position = playerState.player.currentPosition
                    duration = playerState.player.duration
                }
            }
        }
    }

    LaunchedEffect(currentMediaId) {
        position = 0L
        currentMediaId?.toLongOrNull()?.let {
            currentPlayMediaId = it
        }
    }

    // 预热：当前歌曲变化时提前解析播放地址，点击播放几乎立即开始
    val warmUpContext = LocalContext.current.applicationContext
    val currentItemUri = playerState?.currentMediaItem?.localConfiguration?.uri
    LaunchedEffect(currentItemUri) {
        currentItemUri?.let { MusicSourceResolver.warmUp(warmUpContext, it) }
    }

    // 预解析「下一首」：当前曲目播放时就把下一首的播放地址解好，
    // 切歌、连播几乎立即出声（VIP 曲目尤其明显，因为它只能靠音源解析）
    val nextItemUri = run {
        val player = playerState?.player ?: return@run null
        val index = player.nextMediaItemIndex
        if (index == androidx.media3.common.C.INDEX_UNSET) null
        else player.getMediaItemAt(index).localConfiguration?.uri
    }
    LaunchedEffect(nextItemUri) {
        nextItemUri?.let { MusicSourceResolver.warmUp(warmUpContext, it) }
    }

    var showPlayer by remember { mutableStateOf(false) }

    // 磨砂玻璃的真实模糊源：
    //   内容区挂 hazeSource(state) 把「底下的内容」画进离屏图层，
    //   底栏用 hazeEffect(state) 取出该图层做高斯模糊 —— 这样才是真的磨砂。
    // 没有它的话 hazeEffect 拿不到源，只会退化成半透明色块。
    val hazeState = androidx.compose.runtime.remember { dev.chrisbanes.haze.HazeState() }

    // 对外广播歌词（全局生效，不依赖是否进入歌词页）
    com.rcmiku.music.ui.components.LyricBroadcaster()

    // 跳转到非 Tab 页面时复位全屏播放页标记（否则会沿用 0 间距，迷你条压住底栏）。
    //
    // ★ 必须记住「上一次的页面」：只在**页面真的换了**时才复位。
    //   原来的写法只要 currentDestination 变化且不是 Tab 页就无条件 showPlayer = false，
    //   于是「在设置页点迷你条」会被立刻清零 —— 表现就是要**点两次**才能进播放页。
    //   现在只有从别的页面**新进入**一个非 Tab 页时才复位，
    //   用户在当前页点击展开播放页的意图不会被自愈逻辑覆盖。
    var lastDestRoute by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(currentDestination) {
        val route = currentDestination?.route
        val isTab = currentDestination?.hierarchy?.any { d -> tabs.any { it.route == d.route } } == true
        val changed = route != lastDestRoute
        lastDestRoute = route
        if (changed && !isTab) showPlayer = false
    }

    LaunchedEffect(ncmCookie) {
        if (ncmCookie.isNotEmpty()) {
            runCatching {
                CookieProvider.init(
                    json.decodeFromString(
                        kotlinx.serialization.builtins.MapSerializer(
                            String.serializer(),
                            String.serializer()
                        ),
                        ncmCookie
                    )
                )
            }
            AccountApi.account().getOrNull()?.profile?.userId?.let {
                userId = it
            }
        }
    }

    // 底栏样式：悬浮模式下内容不占位，导航作为覆盖层浮在内容上方
    val isFloating = bottomBarStyle == BottomBarStyle.FLOATING

    // 悬浮导航给「列表滚动内容」的底部内边距（只加到各页面列表的 contentPadding 上，
    // 页面本身仍铺满全屏，内容可以从胶囊后方经过）
    // 系统导航栏（手势条）高度 —— 悬浮模式下页面完全 edge-to-edge，
    // 这部分让位由「列表内边距」和「悬浮控件自身」分别承担
    val systemBarInset = WindowInsets.navigationBars
        .asPaddingValues().calculateBottomPadding()
    // 列表滚动余量 = 胶囊高度 + 系统栏 + 迷你条高度（有迷你条时也要让开，否则最后一行被压）
    // 列表底部让位（CompositionLocal，各页面列表的 contentPadding 会叠加它）
    //
    // 三种情况：
    //   ① Tab 页：胶囊(92dp) + 系统栏 + 迷你条
    //   ② 二级页面：没有胶囊，但迷你条浮在底部 → 迷你条 + 悬浮间距 + 系统栏
    //   ③ 其它（原版底栏 / 全屏播放页）：0，由 NavHost 的 inset 处理
    val floatingListPadding = when {
        !isFloating -> 0.dp
        showNavigationBar -> 92.dp + systemBarInset +
            if (showMiniPlayer) MiniPlayerHeight else 0.dp
        showMiniPlayer -> MiniPlayerHeight + MiniPlayerFloatMargin + systemBarInset
        else -> 0.dp
    }

    // Stack：第一层 = 内容（铺满整屏），第二层 = 悬浮导航（完全透明的覆盖层）
    androidx.compose.runtime.CompositionLocalProvider(
        com.rcmiku.music.ui.components.LocalFloatingNavContentPadding provides floatingListPadding
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
    // 播放页是全屏沉浸形态，侧边栏必须一起隐藏 ——
    // 否则播放页左侧会一直挂着导航，内容也被挤窄（实测截图里就是这样）。
    if (useSideNav && !showPlayer) {
        MiuixSideNavigation(
            navController = navController,
            currentRoute = currentDestination?.hierarchy?.firstOrNull { d -> tabs.any { it.route == d.route } }?.route,
        )
    }
    Scaffold(
        // 平板/电视：给左侧导航边栏让位。
        // 边栏是覆盖层（与底栏同一套机制），内容必须自己右移，
        // 否则列表第一列会钻到边栏底下看不见。
        modifier = if (useSideNav && !showPlayer) Modifier.padding(start = 96.dp) else Modifier,
        // 悬浮胶囊模式**不占用** Scaffold 的底栏槽位（它是覆盖层，浮在内容之上）。
        // ★ 原版底栏不再放进这个槽位。
        //   槽位里的 expandVertically/shrinkVertically 会逐帧改变槽位高度，
        //   导致 Scaffold 逐帧重排整个内容区 → 进设置时明显卡顿。
        //   而悬浮底栏是覆盖层（不占槽位），所以它从来没有这个问题。
        //   现在原版底栏也改成覆盖层渲染（见下方），两者行为对齐。
        //   注：内容区让位本来就是这个文件自己算的（navBarHeight / bottomPadding），
        //       没有用到 Scaffold 的 padding，因此清空槽位不会影响布局。
        bottomBar = {},
        content = { padding ->

            // 显式计算底栏占位，避免 AnimatedVisibility 动画期间
            // Scaffold 的 calculateBottomPadding() 不刷新，导致迷你条掉到最底部压住底栏
            val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val navBarHeight = if (showNavigationBar) 80.dp else 0.dp

            // 是否在 Tab 页面：非 Tab 页面（评论页等）不能沿用全屏播放页的 0 间距，
            // 否则迷你条会掉到最底部压住底栏
            val onTabRoute = currentDestination?.hierarchy
                ?.any { d -> tabs.any { it.route == d.route } } == true

            var bottomPadding = if (!showPlayer || !onTabRoute) navBarHeight + navBarInset else 0.dp

            if (!showPlayer && !showNavigationBar && showMiniPlayer) {
                // 二级页面：底部没有底栏，迷你条浮在内容之上。
                // 只留系统栏高度 + 一点悬浮间距，**不给列表让位** ——
                // 用户要求内容从迷你条底下滚过去，透过玻璃能看见。
                bottomPadding = navBarInset + MiniPlayerFloatMargin
            }

            // ★ 迷你条让位高度必须是动画的：底栏退场是渐隐/缩放动画，
            //   如果这里瞬间从 92dp 掉到 bottomPadding，迷你条会"啪"地跳一下，
            //   与底栏退场接不上 —— 看起来就是卡顿、像直接消失。
            //   放在这里是因为 showPlayer / systemBarInset / bottomPadding 在本作用域才齐全。
            // 评论页：底部有常驻的「写评论」输入栏。
            // 迷你条必须抬到输入栏**上方**，否则会压住输入栏（用户多次实测）。
            // 注意：这是唯一的让位方 —— 输入栏本身不做任何自身位移。
            val onCommentRoute = currentDestination
                ?.hasRoute<com.rcmiku.music.ui.navigation.CommentsNav>() == true

            // 私信聊天页：和评论页一样有常驻输入栏，迷你条必须抬到它上方。
            // （输入栏本身放在 Scaffold.bottomBar，不做任何自位移）
            val onChatRoute = currentDestination
                ?.route?.startsWith("chat/") == true

            val miniPlayerBottomInset by androidx.compose.animation.core.animateDpAsState(
                targetValue = when {
                    showPlayer -> 0.dp
                    isFloating && showNavigationBar -> 92.dp + systemBarInset
                    // 评论页：抬到输入栏（约 76dp）之上
                    isFloating && onCommentRoute -> CommentBarHeight + systemBarInset
                    // 聊天页输入栏稍高一些（多行输入框）
                    isFloating && onChatRoute -> ChatBarHeight + systemBarInset
                    else -> bottomPadding
                },
                animationSpec = androidx.compose.animation.core.tween(durationMillis = 300),
                label = "miniPlayerBottomInset"
            )

            Box(
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier
                    .zIndex(1f)
                    // ★ 电视端焦点隔离：全屏播放页是**覆盖层**，主页仍在组合树里，
                    //   它的可聚焦节点依然存在。方向键会先落到这些被遮住的节点上，
                    //   用户就会觉得「进了播放页，遥控器却在操作主页」。
                    //   播放页显示时把主页整块设为不可聚焦。
                    .then(
                        if (com.rcmiku.music.ui.adaptive.LocalIsTvMode.current && showPlayer)
                            Modifier.focusProperties { canFocus = false }
                        else Modifier
                    )
                    .fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = MiniPlayerHeight)
                        // ★ 顺序很重要：先让位（抬到胶囊上方），再画卡片。
                        //   如果反过来，clip/background 会作用在「含让位空白」的整个区域上，
                        //   屏幕上就会出现一块 156dp 高的实心大卡片，把内容整片压住。
                        // 全屏播放页：不加任何让位/卡片修饰，铺满整屏。
                        // 只有「迷你条状态」才需要抬到胶囊上方 + 卡片外观 ——
                        // 否则全屏播放页会被套上迷你条的尺寸和裁剪。
                        // ★ 让位高度必须是动画的：底栏是渐隐/缩放退场的，
                        //   如果这里瞬间从 92dp 掉到 bottomPadding，迷你条会"啪"地跳一下，
                        //   和底栏的退场接不上 —— 看起来就是卡顿/直接消失。
                        .windowInsetsPadding(
                            WindowInsets(bottom = miniPlayerBottomInset)
                        )
                        // 悬浮模式：胶囊卡片（圆角 / 投影 / 内缩都与底栏一致）
                        .then(
                            if (isFloating && !showPlayer) Modifier
                                // 卡片外观（圆角/投影/背景）在 MiniPlayer 内部，
                                // 这里只做左右内缩，避免出现「外层胶囊 + 内层卡片」双重外壳
                                .padding(horizontal = 12.dp)
                            else Modifier
                        ),
                ) {
                    playerState?.mediaMetadata?.let {
                        PlayerTransform(
                            floatingStyle = isFloating,
                            // 迷你条磨砂与底栏同一个开关：两者观感统一，
                            // 否则会出现「磨砂底栏 + 实心迷你条」的割裂感
                            frosted = frostedBottomBar,
                            // ★ 迷你条也要真模糊：把同一个 hazeState 传下去
                            hazeState = hazeState,
                            mediaMetadata = it, position = position, duration = duration,
                            positionProvider = { playerState?.player?.currentPosition ?: 0L },
                            onBackPressed = { showPlayer = false },
                            onClick = { showPlayer = true },
                            onPositionUpdate = { updatePosition ->
                                position = updatePosition
                            }, navController = navController,
                            // 用户点迷你条 → 要求展开全屏播放页（原来只有 showPlayer 变，
                            // PlayerTransform 内部的 show 不变，所以展不开）
                            expandToFull = showPlayer,
                            // 跳转到非 Tab 页面（评论页、歌单页等）→ 收回迷你态，避免遮挡
                            collapseToMini = currentDestination?.hierarchy
                                ?.any { d -> tabs.any { it.route == d.route } } != true
                        )

                    }
                }
            }

            // 悬浮导航模式：页面本身不设底栏槽位（Scaffold 的 bottomBar 为空），
            // 但仍要按「悬浮层高度」给内容留出可滚动余量 —— 否则列表最后一行会永久
            // 卡在胶囊后面滚不出来（表现为"内容被遮挡"）。
            // 注意：这里是内容区 inset，不是给页面加一条通栏底栏。
            NavGraph(
                // ★ 把内容区标记为「模糊源」：Haze 会把这棵子树画进离屏图层，
                //   底栏再从图层里取模糊结果。必须挂在内容根节点上才有整屏效果。
                navController = navController,
                hazeState = hazeState,
                onOpenPlayer = { showPlayer = true },
                // 悬浮模式：页面完全 edge-to-edge（inset = 0），一直铺到屏幕最底部；
                // 底部让位交给「各页面列表的 contentPadding」（已含迷你条高度）和「悬浮控件自身」。
                // 原版底栏：沿用原来的算法（底栏 + 系统栏 + 迷你条）
                bottomPadding = when {
                    isFloating && showNavigationBar -> 0.dp
                    // 二级页面：迷你条是浮层（内容滚动时会从它底下穿过），
                    // 但**必须留出让位高度**，否则滚到底时最后一项会被迷你条永久盖住
                    // （用户实测：设置页滚到底，「关于」点不到）。
                    //
                    // 让位 = 迷你条高度 + 悬浮间距 + 系统栏。
                    // 注意这是「列表可滚动的余量」，不是视觉上的空白条 ——
                    // 内容在滚动过程中依然会经过迷你条底下，玻璃效果不受影响。
                    // 二级页面：让位改由 LocalFloatingNavContentPadding 承担
                    // （缩小 NavHost 会被 Scaffold 按自身 inset 补回来，实测无效）
                    isFloating -> systemBarInset
                    // 原版底栏：沿用原算法
                    else -> bottomPadding + if (showMiniPlayer) MiniPlayerHeight else 0.dp
                },
                showMiniPlayer = showMiniPlayer
            )
        }
    )

        // ── 原版底部导航栏（覆盖层）──
        // 与悬浮层同一套机制：尺寸动画只作用于自身，不参与 Scaffold 布局，
        // 因此进出设置页时不会再触发整页逐帧重排。
        if (!isFloating) {
            AnimatedVisibility(
                visible = showNavigationBar && !showPlayer,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                if (LocalIsMiuix.current) {
                    // ── MIUIX(HyperOS) 底部栏 ──
                    // HyperOS 不用 M3 那个「选中胶囊指示器」，而是：
                    //   顶部一条极细分割线 + 24dp 图标 + 11sp 标签，
                    //   选中项直接高亮成主色并加粗（无背景块）
                    Column(
                        Modifier
                            .fillMaxWidth()
                            // 原版底栏也支持磨砂：开启时用半透明底 + hazeEffect 做真模糊；
                            // 关闭或系统版本不足时保持实心 surface（原样）。
                            .then(
                                if (frostedBottomBar && isRealBlurSupported) Modifier
                                    .hazeEffect(state = hazeState) {
                                        this.backgroundColor = Color.Transparent
                                        this.blurRadius = 22.dp
                                    }
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                                else Modifier.background(MaterialTheme.colorScheme.surface)
                            )
                    ) {
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .height(58.dp)
                        ) {
                            tabs.forEach { item ->
                                val selected = currentDestination?.hierarchy
                                    ?.any { it.route == item.route } == true
                                val tint = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clickable {
                                            navController.navigate(item.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                ) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = stringResource(id = item.titleRes),
                                        tint = tint,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = stringResource(id = item.titleRes),
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Medium
                                        else androidx.compose.ui.text.font.FontWeight.Normal,
                                        color = tint
                                    )
                                }
                            }
                        }
                    }
                } else {
                NavigationBar(
                    modifier = if (frostedBottomBar && isRealBlurSupported) {
                        Modifier
                            .hazeEffect(state = hazeState) {
                                this.backgroundColor = Color.Transparent
                                this.blurRadius = 22.dp
                            }
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                    } else Modifier,
                    // 磨砂开启时容器透明，让下面的 hazeEffect 结果透出来
                    containerColor = if (frostedBottomBar && isRealBlurSupported)
                        Color.Transparent else MaterialTheme.colorScheme.surface
                ) {
                    tabs.forEach { item ->
                        NavigationBarItem(
                            icon = {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = stringResource(id = item.titleRes)
                                )
                            },
                            label = { Text(stringResource(id = item.titleRes)) },
                            selected = currentDestination?.hierarchy?.any { it.route == item.route } == true,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            })
                    }
                }
                }
            }
        }

        // ── Floating Navigation Layer ──
        // 完全透明的最外层，只有胶囊/Search 球有背景。固定在底部上方，不随内容滚动。
        if (isFloating) {
            FloatingNavigation(
                visible = showNavigationBar && !showPlayer,
                // 真·磨砂玻璃：把内容区的模糊源交给底栏，底栏才能做真高斯模糊
                hazeState = hazeState,
                isSelected = { tab ->
                    // 在 Tab 页：按路由判断
                    // 在二级页（设置/歌单/评论…）：胶囊是常显的，但没有哪个 Tab 真正"选中"，
                    //   这里退化为「不做高亮」——比错误地高亮首页要诚实。
                    currentDestination?.hierarchy?.any { it.route == tab.route } == true
                },
                onTabClick = { tab ->
                    navController.navigate(tab.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onSearchClick = {
                    navController.navigate(Screen.Search.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter),
                frosted = frostedBottomBar
            )
        }
    }
    }
}

/** 二级页面迷你播放条的悬浮间距（让它明显离开屏幕底边） */
private val MiniPlayerFloatMargin = 16.dp

/** 评论页底部输入栏的高度（含内边距），迷你条要抬到它上方 */
private val CommentBarHeight = 76.dp

/** 私信聊天输入栏高度（比评论页略高，支持多行输入） */
private val ChatBarHeight = 84.dp
