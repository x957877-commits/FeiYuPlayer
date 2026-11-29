package com.rcmiku.music.ui.screen

import com.rcmiku.music.constants.SmallCornerRadius
import com.rcmiku.music.constants.miuixDp
import android.os.Build
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.ui.components.NavigationTitle
import com.rcmiku.music.ui.icons.Comment
import com.rcmiku.music.ui.icons.Favorite
import com.rcmiku.music.ui.icons.FavoriteFill
import com.rcmiku.music.viewModel.CommentViewModel
import kotlinx.coroutines.launch
import com.rcmiku.ncmapi.model.Comment as CommentItem

/**
 * 歌曲评论页：看评论 / 看回复 / 发评论 / 回复 / 点赞。
 * 读接口无需登录；发评论、回复、点赞需要登录网易云账号（未登录会提示）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentScreen(
    navController: NavHostController,
    commentViewModel: CommentViewModel = hiltViewModel()
) {
    val hot by commentViewModel.hot.collectAsState()
    val comments by commentViewModel.comments.collectAsState()
    val total by commentViewModel.total.collectAsState()
    val loading by commentViewModel.loading.collectAsState()
    val error by commentViewModel.error.collectAsState()
    val replies by commentViewModel.replies.collectAsState()
    val replyMore by commentViewModel.replyMore.collectAsState()
    val replyLoading by commentViewModel.replyLoading.collectAsState()
    val message by commentViewModel.message.collectAsState()
    val sending by commentViewModel.sending.collectAsState()

    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }

    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(nearEnd, comments.size) {
        if (nearEnd) commentViewModel.loadMore()
    }
    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            commentViewModel.consumeMessage()
        }
    }

    Scaffold(
        snackbarHost = {
            com.rcmiku.music.ui.components.FloatingSafeSnackbarHost(snackbarHostState)
        },
        topBar = {
            TopAppBar(
                title = { Text(if (total > 0) "评论 $total" else "评论") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                }
            )
        },
        bottomBar = {
            // 输入栏贴在页面底部。
            // 迷你播放条会由 MainScreen 抬到**输入栏上方**（评论页专用分支）。
            CommentInputBar(
                value = input,
                onValueChange = { input = it },
                replyTo = commentViewModel.replyTarget,
                sending = sending,
                onCancelReply = { commentViewModel.updateReplyTarget(null) },
                onSend = {
                    commentViewModel.send(input)
                    input = ""
                }
            )
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            // 列表底部让位（滚动余量，避免最后一条被迷你条压住）
            contentPadding = PaddingValues(
                bottom = 16.dp +
                    com.rcmiku.music.ui.components.LocalFloatingNavContentPadding.current
            )
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = miuixDp(12.dp, 16.dp), vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!commentViewModel.coverUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = commentViewModel.coverUrl,
                            contentDescription = null,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(MaterialTheme.shapes.small)
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = commentViewModel.songName.ifBlank { "当前歌曲" },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = commentViewModel.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (hot.isNotEmpty()) {
                item { NavigationTitle(title = "精彩评论") }
                items(hot, key = { "hot-${it.commentId}" }) { comment ->
                    CommentRow(
                        comment = comment,
                        replies = replies[comment.commentId],
                        replyLoading = comment.commentId in replyLoading,
                        hasMoreReplies = replyMore[comment.commentId]?.second == true,
                        onLike = { commentViewModel.toggleLike(comment) },
                        onReply = { commentViewModel.updateReplyTarget(comment) },
                        onToggleReplies = { commentViewModel.loadReplies(comment) },
                        onLoadMoreReplies = { commentViewModel.loadReplies(comment, loadMore = true) }
                    )
                }
            }
            if (comments.isNotEmpty()) {
                item { NavigationTitle(title = "最新评论") }
                items(comments, key = { "cmt-${it.commentId}" }) { comment ->
                    CommentRow(
                        comment = comment,
                        replies = replies[comment.commentId],
                        replyLoading = comment.commentId in replyLoading,
                        hasMoreReplies = replyMore[comment.commentId]?.second == true,
                        onLike = { commentViewModel.toggleLike(comment) },
                        onReply = { commentViewModel.updateReplyTarget(comment) },
                        onToggleReplies = { commentViewModel.loadReplies(comment) },
                        onLoadMoreReplies = { commentViewModel.loadReplies(comment, loadMore = true) }
                    )
                }
            }

            if (loading) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator(Modifier.size(22.dp)) }
                }
            } else if (error != null) {
                item {
                    Text(
                        text = error ?: "",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else if (comments.isEmpty() && hot.isEmpty()) {
                item {
                    Text(
                        text = "还没有评论，来抢沙发吧",
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentRow(
    comment: CommentItem,
    replies: List<CommentItem>?,
    replyLoading: Boolean,
    hasMoreReplies: Boolean,
    onLike: () -> Unit,
    onReply: () -> Unit,
    onToggleReplies: () -> Unit,
    onLoadMoreReplies: () -> Unit,
) {
    // ★ 楼层回复入口的判定只看 showFloorComment.replyCount（网易云给的楼层回复数）。
    //   绝不能用 beReplied 判断 —— beReplied 是「被引用的那条评论」（回复某人时带的引用），
    //   与楼层回复无关。实测：某条评论 replyCount=2 但楼层只有 1 条，且那条还是引用了别人。
    //   用 beReplied 判断，会让"只有引用、没有楼层"的评论也长出回复入口，点进去必然为空。
    val knownReplyCount = comment.showFloorComment?.replyCount
    // ★ 三种情况：
    //   有确切回复数且 >0  → 显示"查看全部 N 条回复"
    //   有确切回复数且 =0  → 确实没有楼层回复，不显示入口
    //   回复数未知(=null)  → 网易云在部分环境不返回该字段，此时【不能藏入口】，
    //                       否则用户永远点不到回复；显示不带数字的"查看回复"。
    val hasFloorReplies = (knownReplyCount ?: 0) > 0
    val showReplyEntry = hasFloorReplies || knownReplyCount == null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row {
            AsyncImage(
                model = comment.user.avatarUrl,
                contentDescription = null,
                modifier = Modifier.size(36.dp).clip(CircleShape)
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = comment.user.nickname.ifBlank { "网易云用户" },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = comment.timeStr.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(text = comment.content, style = MaterialTheme.typography.bodyMedium)

                // 操作行：点赞 / 回复
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .focusable()
                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .clickable(onClick = onLike)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (comment.liked) FavoriteFill else Favorite,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (comment.liked) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = comment.likedCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (comment.liked) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = "回复",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .focusable()
                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .clickable(onClick = onReply)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                // 引用块（beReplied）："被引用的那条评论"，是上下文，不是楼层回复。
                // 始终展示，且不再与回复入口混在一起。
                if (comment.beReplied.isNotEmpty()) {
                    comment.beReplied.forEach { preview ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(SmallCornerRadius))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(6.dp)
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "引用 · ${preview.user.nickname}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = preview.content,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                // 楼层回复区：只在确实存在楼层回复时才出现
                if (showReplyEntry) {
                    if (replies == null) {
                        Text(
                            text = when {
                                replyLoading -> "加载回复中…"
                                knownReplyCount != null -> "查看全部 $knownReplyCount 条回复"
                                else -> "查看回复"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable(enabled = !replyLoading, onClick = onToggleReplies)
                                .padding(vertical = 2.dp)
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(SmallCornerRadius))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            replies.forEach { reply ->
                                Row {
                                    AsyncImage(
                                        model = reply.user.avatarUrl,
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp).clip(CircleShape)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = reply.user.nickname,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(text = reply.content, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "收起回复",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .focusable()
                                        .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                        .clickable(onClick = onToggleReplies)
                                        .padding(vertical = 2.dp)
                                )
                                if (hasMoreReplies) {
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = if (replyLoading) "加载中…" else "加载更多回复",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .focusable()
                                            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                            .clickable(enabled = !replyLoading, onClick = onLoadMoreReplies)
                                            .padding(vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 是否需要自己补 IME（键盘）内边距。
 *
 * 背景：AndroidManifest 里是 windowSoftInputMode="adjustResize"。
 *   · API 34 及以下：键盘弹出时【窗口本身会缩放】，Scaffold 的 bottomBar
 *     已经被抬到键盘上方；此时再叠加 Modifier.imePadding() 就会“双重上推”
 *     —— 表现就是点评论框后整个输入框被顶到屏幕中间。
 *   · API 35（Android 15）起强制 edge-to-edge，adjustResize 不再缩放窗口，
 *     必须自己补 imePadding()，否则输入框会被键盘挡住。
 */
private val needsManualImePadding: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

@Composable
private fun CommentInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    replyTo: CommentItem?,
    sending: Boolean,
    onCancelReply: () -> Unit,
    onSend: () -> Unit,
) {
    Surface(
        // 半透明底：让滚动的评论从输入栏底下透出来，配合底层的列表形成层次。
        // 不透明度取 0.88 —— 太透会导致输入框文字和后面的评论糊在一起。
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (needsManualImePadding) Modifier.imePadding() else Modifier)
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            replyTo?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Comment,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "回复 @${it.user.nickname}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(onClick = onCancelReply, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "取消回复", modifier = Modifier.size(16.dp))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(if (replyTo != null) "回复…" else "写评论…") },
                    maxLines = 3,
                    shape = RoundedCornerShape(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    enabled = value.isNotBlank() && !sending,
                    onClick = onSend,
                    modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape),
                ) {
                    if (sending) CircularProgressIndicator(Modifier.size(18.dp))
                    else Icon(Icons.Default.Send, contentDescription = "发送")
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}
