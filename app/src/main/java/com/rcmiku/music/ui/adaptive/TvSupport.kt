package com.rcmiku.music.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp

/*
 * ── 电视（D-pad / 遥控器）适配 ─────────────────────────────────────────
 *
 * 电视端与手机最大的差别不是屏幕大小，而是**唯一的输入设备是方向键 + 确认键**：
 *   · 没有触摸，所有可点元素必须能通过焦点获得并激活；
 *   · 必须有清晰的「当前焦点在哪」视觉反馈，否则用户会迷路；
 *   · 返回键要能退出播放页 / 关闭弹层。
 *
 * 这里不引入 androidx.tv（那会带来又一串版本约束），
 * 只用 Compose 自带的 focus 系统实现同样的效果。
 * ────────────────────────────────────────────────────────────────────
 */

/** 当前是否处于电视（D-pad）操作模式。 */
val LocalIsTvMode = staticCompositionLocalOf { false }

/**
 * 电视模式下给可点击元素加「焦点描边」。
 *
 * 用法：`Modifier.tvFocusBorder(shape)` —— 手机模式下它什么也不做（零开销）。
 *
 * 为什么用 border 而不是 scale 放大：电视上放大相邻元素会互相挤压，
 * 而描边只影响自身绘制，不会引起重新布局。
 */
@Composable
fun Modifier.tvFocusBorder(
    shape: RoundedCornerShape = RoundedCornerShape(12.dp),
    color: Color = MaterialTheme.colorScheme.primary,
    width: androidx.compose.ui.unit.Dp = 2.dp,
): Modifier {
    if (!LocalIsTvMode.current) return this
    var focused by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { focused = it.isFocused }
        .then(
            if (focused) {
                Modifier.border(width, color, shape)
            } else {
                Modifier
            }
        )
}

/**
 * 电视模式的根容器。
 *
 * 作用：
 *   1. 提供 [LocalIsTvMode]（各组件据此决定要不要画焦点框）；
 *   2. 挂一个**可聚焦的根节点**并在进入时自动请求焦点 ——
 *      电视上如果初始没有任何焦点，第一次按方向键是「无响应」的，
 *      用户会以为应用卡死；
 *   3. 处理遥控器按键：返回键关闭播放页 / 播放键控制播放。
 *
 * @param onBack D-pad 返回键
 * @param onPlayPause 遥控器播放/暂停键（KEYCODE_MEDIA_PLAY_PAUSE 等）
 */
@Composable
fun TvFocusRoot(
    enabled: Boolean,
    onBack: (() -> Unit)? = null,
    onPlayPause: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        CompositionLocalProvider(LocalIsTvMode provides false) { content() }
        return
    }

    CompositionLocalProvider(LocalIsTvMode provides true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // ★ 这里**不能** focusable()。
                //   之前根节点自己抢焦点，但它不是任何可见控件 —— 结果就是
                //   「进入界面看不到焦点框，必须按一次确定键焦点才逃逸到真实控件」。

                //   现在改成：根节点只做按键拦截（onKeyEvent 不要求可聚焦），
                //   焦点由下方的 FocusFirstChild 主动派发给第一个可聚焦子元素。
                .onPreviewKeyEvent { event ->
                    // 整个按键处理包在 runCatching 里：这段位于按键分发最前端，
                    // 抛异常就是「按一下遥控器直接崩」。
                    runCatching {
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        // 只用 Back 一个键：它在所有 Compose 版本里都存在。
                        // （MediaPlay 等媒体键常量在部分版本缺失，引用会 NoSuchFieldError；
                        //   遥控器播放键改为在 MainActivity.onKeyDown 里处理，更稳。）
                        if (event.key == Key.Back) {
                            if (onBack != null) { onBack(); true } else false
                        } else false
                    }.getOrDefault(false)
                }
        ) {
            // 进入界面后主动把焦点派给第一个可聚焦控件，用户第一眼就能看到焦点框
            FocusFirstChild()
            content()
            // ★ 全局焦点描边：覆盖在所有内容之上，跟着焦点走。
            //   有了它，任何可聚焦元素（不管有没有单独加 tvFocusOutline）
            //   都会有明确的外框 —— 用户不用再猜焦点在哪。
            TvGlobalFocusRing()
        }
    }
}

