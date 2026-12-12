package com.rcmiku.music.ui.components

import android.os.Bundle
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.LocalPlayerState
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.constants.broadcastLyricKey
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.ncmapi.api.player.PlayerApi
import kotlinx.coroutines.delay

/**
 * 对外广播歌词（全局）。
 *
 * ── 为什么放在这里而不是歌词页 ──────────────────────────────
 * 之前这段逻辑写在 Lyric.kt（歌词页）里，导致：
 *   用户必须**先进入歌词页**才开始广播，停留在播放页/首页时完全没有效果。
 * 这显然不符合「通知栏随时能看到正在唱的那句」的预期。
 *
 * 现在把它做成一个无 UI 的 Composable，挂在 MainScreen 上 ——
 * 只要 App 在前台、开关打开，就一直生效。
 *
 * ── 数据流 ──────────────────────────────────────────────────
 *   当前歌曲变化 → 拉一次歌词 → 每 250ms 读播放位置
 *   → 算当前行 → 行号变了才发命令（避免每帧轰炸 MediaSession）
 *
 * 注意：广播通过自定义命令交给 PlaybackService 处理，
 * 由它去改 MediaSession 的标题（只有那里能触达通知栏/锁屏/蓝牙）。
 */
@Composable
fun LyricBroadcaster() {
    val broadcastOn by rememberPreference(broadcastLyricKey, false)
    val playerState = LocalPlayerState.current
    val controller = LocalPlayerController.current.controller
    val player = playerState?.player

    // 当前歌曲 id（用它当歌词缓存的 key）
    val songId = playerState?.currentMediaItem
        ?.mediaMetadata?.extras?.getString("song")
        ?.let { json ->
            runCatching {
                kotlinx.serialization.json.Json.parseToJsonElement(json)
                    .let { it as kotlinx.serialization.json.JsonObject }
                    .get("id")
                    ?.let { e -> (e as kotlinx.serialization.json.JsonPrimitive).content }
                    ?.toLongOrNull()
            }.getOrNull()
        }

    // 歌曲变化时拉歌词
    var lines by remember { mutableStateOf<List<Pair<Long, String>>>(emptyList()) }
    LaunchedEffect(songId, broadcastOn) {
        lines = emptyList()
        if (!broadcastOn || songId == null) return@LaunchedEffect
        val raw = runCatching { PlayerApi.songLyric(songId).getOrNull()?.lrc?.lyric }.getOrNull()
        if (raw.isNullOrBlank()) {
            Log.i("LyricBroadcast", "songId=$songId 没有歌词，不广播")
            return@LaunchedEffect
        }
        lines = parseLrcLines(raw)
        Log.i("LyricBroadcast", "songId=$songId 歌词就绪，共 ${lines.size} 行")
    }

    // 轮询位置，行变化时广播。
    //
    // ★ 性能优化：暂停时不计算、不唤醒定时器。
    //   原来无条件每 250ms 跑一次，暂停后仍持续唤醒 —— 后台白耗电。
    //   歌词按整行广播，250ms 足够（人耳感知不到 0.25 秒）。
    LaunchedEffect(lines, broadcastOn, player, playerState?.isPlaying) {
        if (!broadcastOn || lines.isEmpty() || player == null) return@LaunchedEffect
        var lastIndex = -1
        while (true) {
            if (playerState?.isPlaying != true) {
                // 暂停/缓冲中：低频等待，不做 indexOfLast 计算
                delay(600)
                continue
            }
            val pos = runCatching { player.currentPosition }.getOrDefault(0L)
            val idx = lines.indexOfLast { it.first <= pos }
            if (idx >= 0 && idx != lastIndex) {
                lastIndex = idx
                val text = lines[idx].second
                if (text.isNotBlank()) {
                    runCatching {
                        controller?.sendCustomCommand(
                            MediaSessionConstants.CommandBroadcastLyric,
                            Bundle().apply { putString("lyric", text) }
                        )
                    }
                }
            }
            delay(250)
        }
    }
}

/** 解析 LRC 为 (时间ms, 文本) 列表。只取有时间戳的行。 */
private fun parseLrcLines(raw: String): List<Pair<Long, String>> {
    val out = ArrayList<Pair<Long, String>>()
    val re = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?](.*)""")
    for (line in raw.lineSequence()) {
        val m = re.find(line) ?: continue
        val min = m.groupValues[1].toLongOrNull() ?: continue
        val sec = m.groupValues[2].toLongOrNull() ?: continue
        val frac = m.groupValues[3]
        val ms = if (frac.isEmpty()) 0L else {
            val v = frac.toLongOrNull() ?: 0L
            if (frac.length == 2) v * 10 else if (frac.length == 1) v * 100 else v
        }
        val text = m.groupValues[4].trim()
        if (text.isNotEmpty()) out.add(min * 60000 + sec * 1000 + ms to text)
    }
    return out.sortedBy { it.first }
}
