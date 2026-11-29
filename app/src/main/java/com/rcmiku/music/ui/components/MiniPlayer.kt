package com.rcmiku.music.ui.components

import com.rcmiku.music.constants.miuixDp
import com.rcmiku.music.ui.theme.LocalIsMiuix
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.shadow
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.music.constants.BottomBarStyle
import com.rcmiku.music.constants.bottomBarStyleKey
import androidx.compose.runtime.getValue
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaMetadata
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.constants.MiniPlayerHeight
import com.rcmiku.music.constants.ThumbnailCornerRadius
import com.rcmiku.music.ui.icons.Pause
import com.rcmiku.music.ui.icons.PlayArrow
import com.rcmiku.music.ui.icons.SkipNext

/**
 * 迷你播放条卡片的形状。
 *
 * 单独抽成函数是为了让「共享转场」的 overlay 裁剪能用同一个形状：
 * sharedBounds 动画期间内容会被画到 overlay 上，而 overlay 默认按**父容器矩形**
 * 裁剪 —— 胶囊形的迷你条一旦被矩形裁剪，四角就会在动画中露出直角。
 * 因此转场裁剪必须与本形状保持一致（见 PlayerTransform）。
 *
 * 用参数而不是直接读 CompositionLocal，是为了能在 remember {} 里复用
 * （避免每次重组都重建 OverlayClip）。
 */
fun miniPlayerCardShape(isMiuix: Boolean): androidx.compose.ui.graphics.Shape =
    // MIUIX：HyperOS 的迷你播放条是圆角矩形，不是全圆胶囊
    if (isMiuix) RoundedCornerShape(miuixDp(16.dp, 18.dp))
    else RoundedCornerShape(percent = 50)

/**
 * 共享转场期间 overlay 使用的裁剪形状。
 *
 * 与 [miniPlayerCardShape] 的区别：这里**不能用 percent=50**。
 * overlay 的裁剪是按「当前动画边界」计算的，转场终点是全屏播放页 ——
 * 用百分比圆角会把整块全屏区域裁成胶囊，把播放页上下切掉。
 * 所以这里用固定半径（= 迷你条胶囊的半径，即高度的一半）：
 * 在迷你条尺寸下与胶囊完全一致，放大到全屏后退化为温和的大圆角，不会切内容。
 */
fun miniPlayerOverlayShape(isMiuix: Boolean): androidx.compose.ui.graphics.Shape =
    if (isMiuix) RoundedCornerShape(miuixDp(16.dp, 18.dp))
    else RoundedCornerShape(MiniPlayerHeight / 2)

/** 组合内便捷重载：自动读取当前外观。 */
@Composable
fun miniPlayerCardShape(): androidx.compose.ui.graphics.Shape =
    miniPlayerCardShape(LocalIsMiuix.current)