/**
 * 电视端**首次进入就显示焦点**。
 *
 * 做法：用一个零尺寸的哨兵节点请求焦点，系统会自动把焦点下发给
 * 布局树里第一个可聚焦元素 —— 这样用户不需要先按一次确定键。
 *
 * 为什么不能只靠「根节点 focusable」：根节点本身没有视觉表现，
 * 焦点停在它上面时用户看不到任何提示（这正是之前的 bug）。
 */
@Composable
private fun FocusFirstChild() {
    val requester = remember { FocusRequester() }
    val rootView = androidx.compose.ui.platform.LocalView.current

    androidx.compose.runtime.LaunchedEffect(Unit) {
        // 延迟一帧：等真实内容完成布局，否则能找到的只有自己
        kotlinx.coroutines.delay(120)
        runCatching { requester.requestFocus() }
    }

    // ★ 焦点兜底：页面切换/弹层关闭后，原来的聚焦节点可能已从树上移除，
    //   焦点会「凭空消失」—— 用户按方向键毫无反应（正是你反馈的现象）。
    //   这里监听整棵视图树的焦点变化：一旦检测到「没有任何视图持有焦点」，
    //   就把焦点重新拉回第一个可聚焦元素。
    androidx.compose.runtime.DisposableEffect(rootView) {
        val listener = android.view.ViewTreeObserver.OnGlobalFocusChangeListener { _, newFocus ->
            if (newFocus == null) {
                rootView.postDelayed({
                    if (rootView.findFocus() == null) {
                        runCatching { requester.requestFocus() }
                    }
                }, 80)
            }
        }
        rootView.viewTreeObserver.addOnGlobalFocusChangeListener(listener)
        onDispose {
            runCatching { rootView.viewTreeObserver.removeOnGlobalFocusChangeListener(listener) }
        }
    }

    Box(
        modifier = Modifier
            .size(1.dp)
            .focusRequester(requester)
            .focusable()
    )
}

/**
 * 电视端可点击行的高亮底衬。
 *
 * 电视上整行高亮比小面积描边更好辨认（10 英尺外看不清细边框）。
 */
@Composable
fun Modifier.tvRowHighlight(
    shape: RoundedCornerShape = RoundedCornerShape(12.dp),
): Modifier {
    if (!LocalIsTvMode.current) return this
    var focused by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { focused = it.isFocused }
        .clip(shape)
        .background(
            // 电视上离得远：底色要更亮才看得出「当前在哪一行」
            if (focused) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
            else Color.Transparent
        )
        .then(
            // 描边从 2dp 加粗到 3dp：10 英尺外 2dp 几乎看不见
            if (focused) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape)
            else Modifier
        )
}

/**
 * 电视端给**圆形按钮**加焦点描边（胶囊形，与按钮本身的形状吻合）。
 *
 * 与 [tvFocusBorder] 的区别只是默认形状：这个默认全圆角，给播放控制那种圆按钮用。
 */
@Composable
fun Modifier.tvButtonFocus(): Modifier = this.tvFocusBorder(RoundedCornerShape(50))


/**
 * 电视端：给**一个区域内的所有可聚焦按钮**套统一的焦点框。
 *
 * 为什么不在每个 IconButton 上手动加：
 *   播放页有 10+ 个按钮、设置页有几十行，逐个加既啰嗦又容易漏
 *   （之前就是漏到只剩 3 处有焦点）。这里用 CompositionLocal 一次性
 *   把「当前处于电视模式」传给子树，按钮自己按需读取即可。
 *
 * 用法：把它套在播放页/列表页的根容器外层；
 * 内部用 [TvFocusRing] 包住需要高亮的按钮。
 */
@Composable
fun TvFocusRing(
    shape: RoundedCornerShape = RoundedCornerShape(50),
    content: @Composable () -> Unit,
) {
    if (!LocalIsTvMode.current) {
        content()
        return
    }
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .clip(shape)
            .onFocusChanged { focused = it.isFocused }
            .then(
                if (focused) Modifier.border(3.5.dp, MaterialTheme.colorScheme.primary, shape)
                else Modifier
            )
    ) {
        content()
    }
}


