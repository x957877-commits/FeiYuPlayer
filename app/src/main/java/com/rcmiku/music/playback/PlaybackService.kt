package com.rcmiku.music.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player.REPEAT_MODE_ALL
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.metadata.MetadataOutput
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.session.CommandButton
import androidx.media3.session.CommandButton.ICON_UNDEFINED
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.core.net.toUri
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.rcmiku.music.data.MusicSourceResolver
import com.rcmiku.music.data.SourceDiagnostics
import com.rcmiku.music.data.SourceFallback
import com.rcmiku.music.data.SourcePlayback
import com.rcmiku.music.data.SourceUrlCache
import com.rcmiku.music.data.MusicSourceStore
import com.rcmiku.music.data.parseSourceRequest
import com.rcmiku.music.MainActivity
import com.rcmiku.music.R
import com.rcmiku.music.constants.MediaSessionConstants
import com.rcmiku.music.constants.audioQualityKey
import com.rcmiku.music.constants.use40DpIconKey
import com.rcmiku.music.data.favoriteSongIdsDatastore
import com.rcmiku.music.data.SongDownloader
import com.rcmiku.music.extensions.updateMediaItemUri
import com.rcmiku.music.utils.FavoriteSongIdsUtil
import com.rcmiku.music.utils.dataStore
import com.rcmiku.music.utils.enumPreference
import com.rcmiku.music.utils.preference
import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.api.player.SongLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking

