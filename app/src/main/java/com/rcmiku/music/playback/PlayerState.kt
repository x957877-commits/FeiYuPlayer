package com.rcmiku.music.playback

import android.content.Context
import android.os.CountDownTimer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.DeviceInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import com.rcmiku.music.constants.autoSkipNextOnErrorKey
import com.rcmiku.music.data.ListenHistoryStore
import com.rcmiku.music.data.SourceDiagnostics
import com.rcmiku.music.data.SourceFallback
import com.rcmiku.music.data.parseSourceRequest
import com.rcmiku.music.data.SourceUrlCache
import com.rcmiku.music.utils.dataStore
import com.rcmiku.music.utils.get
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.math.min

fun Player.state(context: Context): PlayerState {
    return PlayerStateImpl(this, context)
}

interface PlayerState {
    val player: Player

    val timeline: Timeline

    val mediaItemIndex: Int

    val tracks: Tracks

    val currentMediaItem: MediaItem?

    val mediaMetadata: MediaMetadata

    val playlistMetadata: MediaMetadata

    val isLoading: Boolean

    val availableCommands: Player.Commands

    val trackSelectionParameters: TrackSelectionParameters

    @get:Player.State
    val playbackState: Int

    val playWhenReady: Boolean

    @get:Player.PlaybackSuppressionReason
    val playbackSuppressionReason: Int

    val isPlaying: Boolean

    @get:Player.RepeatMode
    val repeatMode: Int

    val shuffleModeEnabled: Boolean

    val playerError: PlaybackException?

    val playbackParameters: PlaybackParameters

    val seekBackIncrement: Long

    val seekForwardIncrement: Long

    val maxSeekToPreviousPosition: Long

    val audioAttributes: AudioAttributes

    val volume: Float

    val deviceInfo: DeviceInfo

    val deviceVolume: Int

    val isDeviceMuted: Boolean

    val videoSize: VideoSize

    val cues: CueGroup

    val countDownTimer: CountDownTimer?

    val remainingTime: Long

    val isSleepTimerSet: Boolean

    fun dispose()

    fun startTimer(time: Long)

    fun cancelTimer()
}