/**
 * 电视端：一个**轻量、通用**的焦点描边，可以挂到任何可聚焦元素上。
 *
 * 与 [tvRowHighlight] 的区别：
 *   · 不改变底色（避免影响原本的配色/选中态）
 *   · 只画一圈明确的描边 —— 用户反馈「只加深颜色分不清在哪」，
 *     真正让他一眼找到的是**框**，而不是背景色深浅。
 *
 * 与 [tvFocusBorder] 的区别：那个用 primary 色画细框，这个是
 * **双层描边**（外圈深色 + 内圈亮色），在浅色和深色背景上都醒目。
 */
@Composable
fun Modifier.tvFocusOutline(
    shape: Shape = RoundedCornerShape(12.dp),
    width: androidx.compose.ui.unit.Dp = 3.dp,
): Modifier {
    if (!LocalIsTvMode.current) return this
    var focused by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { focused = it.isFocused }
        .then(
            if (focused) {
                // 外圈用高对比色勾轮廓，内圈用主色提亮 —— 单色描边在
                // 同色系背景（例如主色卡片）上会糊掉。
                Modifier
                    .border(width, MaterialTheme.colorScheme.primary, shape)
                    .border(
                        (width - 1.dp).coerceAtLeast(1.dp),
                        MaterialTheme.colorScheme.surface,
                        shape
                    )
            } else Modifier
        )
}



/**
 * 电视端**全局焦点描边**：一次接入，全应用所有可聚焦元素自动带框。
 *
 * 为什么不能逐个加 [tvFocusOutline]：
 *   全项目 260+ 个可点击元素，逐个加必然漏（实测只覆盖了 10 处）。
 *   用户要的是「不管焦点走到哪都能一眼看到框」。
 *
 * 实现：监听整棵 View 树的焦点变化 → 取当前焦点 View 的可见矩形
 * → 在最上层画**不拦截输入**的描边层。业务代码零改动。
 */
@Composable
fun TvGlobalFocusRing() {
    if (!LocalIsTvMode.current) return
    val rootView = androidx.compose.ui.platform.LocalView.current
    var rect by remember { mutableStateOf<android.graphics.Rect?>(null) }

    androidx.compose.runtime.DisposableEffect(rootView) {
        val visible = android.graphics.Rect()
        val rootLoc = IntArray(2)
        val listener = android.view.ViewTreeObserver.OnGlobalFocusChangeListener { _, newFocus ->
            rect = runCatching {
                if (newFocus == null) null
                else if (!newFocus.getGlobalVisibleRect(visible)) null
                else {
                    rootView.getLocationInWindow(rootLoc)
                    android.graphics.Rect(
                        visible.left - rootLoc[0],
                        visible.top - rootLoc[1],
                        visible.right - rootLoc[0],
                        visible.bottom - rootLoc[1]
                    ).takeIf { it.width() > 1 && it.height() > 1 }
                }
            }.getOrNull()
        }
        rootView.viewTreeObserver.addOnGlobalFocusChangeListener(listener)
        onDispose {
            runCatching { rootView.viewTreeObserver.removeOnGlobalFocusChangeListener(listener) }
        }
    }

    val r = rect ?: return
    val primary = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface

    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
        val strokeOuter = 3.dp.toPx() * 2
        val strokeInner = 3.dp.toPx()
        val cornerPx = 12.dp.toPx()

        // 直接画两个圆角矩形描边（比 createOutline 简单，且不依赖 layoutDirection）
        drawRoundRect(
            color = primary,
            topLeft = androidx.compose.ui.geometry.Offset(r.left.toFloat(), r.top.toFloat()),
            size = androidx.compose.ui.geometry.Size(r.width().toFloat(), r.height().toFloat()),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(cornerPx, cornerPx),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeOuter)
        )
        drawRoundRect(
            color = surfaceColor,
            topLeft = androidx.compose.ui.geometry.Offset(r.left.toFloat(), r.top.toFloat()),
            size = androidx.compose.ui.geometry.Size(r.width().toFloat(), r.height().toFloat()),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(cornerPx, cornerPx),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeInner)
        )
    }
}
