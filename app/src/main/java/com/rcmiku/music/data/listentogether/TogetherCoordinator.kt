package com.rcmiku.music.data.listentogether

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.rcmiku.music.extensions.toMediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 一起听协调器：房主上报 + 听众跟随。
 *
 * 设计要点（沿用像素播放器 ListenTogetherCoordinator 的思路）：
 *  - **房主**：监听本地播放器的播放/暂停/切歌/拖动，主动 report 给服务端；
 *  - **听众**：轮询 sync/playlist/get，把远端状态应用到本地播放器；
 *  - 两条路径共用心跳，保持房间活跃；
 *  - 房主不在成员列表时，听众进入「等待房主」而不是直接退出。
 *
 * 听众侧已整套对齐原版：队列真重建 + 命令去重 + 回声抑制 + 漂移纠正。
 * 未移植的只有重连退避（原版 syncDelayMs 的指数退避），当前用固定轮询间隔。
 */
object TogetherCoordinator {

    private const val IDLE_POLL_MS = 5_000L

    /** 软抑制窗口：远端动作后这段时间内的本地事件不上报 */
    private const val REMOTE_SUPPRESSION_MS = 1_500L

    /** 硬抑制上限：到点后无条件恢复上报，避免卡缓冲时把用户操作永久屏蔽 */
    private const val REMOTE_SUPPRESSION_MAX_MS = 8_000L

    /** 进度漂移超过这个值才纠正，避免抖动 */
    private const val DRIFT_CORRECTION_MS = 1_200L

    /** 队列上报去抖：连续切歌只上报最后一次 */
    private const val QUEUE_DEBOUNCE_MS = 350L
    private const val SYNC_POLL_MS = 2_500L
    private const val HEARTBEAT_EVERY_TICKS = 4

    private var scope: CoroutineScope? = null
    private var monitorJob: Job? = null
    private var playerListener: Player.Listener? = null

    private val _state = MutableStateFlow(TogetherState())
    val state: StateFlow<TogetherState> = _state.asStateFlow()

    /** 当前绑定的播放器（房主上报用） */
    private var boundPlayer: Player? = null

    /** 已上报过的最后位置，避免重复上报同一命令 */
    private var lastReportedType: String? = null

    /**
     * 上一次已知的歌曲 id。
     *
     * 切歌的瞬间 currentMediaItem 已经变成新歌了，如果此时用
     * `songIdOf(currentMediaItem)` 当 formerSongId，拿到的就是目标歌本身，
     * 服务端没法判断「从哪首切到哪首」，同步会失效。
     */
    private var lastKnownSongId: Long? = null

    /** 上次上报过的队列，避免重复 REPLACE */
    private var lastReportedQueue: List<Long>? = null

    /** 队列上报的去抖任务（连续切歌只发最后一次） */
    private var queueReportJob: Job? = null

    /**
     * 复位所有同步相关状态。
     *
     * 进新房间 / 退房时必须调用：`firstSyncForRoom` 若不复位，
     * 第二次进房就会跳过首次对齐，队列永远是上一次的；
     * 各 fingerprint 不复位则首轮快照会被误判成"没变化"而不重建。
     */
    private fun resetSyncState() {
        lastRemoteQueueSignature = null
        lastRemoteCommandSignature = null
        firstSyncForRoom = true
        expectedRemoteSongId = null
        suppressUntil = 0L
        suppressHardUntil = 0L
        lastKnownSongId = null
        lastReportedQueue = null
        lastReportedType = null
    }

    // ───────────────────────── 生命周期 ─────────────────────────

    /** 创建房间（我是房主） */
    fun startHostRoom(context: Context, player: Player) {
        launch {
            runCatching {
                val room = TogetherApi.createRoom()
                val selfId = TogetherApi.selfUserId()
                resetSyncState()
                _state.value = TogetherState(
                    room = room,
                    isHost = true,
                    selfUserId = selfId,
                )
                bindPlayer(player)
                // 立即同步一次队列
                reportQueueFromPlayer(room.id, player)
                startMonitor()
            }.onFailure {
                _state.value = _state.value.copy(lastError = it.message?.take(120))
            }
        }
    }