@Composable
fun MiniPlayer(
    mediaMetadata: MediaMetadata,
    position: Long,
    duration: Long,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier,
    /** 是否处于「悬浮底栏」模式：决定迷你条是否套卡片外观（圆角同步底栏胶囊） */
    floatingStyle: Boolean = false,
    /** 磨砂玻璃：与底栏联动（仅悬浮模式生效） */
    frosted: Boolean = false,
    /** 磨砂玻璃的模糊源（来自内容区 hazeSource）；为空时退化为纯半透明 */
    hazeState: dev.chrisbanes.haze.HazeState? = null,
    onClick: () -> Unit = {},
) {
    val mediaController = LocalPlayerController.current.controller
    val playerState = LocalPlayerState.current

    val showMiniPlayer =
        (playerState?.player?.mediaItemCount ?: 0) != 0

    // 卡片外观放在组件内部（而不是外层 MainScreen 的 Box）：转场时形态稳定，
    // 不会因 showPlayer 突变而瞬间掉形状。
    //
    // 「是否悬浮模式」由外层显式传参 —— 不再读 DataStore：
    //   之前读偏好一旦拿到非 floating 的值就直接不套卡片（表现为直角），
    //   而且无条件套卡片又会影响原版模式。
    if (showMiniPlayer) {
        // 内容（底部进度条 + 控制行）：两种形态共用
        val content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {
            LinearProgressIndicator(
                progress = { (position.toFloat() / duration).coerceIn(0f, 1f) },
                modifier = Modifier
                    // 悬浮胶囊模式下左右内缩：否则通栏的进度线两端会被
                    // 胶囊底部弧线切掉，看着像一条突兀的紫色横条。
                    // 原版扁平长条下保持原来的通栏样子。
                    .then(if (floatingStyle) Modifier.padding(horizontal = 22.dp) else Modifier)
                    .fillMaxWidth()
                    .height(3.dp)
                    .align(Alignment.BottomCenter),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    // 悬浮胶囊下封面要避开弧线，否则四角会被切
                    .then(
                        if (floatingStyle) Modifier.padding(start = 12.dp, end = 10.dp)
                        else Modifier.padding(end = 6.dp)
                    ),
            ) {
                Box(Modifier.weight(1f)) {
                    MiniMediaInfo(
                        floatingStyle = floatingStyle,
                        mediaMetadata = mediaMetadata,
                        modifier = Modifier.padding(horizontal = 6.dp),
                        imageModifier = imageModifier
                    )
                }

                IconButton(
                    enabled = true,
                    modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape),
                    onClick = {
                        if (playerState?.isPlaying == true)
                            mediaController?.pause()
                        else
                            mediaController?.play()
                    }
                ) {
                    Icon(
                        imageVector = if (playerState?.isPlaying == true) Pause else PlayArrow,
                        contentDescription = null
                    )
                }
                IconButton(
                    enabled = true,
                    modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape),
                    onClick = {
                        mediaController?.seekToNext()
                    }
                ) {
                    Icon(imageVector = SkipNext, contentDescription = null)
                }
            }
        }

        if (floatingStyle) {
            // ★★ 关键：Surface 必须是**最外层**，绝对不要把调用方 modifier 传给它。
            //
            //   M3 的 Surface 内部实现是 Box(modifier.surface(shape, ...))，
            //   也就是「先应用传入的 modifier，再 clip(shape)」。
            //   而调用方 modifier 里带着 sharedBounds —— 它的 OverlayClip 默认是
            //   「父容器矩形」，一旦它位于最外层，最终可见形状就是**矩形**，
            //   里面的胶囊裁剪白做 → 表现就是四角出现直角并戳出。
            //
            //   现在：Surface(胶囊) 在最外 → 形状由胶囊决定；
            //       调用方 modifier 落到内层 → 矩形裁剪只能作用在内部内容上，不可见。
            //
            // 磨砂（frosted）时复用 FrostedSurface：它同样把 shape 放在最外层，
            // 且它的 modifier 参数默认是 Modifier（不接调用方 modifier），
            // 因此上面这条约束依旧成立。
            val cardShape = miniPlayerCardShape()
            if (frosted) {
                FrostedSurface(
                    shape = cardShape,
                    hazeState = hazeState,
                    // 与底栏保持一致的通透度（0.62 / 0.78）。
                    //
                    // 调参历史：原来 0.76/0.92 太实，像一块灰板把内容挡住；
                    // 试过 0.18/0.30 又太透，歌名/歌手看不清（用户截图确认）。
                    // 最终对齐底栏的默认值 —— 两者观感统一，既能看见内容透过，
                    // 又保证文字可读。
                    topAlpha = 0.62f,
                    bottomAlpha = 0.78f
                ) {
                    Box(
                        modifier = Modifier
                            // ★ height 必须在 clickable 之前：
                            //   否则 clickable 的触控区域按未受限的父约束测量，
                            //   内部 align(BottomCenter) 的进度条会被顶到最上面（用户实测）。
                            .height(MiniPlayerHeight)
                            .then(modifier)
                            .fillMaxWidth()
                            .focusable()
                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .clickable { onClick() }
                    ) { content() }
                }
            } else {
                Surface(
                    shape = cardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 3.dp,
                    shadowElevation = 8.dp
                ) {
                    Box(
                        modifier = Modifier
                            // ★ height 必须在 clickable 之前：
                            //   否则 clickable 的触控区域按未受限的父约束测量，
                            //   内部 align(BottomCenter) 的进度条会被顶到最上面（用户实测）。
                            .height(MiniPlayerHeight)
                            .then(modifier)
                            .fillMaxWidth()
                            .focusable()
                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .clickable { onClick() }
                    ) { content() }
                }
            }
        } else {
            // 原版底栏：保持原来的扁平长条，不加任何卡片外观
            Box(
                modifier = Modifier
                    // ★ height 必须在 clickable 之前（同上面两个分支）：
                    //   否则 clickable 的触控区按未受限的父约束测量，
                    //   内部 align(BottomCenter) 的进度条会被顶到最上面。
                    //   这一处之前漏改了，导致「MIUIX + 原版底栏」下进度条不在最底部。
                    .height(MiniPlayerHeight)
                    .then(modifier)
                    .fillMaxWidth()
                    .focusable()
                    .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .clickable { onClick() }
            ) { content() }
        }
    }
}

@Composable
fun MiniMediaInfo(
    mediaMetadata: MediaMetadata,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier,
    /** 悬浮胶囊模式下封面要更大圆角（避开胶囊弧线，视觉也更协调） */
    floatingStyle: Boolean = false,
) {

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        Box(modifier = Modifier) {
            AsyncImage(
                model = mediaMetadata.artworkUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = imageModifier
                    .size(48.dp)
                    // ★ 必须用 clip() 而不是 graphicsLayer(shape, clip=true)：
                    //   共享元素转场时 graphicsLayer 的形状会跟着变换一起插值，
                    //   而播放页封面用的是 clip()，两种裁剪机制不兼容 ——
                    //   表现就是「封面先被裁成圆形再变方形」（用户实测，所有播放页都能复现）。
                    //   统一成 clip(RoundedCornerShape(24.dp))，与播放页完全一致，
                    //   转场过程中形状不变。
                    .clip(RoundedCornerShape(24.dp))
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 6.dp)
        ) {
            // 优先用原始歌名：开启「对外广播歌词」后 title 会被替换成当前歌词行，
            // 而迷你条应该始终显示歌名（用户反馈广播范围太广）。
            (mediaMetadata.extras?.getString("originalTitle") ?: mediaMetadata.title?.toString())?.let {
                Text(
                    text = it.toString(),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.basicMarquee(iterations = 1)
                )
            }
            mediaMetadata.artist?.let {
                Text(
                    text = it.toString(),
                    color = MaterialTheme.colorScheme.secondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.basicMarquee(iterations = 1)
                )
            }
        }
    }
}
