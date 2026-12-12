package com.rcmiku.music.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.data.listentogether.TogetherCoordinator
import com.rcmiku.music.data.listentogether.TogetherMember

/**
 * 一起听房间页。
 *
 * 支持：创建房间（房主）/ 输入房间号加入（听众）/ 成员展示 / 离开。
 * 同步由 [TogetherCoordinator] 在后台完成。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TogetherScreen(navController: NavHostController) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val playerState = LocalPlayerState.current
    val state by TogetherCoordinator.state.collectAsState()

    var roomIdInput by remember { mutableStateOf("") }
    var inviterIdInput by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    // 当前播放歌曲 id（生成邀请链接用，让好友点开直接播这首）
    val currentSongId: Long? = remember(playerState?.currentMediaItem) {
        playerState?.currentMediaItem
            ?.mediaMetadata?.extras?.getString("song")
            ?.let { raw ->
                runCatching {
                    val o = kotlinx.serialization.json.Json
                        .parseToJsonElement(raw)
                        .let { it as kotlinx.serialization.json.JsonObject }
                    (o["id"] as? kotlinx.serialization.json.JsonPrimitive)
                        ?.content?.toLongOrNull()
                }.getOrNull()
            }
    }

    LaunchedEffect(Unit) {
        // 进入页面时先查一次：如果已经在房间里，自动恢复
        TogetherCoordinator.refreshStatus()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("一起听") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(com.rcmiku.music.ui.icons.ChevronRight, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                state.active -> ActiveRoomCard(
                    isHost = state.isHost,
                    members = state.room?.users.orEmpty(),
                    waitingForHost = state.waitingForHost,
                    currentSongId = currentSongId,
                    onLeave = {
                        TogetherCoordinator.leaveRoom(playerState?.player)
                    },
                )

                else -> {
                    // 未加入：创建房间
                    Card(
                        Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("创建房间", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "把当前播放队列分享给好友，一起同步听歌",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = {
                                    val p = playerState?.player ?: return@Button
                                    busy = true
                                    TogetherCoordinator.startHostRoom(context, p)
                                    busy = false
                                },
                                enabled = playerState?.player != null && !busy,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("创建一起听房间")
                            }
                            if (playerState?.player == null) {
                                Text(
                                    "需要先播放一首歌",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }

                    // 加入别人的房间
                    Card(
                        Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("加入房间", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "输入好友分享的房间号和邀请人 ID",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedTextField(
                                value = roomIdInput,
                                onValueChange = { roomIdInput = it.filter { c -> c.isDigit() } },
                                label = { Text("房间号") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = inviterIdInput,
                                onValueChange = { inviterIdInput = it.filter { c -> c.isDigit() } },
                                label = { Text("邀请人 ID") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                            OutlinedButton(
                                onClick = {
                                    val p = playerState?.player ?: return@OutlinedButton
                                    busy = true
                                    TogetherCoordinator.joinRoom(
                                        context, roomIdInput, inviterIdInput, p
                                    )
                                    busy = false
                                },
                                enabled = roomIdInput.isNotBlank() &&
                                    inviterIdInput.isNotBlank() && !busy,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("加入")
                            }
                        }
                    }
                }
            }

            state.lastError?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun ActiveRoomCard(
    isHost: Boolean,
    members: List<TogetherMember>,
    waitingForHost: Boolean,
    /** 当前播放歌曲 id，用于生成带 songId 的邀请链接（可空） */
    currentSongId: Long?,
    onLeave: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (isHost) "你是房主" else "你是听众",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        if (isHost) "房主控制播放" else "跟随房主",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (waitingForHost) {
                Text(
                    "房主暂时不在，等待中…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            // ★ 房主：生成邀请链接，可直接复制/分享给好友
            if (isHost) {
                val room = com.rcmiku.music.data.listentogether.TogetherCoordinator
                    .state.value.room
                if (room != null) {
                    val link = com.rcmiku.music.data.listentogether
                        .buildTogetherInviteLink(room, currentSongId)
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    Text(
                        "邀请好友",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(10.dp),
                    ) {
                        Text(
                            link,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val cm = ctx.getSystemService(
                                    android.content.Context.CLIPBOARD_SERVICE
                                ) as android.content.ClipboardManager
                                cm.setPrimaryClip(
                                    android.content.ClipData.newPlainText("一起听邀请", link)
                                )
                                android.widget.Toast.makeText(
                                    ctx, "邀请链接已复制", android.widget.Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("复制链接") }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val intent = android.content.Intent(
                                        android.content.Intent.ACTION_SEND
                                    ).apply {
                                        type = "text/plain"
                                        putExtra(android.content.Intent.EXTRA_TEXT, link)
                                    }
                                    ctx.startActivity(
                                        android.content.Intent.createChooser(intent, "分享邀请")
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("分享") }
                    }
                    Text(
                        "对方在网易云 App 里打开链接即可加入；" +
                            "在本 App 里请把房间号和邀请人 ID 手动填进去",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(
                "成员（${members.size}）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            members.forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (m.avatarUrl != null) {
                        AsyncImage(
                            model = m.avatarUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(32.dp).clip(CircleShape),
                        )
                    } else {
                        Box(
                            Modifier.size(32.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(m.name, style = MaterialTheme.typography.bodyMedium)
                }
            }

            Button(
                onClick = onLeave,
                modifier = Modifier.fillMaxWidth(),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
            ) {
                Text(if (isHost) "结束一起听" else "退出房间")
            }
        }
    }
}