    /** 加入已有房间（我是听众） */
    fun joinRoom(context: Context, roomId: String, inviterId: String, player: Player) {
        launch {
            runCatching {
                // 先检查能不能加入，给出明确原因而不是笼统失败
                TogetherApi.checkRoomUnjoinableReason(roomId)?.let {
                    throw IllegalStateException(it)
                }
                val room = TogetherApi.acceptInvite(roomId, inviterId)
                val selfId = TogetherApi.selfUserId()
                resetSyncState()
                _state.value = TogetherState(
                    room = room,
                    isHost = false,
                    selfUserId = selfId,
                )
                bindPlayer(player)
                startMonitor()
            }.onFailure {
                _state.value = _state.value.copy(lastError = it.message?.take(120))
            }
        }
    }

    /** 刷新当前房间状态（App 启动或回到前台时调用，自动恢复到已加入的房间） */
    fun refreshStatus() {
        launch {
            runCatching {
                val room = TogetherApi.roomStatus() ?: run {
                    _state.value = TogetherState()
                    return@runCatching
                }
                val selfId = TogetherApi.selfUserId()
                val isHost = room.creatorId == selfId
                resetSyncState()
                _state.value = TogetherState(
                    room = room,
                    isHost = isHost,
                    selfUserId = selfId,
                )
                startMonitor()
            }
        }
    }

    /** 离开 / 结束房间 */
    fun leaveRoom(player: Player? = null) {
        val room = _state.value.room
        launch {
            if (room != null && _state.value.isHost) {
                runCatching { TogetherApi.endRoom(room.id) }
            }
            stopMonitor()
            unbindPlayer()
            resetSyncState()
            _state.value = TogetherState()
        }
    }

    /** 彻底释放（进程退出前调用） */
    fun release() {
        stopMonitor()
        unbindPlayer()
        resetSyncState()
        scope?.cancel()
        scope = null
        _state.value = TogetherState()
    }

    // ───────────────────────── 房主上报 ─────────────────────────