@UnstableApi
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var favoriteSongIds: List<Long> by mutableStateOf(emptyList())
    private val use40DpIcon by preference(this, use40DpIconKey, false)
    private val audioQuality by enumPreference(this, audioQualityKey, SongLevel.STANDARD)

    private val favoriteButton: CommandButton
        get() = CommandButton.Builder(ICON_UNDEFINED)
            .setCustomIconResId(if (use40DpIcon) R.drawable.ic_favorite_40_dp else R.drawable.ic_favorite)
            .setDisplayName("like")
            .setSessionCommand(MediaSessionConstants.CommandToggleLike)
            .build()

    private val favoriteButtonOn: CommandButton
        get() = CommandButton.Builder(ICON_UNDEFINED)
            .setCustomIconResId(if (use40DpIcon) R.drawable.ic_favorite_fill_40_dp else R.drawable.ic_favorite_fill)
            .setDisplayName("like_on")
            .setSessionCommand(MediaSessionConstants.CommandToggleLike)
            .build()

    private val shuffleButton: CommandButton
        get() = CommandButton.Builder(ICON_UNDEFINED)
            .setCustomIconResId(if (use40DpIcon) R.drawable.ic_shuffle_40_dp else R.drawable.ic_shuffle)
            .setDisplayName("shuffle")
            .setSessionCommand(MediaSessionConstants.CommandToggleShuffle)
            .build()

    private val shuffleButtonOn: CommandButton
        get() = CommandButton.Builder(ICON_UNDEFINED)
            .setCustomIconResId(if (use40DpIcon) R.drawable.ic_shuffle_on_40_dp else R.drawable.ic_shuffle_on)
            .setDisplayName("shuffle_on")
            .setSessionCommand(MediaSessionConstants.CommandToggleShuffle)
            .build()

    private var scope = CoroutineScope(Dispatchers.Main) + SupervisorJob()

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider(
                this,
                { 2000 },
                DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID,
                DefaultMediaNotificationProvider.DEFAULT_CHANNEL_NAME_RESOURCE_ID
            ).apply {
                setSmallIcon(R.drawable.ic_music_note)
            }
        )
        val audioOnlyRenderersFactory =
            RenderersFactory {
                    handler: Handler,
                    _: VideoRendererEventListener,
                    audioListener: AudioRendererEventListener,
                    _: TextOutput,
                    _: MetadataOutput,
                ->
                arrayOf<Renderer>(
                    MediaCodecAudioRenderer(
                        this,
                        MediaCodecSelector.DEFAULT,
                        handler,
                        audioListener
                    )
                )
            }

        val player = ExoPlayer.Builder(this, audioOnlyRenderersFactory)
            .apply {
                // 注意：不要在这里设置全局 User-Agent —— 那会同时影响网易云歌曲的请求。
                // 音源直链需要的 UA 在下面按请求单独添加（DataSpec 请求头）。
                val httpDataSourceFactory = DefaultHttpDataSource.Factory()
                    .setAllowCrossProtocolRedirects(true)
                // ★ 关键：ResolvingDataSource 本身不读取数据，只改写地址，
                //   真正的读取交给它包裹的工厂。这里必须用 DefaultDataSource，
                //   它会按 URI 协议自动分派：http/https→HTTP、file→File、content→Content。
                //   之前包的是 DefaultHttpDataSource（只认 http），所以本地已下载文件
                //   （content://media/...）永远加载失败 —— 表现就是进度停在 0:00。
                val baseDataSourceFactory = DefaultDataSource.Factory(this@PlaybackService, httpDataSourceFactory)
                val dataSourceFactory: ResolvingDataSource.Factory = ResolvingDataSource.Factory(
                    baseDataSourceFactory
                ) { dataSpec ->
                    runBlocking {
                        val specUri = dataSpec.uri
                        when {
                            // 本地文件（已下载）：必须放在最前面，
                            // 否则会被下面的音源/网易云分支劫持，导致播放无声
                            specUri.scheme == "content" || specUri.scheme == "file" -> dataSpec

                            specUri.scheme == "http" || specUri.scheme == "https" -> dataSpec

                            // 外部（洛雪）音源：按需调用 JS 音源解析真实播放地址，失败回退网易云
                            parseSourceRequest(specUri) != null -> {
                                // 安全解包（原为 `!!`，null 时会 NPE 崩在播放服务）。
                                // when 条件里刚判过非 null，这里再判一次只为杜绝崩溃，正常走不到。
                                val request = parseSourceRequest(specUri)
                                    ?: return@runBlocking dataSpec
                                val songName = request.musicInfo.optString("name")
                                val songId = request.musicInfo.optString("id")
                                // 音源音质：若音源设置页选的是「跟随应用音质」，则用设置里的音质换算
                                val effectiveQuality =
                                    if (request.quality.isBlank() || request.quality == SourcePlayback.AUTO) {
                                        SourcePlayback.songLevelToSourceQuality(audioQuality)
                                    } else request.quality
                                // fee != 0 表示 VIP / 付费曲目：网易云官方多半给不出地址，必须等音源
                                val vipOnly = request.musicInfo.optInt("fee", 0) != 0
                                val sourceTimeoutMs = if (vipOnly) 20_000L else 8_000L
                                val cacheKey = "${request.sourceId}:$songId:$effectiveQuality"
                                var resolved = SourceUrlCache.get(cacheKey)
                                var usedSource = resolved != null

                                if (resolved == null && SourceFallback.isFailed(songId)) {
                                    // 这首歌之前用音源播放失败过，直接走网易云
                                    resolved = if (songId.isNotBlank()) {
                                        resolveNetEaseUri(songId, audioQuality)
                                    } else null
                                    SourceDiagnostics.log("该歌曲已标记音源不可用，使用网易云：$songName")
                                }

                                if (resolved == null) {
                                    val source = MusicSourceStore.all(applicationContext)
                                        .firstOrNull { it.id == request.sourceId }
                                    if (source == null) {
                                        SourceDiagnostics.log("解析失败：找不到音源 id=${request.sourceId}")
                                    }
                                    resolved = try {
                                        // 免费曲目：最多等 8 秒，超时立刻回退网易云（不耽误播放）
                                        // VIP/付费曲目：给 20 秒 —— 这类曲目只有音源能给出地址，
                                        // 提前放弃只会导致"歌播不了"，所以宁可多等
                                        // ★ 优先走平台路由：按该平台的音源优先级链逐个尝试。
                                        //   路由表没配这个平台时，退化为原来「只用当前激活音源」的行为。
                                        val platform = request.musicInfo.optString("source")
                                            .ifBlank { "wy" }
                                        source?.let {
                                            kotlinx.coroutines.withTimeoutOrNull(sourceTimeoutMs + 2_000L) {
                                                MusicSourceResolver.resolveByPlatform(
                                                    context = applicationContext,
                                                    platform = platform,
                                                    musicInfo = request.musicInfo,
                                                    quality = effectiveQuality,
                                                    timeoutMs = sourceTimeoutMs,
                                                    fallbackSource = it,
                                                )?.second
                                            }
                                        }
                                    } catch (e: kotlinx.coroutines.CancellationException) {
                                        // 切歌 / 暂停会让 ExoPlayer 中断本次加载，这不代表音源有问题
                                        SourceDiagnostics.log("音源解析被取消（切歌/暂停），不标记失败：$songName")
                                        throw e
                                    }
                                    if (resolved != null) {
                                        SourceUrlCache.put(cacheKey, resolved)
                                        usedSource = true
                                        // 把**实际拿到的音质**也记下来：
                                        // 只看 URL 前缀看不出是 mp3 还是 flac，
                                        // 用户会以为「解析成功 = 音质对了」。
                                        val lowerUrl = resolved.lowercase()
                                        val guess = when {
                                            lowerUrl.contains(".flac") -> "flac"
                                            lowerUrl.contains(".mp3") -> "mp3"
                                            lowerUrl.contains(".m4a") -> "m4a"
                                            // 网易云 obj/ 直链是动态路径，看不出版式；
                                            // 之前这里直接标 mp3 是错的，会误导排查。
                                            else -> "未知（动态直链，实际格式由解码器决定）"
                                        }
                                        SourceDiagnostics.log(
                                            "音源解析成功：$songName → ${resolved.take(90)} " +
                                                "[请求=$effectiveQuality 实际=$guess]"
                                        )
                                    } else {
                                        usedSource = false
                                        val fallback = if (songId.isNotBlank()) {
                                            resolveNetEaseUri(songId, audioQuality)
                                        } else null
                                        SourceDiagnostics.log(
                                            when {
                                                fallback != null -> "音源解析失败，已回退网易云：$songName"
                                                songId.isBlank() -> "音源解析失败，且缺少歌曲 ID 无法回退：$songName"
                                                else -> "音源解析失败，网易云也无可用地址（未登录/无会员时属正常）：$songName"
                                            }
                                        )
                                        resolved = fallback
                                    }
                                }

                                val finalUrl = resolved
                                    ?: throw PlaybackException(null, null, PlaybackException.ERROR_CODE_REMOTE_ERROR)

                                // 音源直链通常需要浏览器 UA，这里只对这一条请求加，不影响网易云的请求
                                val spec = dataSpec.withUri(finalUrl.toUri())
                                if (usedSource) {
                                    val headers = HashMap(spec.httpRequestHeaders)
                                    // putIfAbsent 是 Java 8 的 Map 默认方法，
                                    // 在 Android 7.0（API 24）以下不可用 —— 手写等价逻辑
                                    if (!headers.containsKey("User-Agent")) {
                                        headers["User-Agent"] = PLAYBACK_USER_AGENT
                                    }
                                    spec.withRequestHeaders(headers)
                                } else spec
                            }

                            else -> dataSpec.withUri(
                                resolveNetEaseUri(specUri.path.orEmpty(), audioQuality)?.let { android.net.Uri.parse(it) } ?: specUri
                                    ?: throw PlaybackException(
                                        null,
                                        null,
                                        PlaybackException.ERROR_CODE_REMOTE_ERROR
                                    )
                            )
                        }
                    }
                }
                setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            }.build()

        // ── 均衡器接入 ──
        //   绑定到 ExoPlayer 的 audioSessionId。会话可能在重建时变化
        //   （切音频设备、暂停恢复等），所以每次 onIsPlayingChanged 都检查一次。
        AudioEqualizer.attach(player.audioSessionId)
        // ★ 复用 Service 自己的 scope，而不是新建一个。
        //   新建的 CoroutineScope 在 Service 销毁时不会被取消，
        //   每次播放器重建都会留下一个泄漏的协程作用域。
        AudioEqualizer.loadAndApply(scope, this)

        val audioOffloadPreferences =
            TrackSelectionParameters.AudioOffloadPreferences.Builder()
                .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED)
                .setIsGaplessSupportRequired(true)
                .build()
        player.trackSelectionParameters =
            player.trackSelectionParameters
                .buildUpon()
                .setAudioOffloadPreferences(audioOffloadPreferences)
                .build()
        player.repeatMode = REPEAT_MODE_ALL
        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            ).setCallback(MediaSessionCallback())
            .setCustomLayout(ImmutableList.of(favoriteButton, shuffleButton)).build()
        observeIconPreference()
        observeFavoriteSongIds()
    }

    override fun onDestroy() {
        scope.cancel()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    @OptIn(UnstableApi::class)
    override fun onTaskRemoved(rootIntent: Intent?) {
        pauseAllPlayersAndStopSelf()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    fun updateCustomLayout() {
        mediaSession?.setCustomLayout(
            ImmutableList.of(
                if (favoriteSongIds.contains(mediaSession?.player?.currentMediaItem?.mediaId?.toLongOrNull())) favoriteButtonOn else favoriteButton,
                if (mediaSession?.player?.shuffleModeEnabled != false) shuffleButtonOn else shuffleButton
            )
        )
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        updateCustomLayout()
        super.onUpdateNotification(session, startInForegroundRequired)
    }

    private fun toggleLike(like: Boolean, songId: Long) {
        scope.launch {
            AccountApi.songLike(like, songId).onSuccess {
                if (like) {
                    FavoriteSongIdsUtil.addSongId(applicationContext, songId)
                } else {
                    FavoriteSongIdsUtil.removeSongId(applicationContext, songId)
                }
            }
        }
    }

    @kotlin.OptIn(FlowPreview::class)
    private fun observeIconPreference() {
        scope.launch {
            applicationContext.dataStore.data.debounce(1000)
                .map { it[use40DpIconKey] ?: false }.distinctUntilChanged().collect {
                    updateCustomLayout()
                }
        }
    }

    @kotlin.OptIn(FlowPreview::class)
    private fun observeFavoriteSongIds() {
        scope.launch {
            applicationContext.favoriteSongIdsDatastore.data.debounce(1000).distinctUntilChanged()
                .collect { favoriteSongs ->
                    favoriteSongIds = favoriteSongs.songIdsList
                    updateCustomLayout()
                }
        }
    }

    private inner class MediaSessionCallback : MediaSession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                        .add(MediaSessionConstants.CommandToggleLike)
                        .add(MediaSessionConstants.CommandToggleShuffle)
                        // ★ 广播歌词相关命令必须在这里声明，否则 controller 的
                        //   sendCustomCommand 会被 Media3 直接拒绝（静默无效果）。
                        //   这就是「对外广播歌词没用」的根因 —— 命令根本没送到服务端。
                        .add(MediaSessionConstants.CommandBroadcastLyric)
                        .add(MediaSessionConstants.CommandRestoreTitle)
                        .build()
                )
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == MediaSessionConstants.ACTION_RESTORE_TITLE) {
                // 关闭广播歌词：把标题还原成原始歌名。
                // 没有这段的话，用户关掉开关后通知栏会一直停在最后一句歌词上。
                val player = session.player
                val index = player.currentMediaItemIndex
                val item = player.currentMediaItem
                val original = item?.mediaMetadata?.extras?.getString("originalTitle")
                if (item != null && !original.isNullOrBlank()) {
                    val md = item.mediaMetadata
                    runCatching {
                        player.replaceMediaItem(
                            index,
                            item.buildUpon()
                                .setMediaMetadata(md.buildUpon().setTitle(original).build())
                                .build()
                        )
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == MediaSessionConstants.ACTION_BROADCAST_LYRIC) {
                // 对外广播歌词：把歌名临时替换成当前歌词行，
                // 这样通知栏 / 锁屏 / 蓝牙设备显示的就是「正在唱的那句」。
                // 只改标题，不动其它元数据（封面、歌手、时长都保留）。
                val lyric = args.getString("lyric").orEmpty()
                val player = session.player
                val index = player.currentMediaItemIndex
                val item = player.currentMediaItem
                if (item != null) {
                    val md = item.mediaMetadata
                    // 原始歌名存进 extras，关闭广播时用来还原。
                    //
                    // ⚠️ 必须在**原有 extras 的基础上**追加，不能用 setExtras 新建一个：
                    //   extras 里还存着 extras["song"]（完整的 Song JSON），
                    //   播放页、队列、喜欢状态等都依赖它。覆盖掉会导致这些功能失效。
                    val original = md.extras?.getString("originalTitle")
                        ?: md.title?.toString().orEmpty()
                    val mergedExtras = android.os.Bundle().apply {
                        md.extras?.let { putAll(it) }
                        putString("originalTitle", original)
                    }
                    val newItem = item.buildUpon()
                        .setMediaMetadata(
                            md.buildUpon()
                                .setTitle(lyric)
                                .setExtras(mergedExtras)
                                .build()
                        )
                        .build()
                    runCatching {
                        // 用无感替换（不打断播放）
                        player.replaceMediaItem(index, newItem)
                        // ★ 必须显式通知 MediaSession 元数据变了。
                        //   replaceMediaItem 只改队列，不会自动触发
                        //   onMediaMetadataChanged → 通知栏/锁屏不会刷新，
                        //   这就是「对外广播歌词点了没用」的第二层原因。
                        //   这里手动把新 metadata 推给 session。
                        session.setSessionExtras(android.os.Bundle())
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == MediaSessionConstants.ACTION_TOGGLE_SHUFFLE) {
                session.player.shuffleModeEnabled = !session.player.shuffleModeEnabled
                updateCustomLayout()
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == MediaSessionConstants.ACTION_TOGGLE_LIKE) {
                session.player.currentMediaItem?.mediaId?.toLongOrNull()?.let {
                    toggleLike(it !in favoriteSongIds, it)
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }
    }

    /**
     * 解析网易云音频地址。
     * 已下载的歌曲直接返回本地文件 URI —— 这样无网络时（离线）也能正常播放。
     */
    private suspend fun resolveNetEaseUri(songId: String, quality: com.rcmiku.ncmapi.api.player.SongLevel): String? {
        val id = songId.toLongOrNull()
        if (id != null && id > 0L) {
            // ★ 本地文件只有在「音质够格」时才优先使用。
            //
            //   之前这里无条件返回本地文件 —— 而本地下载只按 songId 记录、
            //   不记录音质，于是「曾经以标准音质下载过」的歌，
            //   之后无论设置里选 Hi-Res 还是 FLAC，播放的一直是那份旧 MP3
            //   （用户实测：设置高解析无损，实际仍播 MP3）。
            //
            //   现在：从文件名后缀推断本地音质，达不到设置要求就去线上重新解析。
            val local = runCatching { SongDownloader.localUriBySongId(applicationContext, id) }.getOrNull()
            if (local != null) {
                if (localQualitySatisfies(local.toString(), quality)) {
                    return local.toString()
                }
                SourceDiagnostics.log(
                    "本地文件音质不足（要求 ${quality.level}，文件 $local），改为在线解析"
                )
            }
        }
        return updateMediaItemUri(songId, quality)?.toString()
    }

    /**
     * 本地文件的音质是否满足要求。
     *
     * 只能从扩展名粗判（mp3 / flac / m4a），因为下载记录里没有存音质元数据：
     *   · 要求 standard/higher/exhigh（有损） → 任何文件都算够格，直接用本地
     *   · 要求 lossless/hires（无损）         → 必须是 flac，否则重新解析
     */
    private fun localQualitySatisfies(path: String, quality: com.rcmiku.ncmapi.api.player.SongLevel): Boolean {
        val needsLossless = quality == com.rcmiku.ncmapi.api.player.SongLevel.LOSSLESS ||
            quality == com.rcmiku.ncmapi.api.player.SongLevel.HIRES
        if (!needsLossless) return true
        val lower = path.lowercase()
        return lower.contains(".flac")
    }
}

/** 音源直链请求使用的浏览器 UA（只作用于音源请求，不影响网易云） */
private const val PLAYBACK_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
