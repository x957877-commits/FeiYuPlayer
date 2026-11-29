package com.rcmiku.music.ui.screen

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.focusable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import com.rcmiku.music.ui.components.rememberArtworkAccent
import com.rcmiku.music.ui.components.withAccent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaMetadata
import androidx.navigation.NavHostController
import com.rcmiku.music.constants.DURATION
import com.rcmiku.music.constants.DURATION_ENTER
import com.rcmiku.music.constants.DURATION_EXIT
import com.rcmiku.music.constants.DURATION_EXIT_SHORT
import com.rcmiku.music.constants.EmphasizedAccelerateEasing
import com.rcmiku.music.constants.EmphasizedDecelerateEasing
import com.rcmiku.music.constants.EmphasizedEasing
import com.rcmiku.music.constants.PlayerStyle
import com.rcmiku.music.constants.MiniPlayerHeight
import com.rcmiku.music.constants.monetColorEnabledKey
import com.rcmiku.music.constants.playerStyleKey
import com.rcmiku.music.ui.components.Lyric
import com.rcmiku.music.ui.components.MiniPlayer
import com.rcmiku.music.ui.components.miniPlayerOverlayShape
import com.rcmiku.music.ui.components.Player
import com.rcmiku.music.ui.components.PlayerColorBlock
import com.rcmiku.music.ui.components.PlayerMiuix
import com.rcmiku.music.ui.components.PlayerQueue
import com.rcmiku.music.utils.rememberPreference

// copy from https://gist.github.com/JunkFood02/caf2af3cee41f847c0ad0bcf4d0cf9d8
@OptIn(ExperimentalSharedTransitionApi::class)
val AlbumArtBoundsTransform = BoundsTransform { _, _ ->
    tween(easing = EmphasizedEasing, durationMillis = DURATION)

}

fun <T> tweenEnter(
    delayMillis: Int = DURATION_EXIT,
    durationMillis: Int = DURATION_ENTER
) = tween<T>(
    delayMillis = delayMillis,
    durationMillis = durationMillis,
    easing = EmphasizedDecelerateEasing
)

fun <T> tweenExit(
    durationMillis: Int = DURATION_EXIT_SHORT,
) = tween<T>(
    durationMillis = durationMillis,
    easing = EmphasizedAccelerateEasing
)