    /**
     * 绑定播放器，监听播放状态变化并上报。
     *
     * 只在**房主**时上报 —— 听众的播放器被远端驱动，
     * 如果也上报会形成回环（A 上报 → B 应用 → B 上报 → A 应用…）。
     */
    private fun bindPlayer(player: Player) {
        unbindPlayer()
        boundPlayer = player
        if (!_state.value.isHost) return

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                // 远端驱动的变化不能回传，否则形成回声（对方跟着再切一次）
                if (localEventsSuppressed()) return
                if (!_state.value.isHost) return
                val room = _state.value.room ?: return
                val active = boundPlayer ?: return
                // 缓冲期会短暂报 isPlaying=false（playWhenReady 仍为 true），
                // 当作 PAUSE 上报会让听众跟着暂停。像素播放器同样跳过这种情况。
                if (!isPlaying && active.playWhenReady &&
                    active.playbackState == Player.STATE_BUFFERING
                ) return
                val songId = songIdOf(active.currentMediaItem) ?: return
                reportType(
                    roomId = room.id,
                    type = if (isPlaying) "PLAY" else "PAUSE",
                    targetSongId = songId,
                    progressMs = active.currentPosition.coerceAtLeast(0L),
                    formerSongId = lastKnownSongId ?: songId,
                    isPlaying = isPlaying,
                )
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (localEventsSuppressed()) return
                if (!_state.value.isHost) return
                val room = _state.value.room ?: return
                val songId = songIdOf(mediaItem) ?: return
                val former = lastKnownSongId
                lastKnownSongId = songId
                reportType(room.id, "GOTO", targetSongId = songId, formerSongId = former)
                // 切歌时顺带确保队列是最新的：听众靠队列找到目标歌，
                // 队列缺失时它没法跳到目标，只能干等
                boundPlayer?.let { reportQueueFromPlayer(room.id, it) }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                // 只有用户 seek 才上报，自动推进不报（否则每首歌结束都发一次）
                if (reason != Player.DISCONTINUITY_REASON_SEEK) return
                if (localEventsSuppressed()) return
                if (!_state.value.isHost) return
                val room = _state.value.room ?: return
                val active = boundPlayer ?: return
                val songId = songIdOf(active.currentMediaItem) ?: return
                reportType(
                    roomId = room.id,
                    type = "PROGRESS",
                    targetSongId = songId,
                    progressMs = newPosition.positionMs.coerceAtLeast(0L),
                    formerSongId = lastKnownSongId ?: songId,
                    isPlaying = active.isPlaying,
                )
            }
        }
        playerListener = listener
        lastKnownSongId = songIdOf(player.currentMediaItem)
        player.addListener(listener)
    }

    private fun unbindPlayer() {
        playerListener?.let { runCatching { boundPlayer?.removeListener(it) } }
        playerListener = null
        boundPlayer = null
    }

    /** 上报播放命令（带简单去重） */
    private fun reportType(
        roomId: String,
        type: String,
        targetSongId: Long? = null,
        progressMs: Long? = null,
        formerSongId: Long? = null,
        isPlaying: Boolean = true,
    ) {
        // PROGRESS 会高频触发，限流：1 秒内同一类型不重复上报
        val stamp = "$type:${targetSongId ?: ""}:${progressMs ?: ""}:$isPlaying"
        if (stamp == lastReportedType) return
        lastReportedType = stamp

        launch {
            runCatching {
                TogetherApi.reportPlayCommand(
                    roomId = roomId,
                    commandType = type,
                    targetSongId = targetSongId ?: lastKnownSongId,
                    progressMs = progressMs,
                    formerSongId = formerSongId,
                    isPlaying = isPlaying,
                )
            }
        }
    }

    /**
     * 把本地播放队列上报给房间（带 350ms 去抖）。
     *
     * 连续点「下一曲」时若每首歌都立刻上报，多个 REPLACE 请求可能乱序到达，
     * 服务端最终保存的队列未必是最新那份。原版用 cancel 上一次任务解决。
     */
    private fun reportQueueFromPlayer(roomId: String, player: Player) {
        if (roomId.isBlank()) return
        queueReportJob?.cancel()
        queueReportJob = launchJob {
            delay(QUEUE_DEBOUNCE_MS)
            runCatching {
                val ids = (0 until player.mediaItemCount).mapNotNull { i ->
                    songIdOf(player.getMediaItemAt(i))
                }
                if (ids.isEmpty()) return@runCatching
                // 队列没变就别重复上报（REPLACE 会重置对方队列，没必要反复发）
                if (ids == lastReportedQueue) return@runCatching
                lastReportedQueue = ids
                TogetherApi.reportQueue(
                    roomId = roomId,
                    songIds = ids,
                    userId = _state.value.selfUserId.orEmpty(),
                    targetSongId = songIdOf(player.currentMediaItem),
                )
            }
        }
    }

    // ───────────────────────── 同步循环 ─────────────────────────

    private fun startMonitor() {
        stopMonitor()
        val s = scope ?: CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
        monitorJob = s.launch {
            var tick = 0
            while (true) {
                val st = _state.value
                val room = st.room

                if (room == null) {
                    delay(IDLE_POLL_MS)
                    continue
                }

                // 心跳：每 HEARTBEAT_EVERY_TICKS 次同步发一次
                if (tick % HEARTBEAT_EVERY_TICKS == 0) {
                    runCatching { TogetherApi.heartbeat(room.id) }
                }

                // 听众：拉快照并应用
                if (!st.isHost) {
                    runCatching {
                        val snap = TogetherApi.playback(room.id)
                        // 直接 suspend 调用而非 launch：拉歌 + prepare 可能比
                        // 轮询间隔还慢，若并发叠加会出现「两次重建队列互相覆盖」的竞态。
                        // 像素播放器同样是在循环里串行 await。
                        synchronizeRemote(snap)
                    }.onFailure { e ->
                        _state.value = _state.value.copy(
                            lastError = e.message?.take(120)
                        )
                    }
                }

                tick++
                delay(SYNC_POLL_MS)
            }
        }
    }

    private fun stopMonitor() {
        monitorJob?.cancel()
        monitorJob = null
    }

    // ─────────────────── 听众侧：应用远端状态 ───────────────────
    //
    // 整套逻辑移植自像素播放器 ListenTogetherCoordinator：
    //  synchronizeRemote → applyRemoteQueue → applyRemoteCommand
    // 关键点（每一条都对应一个真实故障）：
    //   ① 队列必须**真的重建**：只记下 id 不拉歌，切下一曲就永远没反应；
    //   ② 命令去重键不能含 progress（每秒都在变 → 每秒重放 → 暂停被拉回播放）；
    //   ③ 回声抑制：远端驱动的变化不能再上报回去，否则双方互相切歌；
    //   ④ 播放态判断用 playWhenReady（意图），不用 isPlaying（缓冲期会短暂 false）。

    /** 远端队列指纹，变了才重建 */
    private var lastRemoteQueueSignature: String? = null

    /** 远端命令指纹，变了才应用 */
    private var lastRemoteCommandSignature: String? = null

    /** 本房间是否已完成首次同步 */
    private var firstSyncForRoom = true

    /** 期望的远端歌曲 id（判断本地是否已收敛到目标） */
    private var expectedRemoteSongId: Long? = null

    /** 软抑制窗口（到点后可提前收敛退出） */
    private var suppressUntil = 0L

    /** 硬抑制上限（到点后无条件恢复上报） */
    private var suppressHardUntil = 0L

    private fun suppressLocalEvents() {
        val now = SystemClock.elapsedRealtime()
        suppressUntil = now + REMOTE_SUPPRESSION_MS
        suppressHardUntil = now + REMOTE_SUPPRESSION_MAX_MS
    }

    /**
     * 本地事件是否应当被忽略、不上报给服务端。
     *
     * 除固定窗口外还判断「本地是否已收敛到远端目标状态」：
     * 一次换队列要走网络取歌 + prepare，慢的时候远超窗口，
     * 期间触发的 onIsPlayingChanged / onMediaItemTransition 若被当用户操作回传，
     * 就会形成回声（对方又跟着切一次）。
     */
    private fun localEventsSuppressed(): Boolean {
        if (_state.value.room == null) return true
        val now = SystemClock.elapsedRealtime()
        if (now < suppressUntil) return true
        // 硬上限：即使用户网络一直卡在缓冲，也不能无限期屏蔽用户自己的操作
        if (now >= suppressHardUntil) return false
        val player = boundPlayer ?: return false
        val expected = expectedRemoteSongId
        return player.playbackState == Player.STATE_BUFFERING ||
            (expected != null && songIdOf(player.currentMediaItem) != expected)
    }

    private suspend fun synchronizeRemote(snap: TogetherSnapshot) {
        val player = boundPlayer ?: return

        // ── 首次同步：房主上报队列，听众直接对齐，不做增量判断 ──
        if (firstSyncForRoom) {
            firstSyncForRoom = false
            if (_state.value.isHost) {
                if (player.mediaItemCount > 0) {
                    reportQueueFromPlayer(_state.value.room?.id.orEmpty(), player)
                }
            } else {
                applyRemoteQueue(snap, player)
                if (snap.commandUserId != _state.value.selfUserId) {
                    applyRemoteCommand(snap, player)
                }
            }
            return
        }

        // ── 队列变化才重建 ──
        val queueSignature = buildString {
            append(snap.playMode.orEmpty()).append('|')
            append(snap.displaySongIds.joinToString(",")).append('|')
            append(snap.randomSongIds.joinToString(","))
        }
        if (queueSignature != lastRemoteQueueSignature) {
            lastRemoteQueueSignature = queueSignature
            applyRemoteQueue(snap, player)
        }

        // ── 命令去重：键里绝不能带 progressMs ──
        val commandSignature = listOf(
            snap.serverSeq,
            snap.clientSeq,
            snap.commandUserId.orEmpty(),
            snap.targetSongId ?: -1L,
            snap.isPlaying,
        ).joinToString(":")
        val commandFromSelf = snap.commandUserId == _state.value.selfUserId
        if (!commandFromSelf && commandSignature != lastRemoteCommandSignature) {
            lastRemoteCommandSignature = commandSignature
            applyRemoteCommand(snap, player)
        }
    }

    /**
     * 真正重建听众的播放队列。
     *
     * 远端只给了一串 songId，必须自己拉歌 → 建 MediaItem → setMediaItems。
     * 之前这段是空的（只留了句注释），所以房主切下一曲时听众根本找不到那首歌。
     */
    private suspend fun applyRemoteQueue(snap: TogetherSnapshot, player: Player) {
        val remoteIds = snap.displaySongIds.ifEmpty { snap.randomSongIds }
        if (remoteIds.isEmpty()) return
        val localIds = (0 until player.mediaItemCount).mapNotNull { i ->
            songIdOf(player.getMediaItemAt(i))
        }
        applyRemoteMode(snap, player)
        if (remoteIds == localIds) return

        // 按 id 拉歌，保持远端顺序
        val songs = TogetherApi.songsByIds(remoteIds)
        if (songs.isEmpty()) return
        val byId = songs.associateBy { it.id }
        val ordered = remoteIds.mapNotNull(byId::get)
        if (ordered.isEmpty()) return

        val target = snap.targetSongId?.takeIf { id -> ordered.any { it.id == id } }
            ?: ordered.first().id
        val targetIndex = ordered.indexOfFirst { it.id == target }.coerceAtLeast(0)
        val items = ordered.map { it.toMediaItem() }

        suppressLocalEvents()
        expectedRemoteSongId = target
        runCatching {
            player.shuffleModeEnabled = false
            player.setMediaItems(items, targetIndex, snap.progressMs.coerceAtLeast(0L))
            player.prepare()
            if (snap.isPlaying) player.play() else player.pause()
        }
        lastKnownSongId = target
    }

    private fun applyRemoteMode(snap: TogetherSnapshot, player: Player) {
        // randomList 已经是确定的播放顺序，再开 shuffle 会二次随机
        player.shuffleModeEnabled = false
        val mode = snap.playMode?.uppercase() ?: return
        player.repeatMode = when {
            mode.contains("ONE") || mode.contains("SINGLE") -> Player.REPEAT_MODE_ONE
            mode.contains("LOOP") || mode.contains("ALL") -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
    }

    private fun applyRemoteCommand(snap: TogetherSnapshot, player: Player) {
        val targetId = snap.targetSongId
        expectedRemoteSongId = targetId ?: songIdOf(player.currentMediaItem)

        val targetIndex = targetId?.let { id ->
            (0 until player.mediaItemCount).firstOrNull {
                songIdOf(player.getMediaItemAt(it)) == id
            }
        }
        val switchSong = targetIndex != null && targetIndex != player.currentMediaItemIndex
        val needsDriftCorrection = !switchSong && targetIndex != null &&
            kotlin.math.abs(player.currentPosition - snap.progressMs) >= DRIFT_CORRECTION_MS
        // 用 playWhenReady（意图）而非 isPlaying（缓冲期会短暂 false），
        // 否则会把缓冲误判成暂停、反复 play/pause 抖动
        val needsPlayStateSync = snap.isPlaying != player.playWhenReady

        if (!switchSong && !needsDriftCorrection && !needsPlayStateSync) return

        // 仅在实际动作前抑制回声，稳态下不再调用，避免把用户操作无限期屏蔽
        suppressLocalEvents()
        when {
            switchSong -> {
                runCatching { player.seekTo(targetIndex!!, snap.progressMs.coerceAtLeast(0L)) }
                lastKnownSongId = targetId
            }
            needsDriftCorrection -> {
                runCatching { player.seekTo(snap.progressMs.coerceAtLeast(0L)) }
            }
        }
        if (needsPlayStateSync) {
            runCatching { if (snap.isPlaying) player.play() else player.pause() }
        }
    }

    // ───────────────────────── 工具 ─────────────────────────

    /** 从 MediaItem 里取网易云歌曲 id（存在 mediaId 或 extras 的 song 字段） */
    private fun songIdOf(item: MediaItem?): Long? {
        item ?: return null
        // 优先 mediaId（本项目的 lxs:// / 直链都带 id）
        item.mediaId.toLongOrNull()?.let { return it }
        // 退回 extras 里的 song JSON
        val raw = item.mediaMetadata.extras?.getString("song") ?: return null
        return runCatching {
            val o = kotlinx.serialization.json.Json
                .parseToJsonElement(raw)
                .let { it as kotlinx.serialization.json.JsonObject }
            val idEl = o["id"] as? kotlinx.serialization.json.JsonPrimitive
            idEl?.content?.toLongOrNull()
        }.getOrNull()
    }

    private fun launch(block: suspend () -> Unit) {
        launchJob(block)
    }

    /** 同 [launch]，但返回 Job —— 需要取消的延迟任务用这个 */
    private fun launchJob(block: suspend () -> Unit): Job {
        val s = scope ?: CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
        return s.launch { block() }
    }
}
