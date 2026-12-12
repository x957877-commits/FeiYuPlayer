package com.rcmiku.music.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.rcmiku.music.data.chat.ChatMessage
import com.rcmiku.music.data.chat.ChatRepository
import kotlinx.coroutines.launch

/**
 * 与某个网易云用户的私信聊天页。
 *
 * 移植自像素播放器的 ChatScreen。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(navController: NavHostController, userId: Long) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var selfId by remember { mutableStateOf(0L) }
    var loading by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        loading = true
        selfId = ChatRepository.getSelfUserId().getOrNull() ?: 0L
        ChatRepository.getHistory(userId).fold(
            onSuccess = { messages = it; error = null },
            onFailure = { error = it.message?.take(120) ?: "加载失败" },
        )
        loading = false
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    LaunchedEffect(userId) { reload() }

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || sending) return
        sending = true
        input = ""
        // 乐观插入
        val optimistic = ChatMessage(
            id = -System.currentTimeMillis(),
            fromUserId = selfId,
            toUserId = userId,
            timeMs = System.currentTimeMillis(),
            text = text,
            pending = true,
        )
        messages = messages + optimistic
        scope.launch {
            ChatRepository.sendText(userId, text).fold(
                onSuccess = {
                    // 发送成功后拉一次最新记录（拿服务端 id 与真实顺序）
                    ChatRepository.getHistory(userId).getOrNull()?.let { messages = it }
                    error = null
                },
                onFailure = {
                    // 失败：标回非 pending 并提示，不悄悄吞掉
                    messages = messages.map {
                        if (it.id == optimistic.id) it.copy(pending = true) else it
                    }
                    error = "发送失败：${it.message?.take(80)}"
                },
            )
            sending = false
            if (messages.isNotEmpty()) {
                listState.animateScrollToItem(messages.lastIndex)
            }
        }
    }

    Scaffold(
        // ★ 底部 inset 交给我们自己处理：
        //   LocalFloatingNavContentPadding 里已经含 systemBarInset，
        //   如果 Scaffold 再消费一次，底部就叠加了两份系统栏高度 ——
        //   这正是「回复栏太高」的直接原因。
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("用户 $userId") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(com.rcmiku.music.ui.icons.ChevronRight, contentDescription = "返回")
                    }
                },
            )
        },
        // ★ 输入栏放进 bottomBar —— 与评论页（CommentScreen）完全一致的方案。
        //
        //   Scaffold 会自动把 bottomBar 放在「内容区之下、系统栏之上」，
        //   并且接管 IME inset 的处理（配合 manifest 的 adjustResize），
        //   我们不需要也不应该再自己加 imePadding()。
        //   迷你播放条的让位由 MainScreen 负责（已为聊天页加了分支）。
        bottomBar = {
            ChatInputBar(
                value = input,
                onValueChange = { input = it },
                sending = sending,
                canSend = input.isNotBlank() && !sending,
                onSend = { send() },
            )
        },
    ) { padding ->
        // ★ 输入栏放在 Scaffold 的 bottomBar 里（见上方），
        //   内容区只负责消息列表，**不做任何 IME / 底栏让位**。
        //
        //   踩过的坑：之前把输入栏塞在内容区的 Column 底部，然后自己算
        //   imePadding() + 悬浮底栏让位量，结果：
        //     · 两者叠加 → 输入栏飞到屏幕中间
        //     · 只删掉 imePadding → 输入栏又被内容区挤出可视区，彻底看不见
        //   根因是「输入栏不该由内容区负责定位」。
        //   评论页（CommentScreen）能正常工作，就是因为它把输入栏放进了
        //   bottomBar，并让 MainScreen 把迷你播放条抬到输入栏上方。
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Box(Modifier.weight(1f)) {
                when {
                    loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    error != null && messages.isEmpty() -> Text(
                        error!!,
                        Modifier.align(Alignment.Center).padding(24.dp),
                        color = MaterialTheme.colorScheme.error,
                    )
                    messages.isEmpty() -> Text(
                        "还没有聊天记录",
                        Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            ChatBubble(msg, isMine = msg.fromUserId == selfId)
                        }
                    }
                }
            }

            error?.let {
                if (messages.isNotEmpty()) {
                    Text(
                        it,
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

        }
    }
}

@Composable
private fun ChatBubble(msg: ChatMessage, isMine: Boolean) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            Modifier.widthIn(max = 260.dp),
            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
        ) {
            Box(
                Modifier
                    .clip(
                        RoundedCornerShape(
                            topStart = 14.dp,
                            topEnd = 14.dp,
                            bottomStart = if (isMine) 14.dp else 4.dp,
                            bottomEnd = if (isMine) 4.dp else 14.dp,
                        )
                    )
                    .background(
                        if (isMine) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = msg.text.ifBlank {
                        msg.resource?.let { "[${it.title}]" } ?: ""
                    },
                    color = if (isMine) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (msg.pending) {
                Text(
                    "发送中…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}


/**
 * 聊天输入栏。
 *
 * 放在 Scaffold 的 bottomBar 里，**不做任何自位移**：
 *  - IME 与系统栏由 Scaffold + manifest 的 adjustResize 处理；
 *  - 迷你播放条由 MainScreen 抬到它上方（isChatRoute 分支）。
 *
 * 这样做和评论页的 CommentInputBar 完全一致 —— 那边已验证不会悬空。
 */
@Composable
private fun ChatInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    sending: Boolean,
    canSend: Boolean,
    onSend: () -> Unit,
) {
    androidx.compose.material3.Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("发消息…") },
                maxLines = 4,
            )
            IconButton(onClick = onSend, enabled = canSend) {
                Icon(com.rcmiku.music.ui.icons.ArrowInsert, contentDescription = "发送")
            }
        }
    }
}