const val FULL_PLAYER = 0
const val PLAY_QUEUE = 1
const val MINI_PLAYER = 2
const val LYRIC_VIEW = 3

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun PlayerTransform(
    onClick: () -> Unit = {},
    onBackPressed: () -> Unit = {},
    mediaMetadata: MediaMetadata,
    position: Long,
    positionProvider: () -> Long,
    duration: Long,
    onPositionUpdate: (Long) -> Unit,
    navController: NavHostController,
    /** 当前不在 Tab 页面时为 true：强制收回全屏播放页，避免遮挡新页面（如评论页） */
    forceMiniPlayer: Boolean = false,
    /** 是否「悬浮底栏」模式：迷你条据此决定是否套胶囊卡片 */
    floatingStyle: Boolean = false,
    /** 磨砂玻璃：与底栏同开关（仅悬浮模式生效） */
    frosted: Boolean = false,
    /** 磨砂玻璃的模糊源（由 MainScreen 传入，MiniPlayer 要用） */
    hazeState: dev.chrisbanes.haze.HazeState? = null,
    /**
     * 外部要求展开全屏播放页（用户点了迷你条）。
     *
     * ★ 这是个真实存在过的 bug：MainScreen 有自己的 showPlayer 状态，
     *   PlayerTransform 内部又有独立的 show，两者从未同步 ——
     *   用户点迷你条时只置了 showPlayer=true，内部 show 仍是 MINI_PLAYER，
     *   所以「在歌手页点播放条，播放页展不开」，随后在迷你态点评论导致图层错乱。
     *   现在由这个参数驱动内部 show。
     */
    expandToFull: Boolean = false,
    /** 外部要求收回迷你态（如跳转到评论页） */
    collapseToMini: Boolean = false,
) {

    var show by remember {
        mutableIntStateOf(MINI_PLAYER)
    }

    // 外部驱动的展开 / 收回。
    //
    // 优先级：先响应「收回」（跳转评论页等），再响应「展开」（用户点迷你条）。
    // 否则从播放页直接跳评论时，展开请求会把收回覆盖掉，新页面被盖住。
    LaunchedEffect(collapseToMini, forceMiniPlayer, expandToFull) {
        when {
            // ★ 用户主动展开优先于「自动收回」。
            //
            //   原来 collapseToMini 排在前面，导致在设置页/歌单页这类非 Tab 页
            //   点迷你条时要**点两次**才进得去：
            //     第一次点击 → onClick 里 show = FULL_PLAYER，但本 LaunchedEffect
            //     看到 collapseToMini 仍为 true，立刻又把它拉回 MINI_PLAYER；
            //     第二次点击时 showPlayer 已变成 true，条件才稳定下来。
            //   用户的点击是明确意图，不该被自动规则覆盖。
            expandToFull -> {
                if (show == MINI_PLAYER) show = FULL_PLAYER
            }
            // 跳转到非 Tab 页面（评论页、歌单页等）：收回，
            // 否则全屏播放页会把新页面盖住（「要返回一次才能看到评论」）
            collapseToMini || forceMiniPlayer -> show = MINI_PLAYER
        }
    }

    // ★ 电视端：播放页/歌词页/队列出现时，必须把焦点从下层（主页）抢过来。
    //   为什么会有「进播放页按遥控没反应」：
    //     播放页是用 AnimatedContent 覆盖在主页之上的，**主页依然在组合树里**
    //     （只是被盖住），它的可聚焦节点仍然存在。方向键事件先按几何位置
    //     派发给当前焦点节点 —— 焦点还停在主页的列表/按钮上，于是遥控器
    //     实际在操作被遮住的主页，表现就是「按了没反应」。
    //   做法：页面切换到非迷你条状态时，主动 requestFocus 到播放页根节点。
    val playerFocusRequester = androidx.compose.ui.focus.FocusRequester()
    val isTv = com.rcmiku.music.ui.adaptive.LocalIsTvMode.current
    LaunchedEffect(show, isTv) {
        if (isTv && show != MINI_PLAYER) {
            // 等 AnimatedContent 完成一次布局再抢，太早会找不到节点
            kotlinx.coroutines.delay(220)
            runCatching { playerFocusRequester.requestFocus() }
        }
    }

    // 播放页样式：原版 Material 3 / 大色块（可在设置里切换）
    val playerStyle by rememberPreference(playerStyleKey, PlayerStyle.MD3)
    // 当前外观（决定迷你条是胶囊还是 HyperOS 大圆角矩形）—— 转场裁剪要用同一形状
    val isMiuix = com.rcmiku.music.ui.theme.LocalIsMiuix.current
    // 莫奈取色开关（设置里可控）：关闭后播放页/歌词页改用主题色，背景模糊保持不变
    val monetColorEnabled by rememberPreference(monetColorEnabledKey, true)
    // 莫奈取色：取当前封面主色调（切歌/封面变化自动更新）
    val artworkAccent = rememberArtworkAccent(mediaMetadata.artworkUri, MaterialTheme.colorScheme.primary)
    // 开关关闭时直接用主题配色，不再套用封面取色
    val baseColorScheme = MaterialTheme.colorScheme
    // 同样 remember：withAccent 会 copy 出整个 ColorScheme
    val playerColorScheme = androidx.compose.runtime.remember(monetColorEnabled, artworkAccent, baseColorScheme) {
        if (monetColorEnabled) baseColorScheme.withAccent(artworkAccent) else baseColorScheme
    }

    // 不透明底衬的圆角：按**实测高度线性推导**，而不是独立跑一条 32dp→0 的动画。
    //
    // 为什么不能用独立动画：底衬的圆角与容器尺寸是两条互不相干的动画，无法保证同频。
    // 点击迷你条时 show 立刻变成 FULL_PLAYER（底衬随即变不透明），而尺寸还要从小长大；
    // 只要圆角动画稍快一点，就会有一瞬间是「盒子已经很大、圆角却还是小的」——
    // 那就是你看到的直角（四角从胶囊旁戳出来）。
    //
    // 为什么不能用「高度/2」：本组件外层盒子的高度含「让位留白」（悬浮模式约 156dp+，
    // 见 MainScreen 的 windowInsetsPadding），并不是卡片自身高度；用它算半径会被
    // 上限封顶成恒定值，既解决不了不同步，又会让全屏时残留圆角。
    //
    // 现在用 半径 = 迷你条半径 × (1 − 高度/屏高)：
    //   · 迷你条尺寸（约 64dp）→ 系数≈0.97 → 半径≈31dp，正好是胶囊；
    //   · 尺寸逐渐涨大 → 系数线性下降，圆角平滑收小；
    //   · 满屏 → 0，不会在全屏播放页留下圆角缺口。
    // 半径完全由「同一帧的高度」推导，因此永远不可能出现「大盒子 + 直角」。
    var backdropHeightPx by remember { mutableIntStateOf(0) }
    val backdropDensity = androidx.compose.ui.platform.LocalDensity.current
    val backdropScreenHeightPx = with(backdropDensity) {
        androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp.toPx()
    }
    val backdropMiniRadiusPx = with(backdropDensity) { (MiniPlayerHeight / 2).toPx() }
    val backdropCorner = with(backdropDensity) {
        val progress = if (backdropScreenHeightPx > 0f) {
            (backdropHeightPx / backdropScreenHeightPx).coerceIn(0f, 1f)
        } else 1f
        (backdropMiniRadiusPx * (1f - progress)).coerceAtLeast(0f).toDp()
    }

    SharedTransitionLayout(
        modifier = Modifier
            // ★ 播放页出现时焦点落到这个容器，再下发给内部第一个可聚焦控件。
            //   否则焦点会留在被遮住的主页上 → 遥控器「按了没反应」。
            .then(
                if (isTv && show != MINI_PLAYER)
                    Modifier.focusRequester(playerFocusRequester).focusable()
                else Modifier
            )
            .onGloballyPositioned { backdropHeightPx = it.size.height }
            // 迷你条状态下必须透明：否则这块无形状矩形（尺寸=迷你条外接矩形）
            // 的四个直角会从胶囊圆角旁戳出来。只有全屏播放页才需要不透明底。
            .background(
                color = if (show == FULL_PLAYER) MaterialTheme.colorScheme.surfaceContainer
                else androidx.compose.ui.graphics.Color.Transparent,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(backdropCorner)
            )
    ) {
        AnimatedContent(targetState = show, transitionSpec = {
            // 使用 AnimatedContent 默认的尺寸动画（不做自定义覆盖）：
            //   容器尺寸平滑插值 = 迷你条 → 全屏播放页 的连贯形变。
            //   之前试过用 SizeTransform(clip=false) 甚至 snap() 覆盖，反而把
            //   连贯性破坏掉（尺寸瞬间跳变、只剩封面在飞）→ 已还原。
            (
                fadeIn(
                    tweenEnter(delayMillis = DURATION_EXIT_SHORT)
                ) togetherWith fadeOut(
                    tweenExit(durationMillis = DURATION_EXIT_SHORT)
                )
            )
        }) {
            // 播放状态（供像素样式分支使用）
            val pxState = com.rcmiku.music.LocalPlayerState.current
            val pxPlayer = pxState?.player
            // 提前取出 controller：@Composable 调用不能出现在点击 lambda 里
            val pxController = com.rcmiku.music.LocalPlayerController.current.controller
            // 像素样式的「更多」菜单（复用项目现成的 PlayerMenuBottomSheet）
            var openPlayerBottomSheetPx by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(false)
            }
            // 像素样式的下载对话框（复用项目现成组件）
            var showDownloadDialogPx by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(false)
            }

            when (it) {
                FULL_PLAYER -> {
                    // 播放页配色：莫奈取色开启时用封面主色，关闭时用主题色（模糊背景两者都保留）
                    MaterialTheme(
                        colorScheme = playerColorScheme
                    ) {
                    // ── 像素播放器移植样式 ──
                    if (playerStyle == PlayerStyle.PIXEL_EXPRESSIVE) {
                        // 封面主色铺满 + 大封面 + 超大标题 + 三行控制卡片。
                        //
                        // 用**原始封面色**（artworkAccent）而不是 playerColorScheme.primary：
                        // 后者经过 withAccent 会被调亮/调暗，铺满整屏后就偏离了封面的观感。
                        // 文字颜色按封面色亮度自动选黑/白，保证对比度。
                        val accent = artworkAccent
                        val onAccent = if (artworkAccent.luminance() > 0.55f) {
                            androidx.compose.ui.graphics.Color.Black
                        } else {
                            androidx.compose.ui.graphics.Color.White
                        }
                        com.rcmiku.music.ui.components.PlayerExpressive(
                            mediaMetadata = mediaMetadata,
                            isPlaying = pxPlayer?.isPlaying == true,
                            player = pxPlayer,
                            mediaController = pxController,
                            onDownload = { showDownloadDialogPx = true },
                            shuffleEnabled = pxPlayer?.shuffleModeEnabled == true,
                            repeatMode = pxPlayer?.repeatMode ?: 0,
                            isLiked = false,
                            onBackPressed = {
                                show = MINI_PLAYER
                                onBackPressed()
                            },
                            onToggleShuffle = {
                                pxPlayer?.let {
                                    it.shuffleModeEnabled = !it.shuffleModeEnabled
                                }
                            },
                            onToggleRepeat = {
                                pxPlayer?.let {
                                    it.repeatMode = when (it.repeatMode) {
                                        androidx.media3.common.Player.REPEAT_MODE_OFF ->
                                            androidx.media3.common.Player.REPEAT_MODE_ALL
                                        androidx.media3.common.Player.REPEAT_MODE_ALL ->
                                            androidx.media3.common.Player.REPEAT_MODE_ONE
                                        else -> androidx.media3.common.Player.REPEAT_MODE_OFF
                                    }
                                }
                            },
                            onToggleLike = {
                                pxController?.sendCustomCommand(
                                    com.rcmiku.music.constants.MediaSessionConstants.CommandToggleLike,
                                    android.os.Bundle.EMPTY
                                )
                            },
                            onOpenComments = {
                                val song = pxPlayer?.currentMediaItem
                                navController.navigate(
                                    com.rcmiku.music.ui.navigation.CommentsNav(
                                        songId = song?.mediaId?.toLongOrNull() ?: 0L,
                                        songName = (mediaMetadata.extras?.getString("originalTitle") ?: mediaMetadata.title?.toString()).orEmpty(),
                                        artist = mediaMetadata.artist?.toString().orEmpty(),
                                        coverUrl = mediaMetadata.artworkUri?.toString().orEmpty(),
                                    )
                                )
                            },
                            onOpenLyrics = { show = LYRIC_VIEW },
                            onOpenQueue = { show = PLAY_QUEUE },
                            onOpenMore = { openPlayerBottomSheetPx = true },
                            imageModifier = Modifier.sharedElement(
                                state = rememberSharedContentState(
                                    key = mediaMetadata.artist?.toString().orEmpty()
                                ),
                                animatedVisibilityScope = this,
                                // ★ 关键：转场期间按「圆角矩形」裁剪，不要跟随父容器。
                                //   迷你条封面是 16dp 圆角、播放页是 20~24dp，
                                //   形状不同会在这两层之间插值 —— 表现就是
                                //   「封面先被裁成圆形，再变回方形」（用户实测，所有播放页都有）。
                                clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(24.dp)),
                                placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                                boundsTransform = AlbumArtBoundsTransform,
                            ),
                            modifier = Modifier.sharedBounds(
                                sharedContentState = rememberSharedContentState(
                                    key = "container"
                                ),
                                animatedVisibilityScope = this,
                                placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                                boundsTransform = AlbumArtBoundsTransform,
                                enter = fadeIn(
                                    tweenEnter(delayMillis = DURATION_EXIT_SHORT)
                                ),
                                exit = fadeOut(
                                    tweenExit(durationMillis = DURATION_EXIT_SHORT)
                                )
                            ),
                            artworkAccent = accent,
                            onArtworkAccent = onAccent,
                        )
                    } else if (playerStyle == PlayerStyle.PIXEL_CLASSIC) {
                        // 与 EXPRESSIVE 用同一套取色：原始封面色 + 亮度对比
                        val cAccent = artworkAccent
                        val cOnAccent = if (artworkAccent.luminance() > 0.55f) {
                            androidx.compose.ui.graphics.Color.Black
                        } else {
                            androidx.compose.ui.graphics.Color.White
                        }
                        com.rcmiku.music.ui.components.PlayerClassic(
                            mediaMetadata = mediaMetadata,
                            isPlaying = pxPlayer?.isPlaying == true,
                            player = pxPlayer,
                            mediaController = pxController,
                            onDownload = { showDownloadDialogPx = true },
                            shuffleEnabled = pxPlayer?.shuffleModeEnabled == true,
                            repeatMode = pxPlayer?.repeatMode ?: 0,
                            isLiked = false,
                            onBackPressed = {
                                show = MINI_PLAYER
                                onBackPressed()
                            },
                            onToggleShuffle = {
                                pxPlayer?.let {
                                    it.shuffleModeEnabled = !it.shuffleModeEnabled
                                }
                            },
                            onToggleRepeat = {
                                pxPlayer?.let {
                                    it.repeatMode = when (it.repeatMode) {
                                        androidx.media3.common.Player.REPEAT_MODE_OFF ->
                                            androidx.media3.common.Player.REPEAT_MODE_ALL
                                        androidx.media3.common.Player.REPEAT_MODE_ALL ->
                                            androidx.media3.common.Player.REPEAT_MODE_ONE
                                        else -> androidx.media3.common.Player.REPEAT_MODE_OFF
                                    }
                                }
                            },
                            onToggleLike = {
                                pxController?.sendCustomCommand(
                                    com.rcmiku.music.constants.MediaSessionConstants.CommandToggleLike,
                                    android.os.Bundle.EMPTY
                                )
                            },
                            onOpenComments = {
                                val song = pxPlayer?.currentMediaItem
                                navController.navigate(
                                    com.rcmiku.music.ui.navigation.CommentsNav(
                                        songId = song?.mediaId?.toLongOrNull() ?: 0L,
                                        songName = (mediaMetadata.extras?.getString("originalTitle") ?: mediaMetadata.title?.toString()).orEmpty(),
                                        artist = mediaMetadata.artist?.toString().orEmpty(),
                                        coverUrl = mediaMetadata.artworkUri?.toString().orEmpty(),
                                    )
                                )
                            },
                            onOpenLyrics = { show = LYRIC_VIEW },
                            onOpenQueue = { show = PLAY_QUEUE },
                            onOpenMore = { openPlayerBottomSheetPx = true },
                            imageModifier = Modifier.sharedElement(
                                state = rememberSharedContentState(
                                    key = mediaMetadata.artist?.toString().orEmpty()
                                ),
                                animatedVisibilityScope = this,
                                // ★ 关键：转场期间按「圆角矩形」裁剪，不要跟随父容器。
                                //   迷你条封面是 16dp 圆角、播放页是 20~24dp，
                                //   形状不同会在这两层之间插值 —— 表现就是
                                //   「封面先被裁成圆形，再变回方形」（用户实测，所有播放页都有）。
                                clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(24.dp)),
                                placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                                boundsTransform = AlbumArtBoundsTransform,
                            ),
                            modifier = Modifier.sharedBounds(
                                sharedContentState = rememberSharedContentState(
                                    key = "container"
                                ),
                                animatedVisibilityScope = this,
                                placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                                boundsTransform = AlbumArtBoundsTransform,
                                enter = fadeIn(
                                    tweenEnter(delayMillis = DURATION_EXIT_SHORT)
                                ),
                                exit = fadeOut(
                                    tweenExit(durationMillis = DURATION_EXIT_SHORT)
                                )
                            ),
                            artworkAccent = cAccent,
                            onArtworkAccent = cOnAccent,
                        )
                    } else if (playerStyle == PlayerStyle.COLOR_BLOCK) {
                        PlayerColorBlock(
                            mediaMetadata = mediaMetadata,
                            position = position,
                            duration = duration,
                            imageModifier = Modifier.sharedElement(
                                state = rememberSharedContentState(
                                    key = mediaMetadata.artist?.toString().orEmpty()
                                ),
                                animatedVisibilityScope = this,
                                // ★ 关键：转场期间按「圆角矩形」裁剪，不要跟随父容器。
                                //   迷你条封面是 16dp 圆角、播放页是 20~24dp，
                                //   形状不同会在这两层之间插值 —— 表现就是
                                //   「封面先被裁成圆形，再变回方形」（用户实测，所有播放页都有）。
                                clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(24.dp)),
                                placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                                boundsTransform = AlbumArtBoundsTransform,
                            ),
                            modifier = Modifier.sharedBounds(
                                sharedContentState = rememberSharedContentState(
                                    key = "container"
                                ),
                                animatedVisibilityScope = this,
                                placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                                boundsTransform = AlbumArtBoundsTransform,
                                enter = fadeIn(
                                    tweenEnter(delayMillis = DURATION_EXIT_SHORT)
                                ),
                                exit = fadeOut(
                                    tweenExit(durationMillis = DURATION_EXIT_SHORT)
                                )
                            ),
                            onBackPressed = {
                                show = MINI_PLAYER
                                onBackPressed()
                            },
                            onOpenLyric = { show = LYRIC_VIEW },
                            onOpenQueue = { show = PLAY_QUEUE },
                            onPositionUpdate = { position -> onPositionUpdate(position) },
                            navController = navController
                        )
                    } else if (playerStyle == PlayerStyle.MIUIX) {
                        PlayerMiuix(
                            mediaMetadata = mediaMetadata,
                            position = position,
                            duration = duration,
                            imageModifier = Modifier.sharedElement(
                                state = rememberSharedContentState(
                                    key = mediaMetadata.artist?.toString().orEmpty()
                                ),
                                animatedVisibilityScope = this,
                                // ★ 关键：转场期间按「圆角矩形」裁剪，不要跟随父容器。
                                //   迷你条封面是 16dp 圆角、播放页是 20~24dp，
                                //   形状不同会在这两层之间插值 —— 表现就是
                                //   「封面先被裁成圆形，再变回方形」（用户实测，所有播放页都有）。
                                clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(24.dp)),
                                placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                                boundsTransform = AlbumArtBoundsTransform,
                            ),
                            modifier = Modifier.sharedBounds(
                                sharedContentState = rememberSharedContentState(
                                    key = "container"
                                ),
                                animatedVisibilityScope = this,
                                placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                                boundsTransform = AlbumArtBoundsTransform,
                                enter = fadeIn(
                                    tweenEnter(delayMillis = DURATION_EXIT_SHORT)
                                ),
                                exit = fadeOut(
                                    tweenExit(durationMillis = DURATION_EXIT_SHORT)
                                )
                            ),
                            onBackPressed = {
                                show = MINI_PLAYER
                                onBackPressed()
                            },
                            onOpenLyric = { show = LYRIC_VIEW },
                            onOpenQueue = { show = PLAY_QUEUE },
                            onPositionUpdate = { position -> onPositionUpdate(position) },
                            navController = navController
                        )
                    } else {
                    Player(
                        navController = navController,
                        mediaMetadata = mediaMetadata,
                        duration = duration,
                        position = position,
                        imageModifier = Modifier.sharedElement(
                            state = rememberSharedContentState(
                                key = mediaMetadata.artist?.toString().orEmpty()
                            ),
                            animatedVisibilityScope = this,
                            placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                            boundsTransform = AlbumArtBoundsTransform,
                        ),
                        modifier = Modifier.sharedBounds(
                            sharedContentState = rememberSharedContentState(
                                key = "container"
                            ),
                            animatedVisibilityScope = this,
                            placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                            boundsTransform = AlbumArtBoundsTransform,
                            enter = fadeIn(
                                tweenEnter(delayMillis = DURATION_EXIT_SHORT)
                            ),
                            exit = fadeOut(
                                tweenExit(durationMillis = DURATION_EXIT_SHORT)
                            )
                        ),
                        onBackPressed = {
                            show = MINI_PLAYER
                            onBackPressed()
                        }, onClick = {
                            show = LYRIC_VIEW
                        },
                        onContainerClick = {
                            show = PLAY_QUEUE
                        },
                        onPositionUpdate = { position ->
                            onPositionUpdate(position)
                        }
                    )
                    }
                    }
                }

                PLAY_QUEUE -> {
                    PlayerQueue(
                        mediaMetadata = mediaMetadata,
                        imageModifier = Modifier.sharedElement(
                            state = rememberSharedContentState(
                                key = mediaMetadata.artist?.toString().orEmpty()
                            ),
                            animatedVisibilityScope = this,
                            placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                            boundsTransform = AlbumArtBoundsTransform,
                        ),
                        modifier = Modifier.sharedBounds(
                            sharedContentState = rememberSharedContentState(
                                key = "container"
                            ),
                            animatedVisibilityScope = this,
                            placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                            boundsTransform = AlbumArtBoundsTransform,
                            enter = fadeIn(
                                tweenEnter(delayMillis = DURATION_EXIT_SHORT)
                            ),
                            exit = fadeOut(
                                tweenExit(durationMillis = DURATION_EXIT_SHORT)
                            )
                        ),
                        onBackPressed = { show = FULL_PLAYER },
                    )
                }

                LYRIC_VIEW -> {
                    // 歌词页同样应用莫奈取色（当前行/其它行/进度点等都取自配色方案）
                    MaterialTheme(
                        colorScheme = playerColorScheme
                    ) {
                    Lyric(
                        positionProvider = positionProvider,
                        mediaMetadata = mediaMetadata,
                        imageModifier = Modifier.sharedElement(
                            state = rememberSharedContentState(
                                key = mediaMetadata.artist?.toString().orEmpty()
                            ),
                            animatedVisibilityScope = this,
                            placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                            boundsTransform = AlbumArtBoundsTransform,
                        ),
                        modifier = Modifier.sharedBounds(
                            sharedContentState = rememberSharedContentState(
                                key = "container"
                            ),
                            animatedVisibilityScope = this,
                            placeHolderSize = SharedTransitionScope.PlaceHolderSize.animatedSize,
                            boundsTransform = AlbumArtBoundsTransform,
                            enter = fadeIn(
                                tweenEnter(delayMillis = DURATION_EXIT_SHORT)
                            ),
                            exit = fadeOut(
                                tweenExit(durationMillis = DURATION_EXIT_SHORT)
                            )
                        ),
                        onBackPressed = { show = FULL_PLAYER },
                    )
                    }
                }

                else -> {
                    // 转场裁剪形状：悬浮模式下用与迷你条一致的圆角（不能用百分比圆角，
                    // 否则转场终点是整屏播放页时会被裁成胶囊、切掉上下内容）。
                    // 非悬浮模式保持矩形裁剪（原版扁平长条本来就没有圆角）。
                    // 用 remember 包住，避免每次重组都重建 OverlayClip。
                    val miniPlayerOverlayClip = remember(floatingStyle, isMiuix) {
                        OverlayClip(
                            if (floatingStyle) miniPlayerOverlayShape(isMiuix)
                            else androidx.compose.ui.graphics.RectangleShape
                        )
                    }
                    MiniPlayer(
                        floatingStyle = floatingStyle,
                        frosted = frosted,
                        hazeState = hazeState,
                        mediaMetadata = mediaMetadata,
                        duration = duration,
                        position = position,
                        onClick = {
                            show = FULL_PLAYER
                            onClick()
                        },
                        imageModifier = Modifier.sharedElement(
                            state = rememberSharedContentState(
                                key = mediaMetadata.artist?.toString().orEmpty()
                            ),
                            animatedVisibilityScope = this,
                            placeHolderSize = { contentSize: IntSize, animatedSize: IntSize ->
                                IntSize(contentSize.width, animatedSize.height)
                            },
                            boundsTransform = AlbumArtBoundsTransform,
                        ),
                        modifier = Modifier.sharedBounds(
                            sharedContentState = rememberSharedContentState(
                                key = "container"
                            ),
                            animatedVisibilityScope = this,
                            placeHolderSize = SharedTransitionScope.PlaceHolderSize.contentSize,
                            boundsTransform = AlbumArtBoundsTransform,
                            // ★ 修复「悬浮胶囊模式下点迷你条会露出直角」：
                            //   sharedBounds 在转场期间会把内容画到 overlay 上，而它的
                            //   clipInOverlayDuringTransition 默认是 ParentClip —— 按**父容器矩形**
                            //   裁剪。迷你条本身是胶囊/大圆角矩形，圆角一旦被矩形裁掉，
                            //   动画过程中四角就会戳出直角（点一下开始形变时最明显）。
                            //   这里显式用与卡片一致的形状裁剪，圆角在转场全程保持。
                            clipInOverlayDuringTransition = miniPlayerOverlayClip,
                            enter = fadeIn(
                                tweenEnter(delayMillis = DURATION_EXIT)
                            ),
                            exit = fadeOut(
                                tweenExit(durationMillis = DURATION_EXIT_SHORT)
                            )
                        ),
                    )
                }
            }
        // 像素样式的歌曲菜单（复用现有组件）
        if (openPlayerBottomSheetPx) {
            val songJson = mediaMetadata.extras?.getString("song")
            val song = songJson?.let {
                runCatching {
                    kotlinx.serialization.json.Json.decodeFromString(
                        com.rcmiku.ncmapi.model.Song.serializer(), it
                    )
                }.getOrNull()
            }
            com.rcmiku.music.ui.components.PlayerMenuBottomSheet(
                currentSong = song,
                openBottomSheet = openPlayerBottomSheetPx,
                onDismiss = { openPlayerBottomSheetPx = false },
                navController = navController,
            )
        }
        // 像素样式的下载对话框
        if (showDownloadDialogPx) {
            val songJson = mediaMetadata.extras?.getString("song")
            val song = songJson?.let {
                runCatching {
                    kotlinx.serialization.json.Json.decodeFromString(
                        com.rcmiku.ncmapi.model.Song.serializer(), it
                    )
                }.getOrNull()
            }
            com.rcmiku.music.ui.components.DownloadQualityDialog(
                songId = song?.id ?: 0L,
                title = mediaMetadata.title?.toString().orEmpty(),
                artist = mediaMetadata.artist?.toString().orEmpty(),
                coverUrl = mediaMetadata.artworkUri?.toString(),
                onDismiss = { showDownloadDialogPx = false },
            )
        }
    }
}
}