internal class PlayerStateImpl(
    override val player: Player,
    private val context: Context
) : PlayerState {

    override var remainingTime by mutableLongStateOf(0L)
        private set

    override var isSleepTimerSet by mutableStateOf(false)
        private set

    override var countDownTimer: CountDownTimer? = null

    override fun startTimer(time: Long) {
        isSleepTimerSet = true
        countDownTimer?.cancel()
        countDownTimer = object : CountDownTimer(time * 1000L, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                remainingTime = millisUntilFinished / 1000
            }

            override fun onFinish() {
                isSleepTimerSet = false
                player.pause()
            }
        }
        countDownTimer?.start()
    }

    override fun cancelTimer() {
        isSleepTimerSet = false
        countDownTimer?.cancel()
    }

    override var timeline: Timeline by mutableStateOf(player.currentTimeline)
        private set

    override var mediaItemIndex: Int by mutableIntStateOf(player.currentMediaItemIndex)
        private set

    override var tracks: Tracks by mutableStateOf(player.currentTracks)
        private set

    override var currentMediaItem: MediaItem? by mutableStateOf(player.currentMediaItem)
        private set

    override var mediaMetadata: MediaMetadata by mutableStateOf(player.mediaMetadata)
        private set

    override var playlistMetadata: MediaMetadata by mutableStateOf(player.playlistMetadata)
        private set

    override var isLoading: Boolean by mutableStateOf(player.isLoading)
        private set

    override var availableCommands: Player.Commands by mutableStateOf(player.availableCommands)
        private set

    override var trackSelectionParameters: TrackSelectionParameters by mutableStateOf(player.trackSelectionParameters)
        private set

    @get:Player.State
    override var playbackState: Int by mutableIntStateOf(player.playbackState)
        private set

    override var playWhenReady: Boolean by mutableStateOf(player.playWhenReady)
        private set

    @get:Player.PlaybackSuppressionReason
    override var playbackSuppressionReason: Int by mutableIntStateOf(player.playbackSuppressionReason)
        private set

    override var isPlaying: Boolean by mutableStateOf(player.isPlaying)
        private set

    @get:Player.RepeatMode
    override var repeatMode: Int by mutableIntStateOf(player.repeatMode)
        private set

    override var shuffleModeEnabled: Boolean by mutableStateOf(player.shuffleModeEnabled)
        private set

    override var playerError: PlaybackException? by mutableStateOf(player.playerError)
        private set

    override var playbackParameters: PlaybackParameters by mutableStateOf(player.playbackParameters)
        private set

    override var seekBackIncrement: Long by mutableLongStateOf(player.seekBackIncrement)
        private set

    override var seekForwardIncrement: Long by mutableLongStateOf(player.seekForwardIncrement)
        private set

    override var maxSeekToPreviousPosition: Long by mutableLongStateOf(player.maxSeekToPreviousPosition)
        private set

    override var audioAttributes: AudioAttributes by mutableStateOf(player.audioAttributes)
        private set

    override var volume: Float by mutableFloatStateOf(player.volume)
        private set

    override var deviceInfo: DeviceInfo by mutableStateOf(player.deviceInfo)
        private set

    override var deviceVolume: Int by mutableIntStateOf(player.deviceVolume)
        private set

    override var isDeviceMuted: Boolean by mutableStateOf(player.isDeviceMuted)
        private set

    override var videoSize: VideoSize by mutableStateOf(player.videoSize)
        private set

    override var cues: CueGroup by mutableStateOf(player.currentCues)
        private set

    private val listenHistoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var historySessionKey: String? = null
    private var historySessionMediaId: String? = null
    private var historySessionStartPosition = 0L
    private var historySessionAccumulatedMs = 0L
    private var historyLastPosition = 0L
    private var historyLastTickAtMs = 0L
    private var historyRecorded = false
    private val listenHistoryThresholdMs = 30_000L

    private fun resetListenSession(mediaItem: MediaItem?) {
        historySessionKey = null
        historySessionMediaId = mediaItem?.mediaId
        historySessionStartPosition = 0L
        historySessionAccumulatedMs = 0L
        historyLastPosition = 0L
        historyLastTickAtMs = 0L
        historyRecorded = false
        if (mediaItem == null) return

        val now = System.currentTimeMillis()
        val mediaId = mediaItem.mediaId.ifBlank { mediaItem.localConfiguration?.uri?.toString().orEmpty() }
        val key = "$mediaId:$now:${System.identityHashCode(mediaItem)}"
        historySessionKey = key
        historyLastPosition = player.currentPosition.coerceAtLeast(0L)
        historySessionStartPosition = historyLastPosition
        historyLastTickAtMs = android.os.SystemClock.elapsedRealtime()
        // 当前已播放歌曲在进程恢复时可能从中途开始；本地会话统计只从此刻开始。
    }

    private fun updateListenHistoryProgress() {
        val currentItem = player.currentMediaItem ?: return
        if (!player.isPlaying) {
            historyLastTickAtMs = 0L
            historyLastPosition = player.currentPosition.coerceAtLeast(0L)
            return
        }
        if (historySessionMediaId != currentItem.mediaId || historySessionKey == null) {
            resetListenSession(currentItem)
        }
        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        val position = player.currentPosition.coerceAtLeast(0L)
        if (historyLastTickAtMs > 0L) {
            val wallDelta = (nowElapsed - historyLastTickAtMs).coerceAtLeast(0L)
            val positionDelta = position - historyLastPosition
            // 只累计实际向前播放的时间：seek 不记成听歌时长；异常大间隔做上限保护。
            if (positionDelta > 0L && wallDelta > 0L) {
                historySessionAccumulatedMs += minOf(positionDelta, wallDelta, 5_000L)
            }
        }
        historyLastPosition = position
        historyLastTickAtMs = nowElapsed
        if (!historyRecorded && historySessionAccumulatedMs >= listenHistoryThresholdMs) {
            val item = currentItem
            val uri = item.localConfiguration?.uri
            val sourceRequest = uri?.let(::parseSourceRequest)
            val metadata = item.mediaMetadata
            val source = when {
                sourceRequest != null -> "洛雪音源"
                uri?.scheme == "content" || uri?.scheme == "file" -> "本地文件"
                else -> "网易云"
            }
            val vip = sourceRequest?.musicInfo?.optInt("fee", 0)?.let { it != 0 } ?: false
            val record = com.rcmiku.music.ListenRecord.newBuilder()
                .setSessionKey(historySessionKey.orEmpty())
                .setMediaId(item.mediaId)
                .setTitle(metadata.title?.toString().orEmpty())
                .setArtist(metadata.artist?.toString().orEmpty())
                .setArtworkUri(metadata.artworkUri?.toString().orEmpty())
                .setPlaybackUri(uri?.toString().orEmpty())
                .setSource(source)
                .setListenedMs(historySessionAccumulatedMs)
                .setPlayedAtEpochMs(System.currentTimeMillis())
                .setVip(vip)
                .build()
            historyRecorded = true
            ListenHistoryStore.record(context, record)
        }
    }

    private val listener = object : Player.Listener {

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            this@PlayerStateImpl.timeline = timeline
            this@PlayerStateImpl.mediaItemIndex = player.currentMediaItemIndex
        }

        override fun onTracksChanged(tracks: Tracks) {
            this@PlayerStateImpl.tracks = tracks
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            this@PlayerStateImpl.currentMediaItem = mediaItem
            resetListenSession(mediaItem)
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            this@PlayerStateImpl.mediaMetadata = mediaMetadata
        }

        override fun onPlaylistMetadataChanged(mediaMetadata: MediaMetadata) {
            this@PlayerStateImpl.playlistMetadata = mediaMetadata
        }

        override fun onIsLoadingChanged(isLoading: Boolean) {
            this@PlayerStateImpl.isLoading = isLoading
        }

        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
            this@PlayerStateImpl.availableCommands = availableCommands
        }

        override fun onTrackSelectionParametersChanged(parameters: TrackSelectionParameters) {
            this@PlayerStateImpl.trackSelectionParameters = parameters
        }

        override fun onPlaybackStateChanged(@Player.State playbackState: Int) {
            this@PlayerStateImpl.playbackState = playbackState
        }

        override fun onPlayWhenReadyChanged(
            playWhenReady: Boolean,
            @Player.PlayWhenReadyChangeReason reason: Int
        ) {
            this@PlayerStateImpl.playWhenReady = playWhenReady
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            this@PlayerStateImpl.playbackSuppressionReason = playbackSuppressionReason
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            this@PlayerStateImpl.isPlaying = isPlaying
            if (isPlaying) {
                if (historySessionKey == null || historySessionMediaId != player.currentMediaItem?.mediaId) {
                    resetListenSession(player.currentMediaItem)
                }
                historyLastPosition = player.currentPosition.coerceAtLeast(0L)
                historyLastTickAtMs = android.os.SystemClock.elapsedRealtime()
            } else {
                historyLastTickAtMs = 0L
                historyLastPosition = player.currentPosition.coerceAtLeast(0L)
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            this@PlayerStateImpl.mediaItemIndex = player.currentMediaItemIndex
            // 外部 seek 不应该被当成实际听过；将计时锚点移到新位置。
            historyLastPosition = player.currentPosition.coerceAtLeast(0L)
            historyLastTickAtMs = if (player.isPlaying) android.os.SystemClock.elapsedRealtime() else 0L
        }

        override fun onEvents(player: Player, events: Player.Events) {
            updateListenHistoryProgress()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            this@PlayerStateImpl.repeatMode = repeatMode
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            this@PlayerStateImpl.shuffleModeEnabled = shuffleModeEnabled
        }

        override fun onPlayerErrorChanged(error: PlaybackException?) {
            this@PlayerStateImpl.playerError = error
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            this@PlayerStateImpl.playbackParameters = playbackParameters
        }

        override fun onSeekBackIncrementChanged(seekBackIncrementMs: Long) {
            this@PlayerStateImpl.seekBackIncrement = seekBackIncrementMs
        }

        override fun onSeekForwardIncrementChanged(seekForwardIncrementMs: Long) {
            this@PlayerStateImpl.seekForwardIncrement = seekForwardIncrementMs
        }

        override fun onMaxSeekToPreviousPositionChanged(maxSeekToPreviousPositionMs: Long) {
            this@PlayerStateImpl.maxSeekToPreviousPosition = maxSeekToPreviousPositionMs
        }

        override fun onAudioAttributesChanged(audioAttributes: AudioAttributes) {
            this@PlayerStateImpl.audioAttributes = audioAttributes
        }

        override fun onVolumeChanged(volume: Float) {
            this@PlayerStateImpl.volume = volume
        }

        override fun onDeviceInfoChanged(deviceInfo: DeviceInfo) {
            this@PlayerStateImpl.deviceInfo = deviceInfo
        }

        override fun onDeviceVolumeChanged(volume: Int, muted: Boolean) {
            this@PlayerStateImpl.deviceVolume = volume
            this@PlayerStateImpl.isDeviceMuted = muted
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            this@PlayerStateImpl.videoSize = videoSize
        }

        override fun onCues(cues: CueGroup) {
            this@PlayerStateImpl.cues = cues
        }

        override fun onPlayerError(error: PlaybackException) {
            val mediaItem = player.currentMediaItem
            if (mediaItem?.localConfiguration?.uri?.scheme == "lxs" && !error.isCancellation()) {
                val songId = mediaItem.mediaId
                // 音源搜索播放时 mediaId 与音源返回的 id 不同，两个都标记
                val sourceSongId = mediaItem.localConfiguration?.uri
                    ?.let { parseSourceRequest(it)?.musicInfo?.optString("id") }.orEmpty()
                SourceDiagnostics.log("音源直链播放失败：${error.errorCodeName} ${error.message?.take(140)}")
                SourceUrlCache.clear()
                // 第一次失败：标记该歌曲并立即用网易云重新解析，避免一直卡在坏地址上
                if (!SourceFallback.isFailed(songId)) {
                    SourceFallback.mark(songId)
                    SourceFallback.mark(sourceSongId)
                    SourceDiagnostics.log("已改用网易云重新解析该歌曲")
                    player.seekToDefaultPosition(player.currentMediaItemIndex)
                    player.prepare()
                    player.playWhenReady = true
                    return
                }
            }
            if (context.dataStore.get(autoSkipNextOnErrorKey, false) &&
                player.hasNextMediaItem()
            ) {
                player.seekToNext()
                player.prepare()
                player.playWhenReady = true
            }
        }
    }

    init {
        player.addListener(listener)
    }

    override fun dispose() {
        player.removeListener(listener)
        listenHistoryScope.cancel()
    }
}

/**
 * 判断播放错误是否由协程取消引起（切歌 / 暂停 / 释放播放器）。
 * 这类错误不代表音源不可用，不能据此把歌曲降级。
 */
private fun PlaybackException.isCancellation(): Boolean {
    var cause: Throwable? = this
    while (cause != null) {
        if (cause is kotlinx.coroutines.CancellationException) return true
        cause = cause.cause
    }
    return false
}
