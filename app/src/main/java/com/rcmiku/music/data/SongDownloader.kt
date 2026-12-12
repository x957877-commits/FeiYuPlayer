package com.rcmiku.music.data

import kotlinx.serialization.json.contentOrNull
import com.rcmiku.music.utils.dataStore
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.rcmiku.ncmapi.api.player.PlayerApi
import com.rcmiku.ncmapi.api.player.SongLevel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * 歌曲下载：音频 + 封面 + 歌词 一并保存到公共目录 Download/FYMusic。
 *
 * - Android 10+ 走 MediaStore（分区存储），无需申请存储权限
 * - 文件名格式「歌手 - 歌曲名」，封面/歌词同名不同后缀
 * - 已下载的歌曲会命中去重检查，提示"已下载"
 */
object SongDownloader {

    private const val REL_PATH = "Download/FYMusic"
    const val COVER_DIR_NAME = "FYMusic"

    enum class Status { WAITING, DOWNLOADING, DONE, FAILED }

    data class Task(
        val songId: Long,
        val title: String,
        val status: Status,
        val progress: Float = 0f,
        val note: String? = null
    )

    data class LocalSong(
        val title: String,
        val artist: String,
        val uri: Uri,
        val name: String,
        val coverUri: Uri? = null,
        val lrcUri: Uri? = null,
        val audioName: String = "",
        /** 音频文件大小（字节），用于下载管理里显示占用与统计总量 */
        val sizeBytes: Long = 0L
    )

    /**
     * 一次下载请求的原始参数。
     *
     * 保留它是为了支持「失败重试」：重试需要重新解析播放地址，
     * 而地址通常有有效期，不能把上次的 URL 缓存下来复用。
     */
    data class DownloadRequest(
        val songId: Long,
        val title: String,
        val artist: String,
        val coverUrl: String?,
        val level: SongLevel,
        val qualityLabel: String
    )

    /**
     * 应用级作用域：下载不能挂在弹窗/页面的作用域上 ——
     * 弹窗一关作用域就被销毁，下载会被立刻取消（表现为"点了没反应"）。
     */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _tasks = MutableStateFlow<Map<Long, Task>>(emptyMap())
    val tasks: StateFlow<Map<Long, Task>> = _tasks.asStateFlow()

    /** 每个歌曲对应的下载协程，用于「取消下载」 */
    private val jobs = java.util.concurrent.ConcurrentHashMap<Long, kotlinx.coroutines.Job>()

    /** 最近的下载参数，用于「失败重试」 */
    private val requests = java.util.concurrent.ConcurrentHashMap<Long, DownloadRequest>()

    /** 文件名：歌手 - 歌曲名（过滤非法字符） */
    fun baseName(artist: String, title: String): String =
        "${artist.ifBlank { "未知歌手" }} - ${title.ifBlank { "未知歌曲" }}"
            .replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), "_")
            .take(120)

    private const val CHANNEL_ID = "fy_download"
    private const val NOTIF_ID = 4711

    @Volatile
    private var appContext: android.content.Context? = null

    private fun update(task: Task) {
        _tasks.value = _tasks.value + (task.songId to task)
        appContext?.let { notifyProgress(it, task) }
    }

    /** 在通知栏显示下载进度（等待中 / 百分比 / 完成 / 失败原因） */
    private fun notifyProgress(context: android.content.Context, task: Task) {
        runCatching {
            val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE)
                as android.app.NotificationManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    android.app.NotificationChannel(
                        CHANNEL_ID, "下载", android.app.NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
            val builder = androidx.core.app.NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(task.title)
                .setOnlyAlertOnce(true)
            when (task.status) {
                Status.WAITING -> builder
                    .setContentText("等待中")
                    .setProgress(100, 0, true)
                    .setOngoing(true)

                Status.DOWNLOADING -> builder
                    .setContentText("下载中 ${(task.progress * 100).toInt()}%")
                    .setProgress(100, (task.progress * 100).toInt(), false)
                    .setOngoing(true)

                Status.DONE -> builder
                    .setContentText(task.note ?: "已完成")
                    .setProgress(0, 0, false)   // 0/0 = 移除进度条
                    .setOngoing(false)
                    .setAutoCancel(true)

                Status.FAILED -> builder
                    .setContentText("失败：${task.note ?: "未知原因"}")
                    .setProgress(0, 0, false)
                    .setOngoing(false)
            }
            nm.notify(NOTIF_ID, builder.build())
        }
    }

    fun clearFinished() {
        _tasks.value = _tasks.value.filterValues { it.status == Status.DOWNLOADING || it.status == Status.WAITING }
    }

    /** 是否已下载（按文件名去重） */
    suspend fun isDownloaded(context: Context, fileName: String): Boolean =
        withContext(Dispatchers.IO) {
            AUDIO_EXTS.any { findByName(context, "$fileName.$it") != null }
        }

    /** 已下载歌曲的本地播放地址（离线播放用） */
    suspend fun localAudioUri(context: Context, fileName: String): Uri? = withContext(Dispatchers.IO) {
        for (ext in AUDIO_EXTS) findByName(context, "$fileName.$ext")?.let { return@withContext it }
        null
    }

    fun download(
        context: Context,
        songId: Long,
        title: String,
        artist: String,
        coverUrl: String?,
        level: SongLevel,
        qualityLabel: String
    ) {
        val fileName = baseName(artist, title)

        // ★ 重复下载保护：同一首歌正在下载时直接忽略再次触发。
        //   没有这层保护的话，用户快速连点两次「下载」，会启动两个协程
        //   写同一个文件 → 内容交错损坏，或最后一份覆盖前一份、
        //   而通知栏出现两条同进度条（且互相打架）。
        val existing = _tasks.value[songId]
        if (existing != null &&
            (existing.status == Status.DOWNLOADING || existing.status == Status.WAITING)
        ) {
            return
        }

        appContext = context.applicationContext
        // 记住参数：失败后「重试」要用它重新解析地址（旧地址可能已过期）
        requests[songId] = DownloadRequest(songId, title, artist, coverUrl, level, qualityLabel)
        update(Task(songId, title, Status.DOWNLOADING, 0f, "$qualityLabel 下载中"))
        val job = scope.launch {
            try {
            // 去重：已下载过是否跳过，由设置开关决定
            //   「跳过已存在的文件」默认开启 —— 避免重复下载浪费流量
            //   关闭后会重新下载并覆盖（用于替换损坏文件）
            val skipExisting = runCatching {
                context.dataStore.data.first()
                    .get(com.rcmiku.music.constants.downloadSkipExistingKey) != false
            }.getOrDefault(true)

            if (skipExisting && isDownloaded(context, fileName)) {
                update(Task(songId, title, Status.DONE, 1f, "已存在，已跳过"))
                return@launch
            }
            runCatching {
                // ① 先走音源解析（与播放同一条链路，可解决 VIP / 版权受限歌曲）
                var url: String? = null
                val activeSourceId = SourcePlayback.activeSourceId()
                if (activeSourceId != null) {
                    url = runCatching {
                        val source = MusicSourceStore.all(context).firstOrNull { it.id == activeSourceId }
                        val info = org.json.JSONObject().apply {
                            put("id", songId)
                            put("name", title)
                            put("singer", artist)
                            put("albumName", "")
                            put("duration", 0)
                            put("fee", 1)
                        }
                        source?.let {
                            MusicSourceResolver.resolve(
                                context, it, info,
                                SourcePlayback.songLevelToSourceQuality(level),
                                20_000L
                            )
                        }
                    }.getOrNull()
                }
                // ② 音源没拿到再走网易云官方地址
                if (url.isNullOrBlank()) {
                    val urlResult = PlayerApi.songPlayUrlV1(songId.toString(), songLevel = level).getOrNull()
                    url = urlResult?.data?.firstOrNull()?.url
                }
                if (url.isNullOrBlank()) throw IllegalStateException("没有可用的音频地址（可能受版权或音质限制）")

                // 校验地址确实是音频直链（避免把 404 页面/JSON 当音频存下来）
                runCatching {
                    val probe = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 8000; readTimeout = 8000
                        setRequestProperty("User-Agent", "Mozilla/5.0")
                    }
                    val type = probe.contentType.orEmpty()
                    val len = probe.contentLengthCompat()
                    val looksAudio = type.startsWith("audio") || type.contains("octet-stream") ||
                        type.contains("mpeg") || type.contains("flac") || type.isBlank()
                    if (!looksAudio || (len in 1..20000)) {
                        throw IllegalStateException("地址不是有效音频（type=$type, size=$len）")
                    }
                }.onFailure {
                    throw IllegalStateException("音频地址校验失败：${it.message}")
                }

                // 读取真实文件头判断封装格式：扩展名/MIME 与实际不符会让播放器选错解码器
                val head = ByteArray(8)
                runCatching {
                    val probe = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 8000; readTimeout = 8000
                        setRequestProperty("User-Agent", "Mozilla/5.0")
                    }
                    probe.inputStream.use { it.read(head) }
                }
                val magic = String(head, 0, 4, Charsets.ISO_8859_1)
                val ext = when {
                    magic.startsWith("fLaC") -> "flac"
                    magic.startsWith("OggS") -> "ogg"
                    // ftyp 出现在第 4 字节（m4a/mp4）
                    String(head, 4, 4, Charsets.ISO_8859_1).startsWith("ftyp") -> "m4a"
                    magic.startsWith("ID3") ||
                        (head[0] == 0xFF.toByte() && (head[1].toInt() and 0xE0) == 0xE0) -> "mp3"
                    else -> if (url.contains("flac", true)) "flac" else "mp3"
                }
                val mime = when (ext) {
                    "flac" -> "audio/flac"
                    "ogg" -> "audio/ogg"
                    "m4a" -> "audio/mp4"
                    else -> "audio/mpeg"
                }
                val audioName = "$fileName.$ext"

                // ① 音频（唯一一份，直接写入公共 Download/FYMusic）
                writeStream(context, audioName, mime) { out ->
                    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15000; readTimeout = 30000
                        setRequestProperty("User-Agent", "Mozilla/5.0")
                    }
                    val total = conn.contentLengthCompat()
                    conn.inputStream.use { input ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        // ★ 进度上报节流：只在「百分比整数位变化」或「距上次超过 300ms」时更新。
                        //
                        //   原来每读 64KB 就 update() 一次 —— 一首 5MB 的歌会触发 ~80 次，
                        //   每次都：① 复制整个 _tasks Map（StateFlow 发射）
                        //          ② 走一遍通知构建 + nm.notify()
                        //   结果是下载时 UI 频繁重组、通知栏数字狂闪、还白白耗电。
                        //   节流后视觉上更平滑，开销降到原来的 1/10 以下。
                        var lastPercent = -1
                        var lastEmitAt = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) {
                                val percent = (done * 100 / total).toInt()
                                val now = android.os.SystemClock.elapsedRealtime()
                                val percentChanged = percent != lastPercent
                                val throttled = now - lastEmitAt >= 300L
                                val isFinal = percent >= 100
                                if (percentChanged && (throttled || isFinal)) {
                                    lastPercent = percent
                                    lastEmitAt = now
                                    update(
                                        Task(songId, title, Status.DOWNLOADING, (done.toFloat() / total).coerceIn(0f, 1f), "$qualityLabel 下载中")
                                    )
                                }
                            }
                        }
                    }
                } ?: throw IllegalStateException("写入失败")

                // 完成状态 + 本地索引：音频写完就立刻落库，
                // 绝不能因为后面封面/歌词卡住而停在"下载中"（之前通知栏卡100%就是这么来的）
                prefs(context).edit().putString(songId.toString(), fileName).apply()
                update(Task(songId, title, Status.DONE, 1f, "已保存到 Download/$COVER_DIR_NAME"))

                // ── ③ 封面 / 歌词：按设置里的开关决定做什么 ──
                val prefsNow = runCatching { context.dataStore.data.first() }.getOrNull()

                // ③-1 下载封面字节（内嵌要用，也用于写私有缓存）
                //
                // 注意：VIP 曲目走音源解析播放，它的 mediaMetadata 可能来自音源返回的
                // 信息而不是网易云歌曲对象，artworkUri 有可能是空 / 非 http。
                // 因此这里做两级兜底：
                //   ① 用传入的 coverUrl（通常是 al.picUrl）
                //   ② 拿不到时，用 songId 反查一次歌曲详情取封面
                var coverBytes: ByteArray? = null
                var effectiveCoverUrl = coverUrl?.takeIf { it.isNotBlank() }

                if (effectiveCoverUrl == null || !effectiveCoverUrl.startsWith("http")) {
                    // 兜底：按 songId 查一次详情
                    effectiveCoverUrl = runCatching {
                        kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                            PlayerApi.songCoverUrl(songId)
                        }
                    }.getOrNull()?.takeIf { it.startsWith("http") }
                    android.util.Log.i(
                        "SongDownloader",
                        "封面兜底查询 songId=$songId → ${effectiveCoverUrl ?: "仍未取到"}"
                    )
                }

                effectiveCoverUrl?.let { c ->
                    coverBytes = runCatching {
                        val conn = (URL(c).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 8000
                            readTimeout = 12000
                            setRequestProperty("User-Agent", "Mozilla/5.0")
                            setRequestProperty("Referer", "https://music.163.com/")
                        }
                        conn.inputStream.use { it.readBytes() }
                    }.getOrNull()
                    android.util.Log.i(
                        "SongDownloader",
                        "封面下载 ${if (coverBytes != null) "成功 ${coverBytes!!.size} 字节" else "失败"} ← $c"
                    )
                    coverBytes?.let { bytes ->
                        runCatching {
                            savePrivate(context, "$fileName.jpg") { out -> out.write(bytes) }
                        }
                    }
                }

                // ③-2 拉取歌词（限时，接口无超时会永久挂起）
                val lyricText: String? = runCatching<String?> {
                    kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                        PlayerApi.songLyric(songId).getOrNull()?.lrc?.lyric
                            ?.takeIf { it.isNotBlank() }
                            ?.let { sanitizeLyric(it) }
                    }
                }.getOrNull()

                // ③-3 内嵌封面到音频标签
                if (prefsNow?.get(com.rcmiku.music.constants.downloadEmbedCoverKey) != false &&
                    coverBytes != null
                ) {
                    runCatching {
                        // 用「已知目录 + 文件名」定位，比解析 content:// 可靠
                        val audioFile = AUDIO_EXTS.asSequence()
                            .mapNotNull { AudioTagWriter.resolveAudioFile("$fileName.$it") }
                            .firstOrNull()
                        if (audioFile != null) {
                            AudioTagWriter.embedCover(android.net.Uri.fromFile(audioFile), coverBytes!!)
                        }
                    }
                }

                // ③-4 内嵌歌词到音频标签
                if (prefsNow?.get(com.rcmiku.music.constants.downloadEmbedLyricKey) != false &&
                    !lyricText.isNullOrBlank()
                ) {
                    runCatching {
                        val audioFile = AUDIO_EXTS.asSequence()
                            .mapNotNull { AudioTagWriter.resolveAudioFile("$fileName.$it") }
                            .firstOrNull()
                        if (audioFile != null) {
                            AudioTagWriter.embedLyric(android.net.Uri.fromFile(audioFile), lyricText)
                        }
                    }
                }

                // ③-5 同时保存 .lrc 文件（可选，默认开）
                if (prefsNow?.get(com.rcmiku.music.constants.downloadSaveLrcFileKey) != false &&
                    !lyricText.isNullOrBlank()
                ) {
                    runCatching {
                        savePrivate(context, "$fileName.lrc") { out ->
                            out.write(lyricText.toByteArray())
                        }
                    }
                }


            }.onFailure {
                update(Task(songId, title, Status.FAILED, 0f, it.message ?: "下载失败"))
            }
            } finally {
                // 兜底：任何异常路径下都不能让状态停在"下载中"
                if (_tasks.value[songId]?.status == Status.DOWNLOADING) {
                    update(Task(songId, title, Status.FAILED, 0f, "中断（请重试）"))
                }
                jobs.remove(songId)
            }
        }
        // 同一首歌重复点下载：先取消上一个，避免两个协程同时写同一个文件
        jobs.put(songId, job)?.cancel()
    }

    /** 取消进行中的下载（保留失败状态，便于重试）。 */
    fun cancel(songId: Long) {
        val task = _tasks.value[songId] ?: return
        if (task.status != Status.DOWNLOADING && task.status != Status.WAITING) return
        jobs.remove(songId)?.cancel()
        update(task.copy(status = Status.FAILED, progress = 0f, note = "已取消"))
    }

    /** 重试一次失败的下载（重新解析地址，不复用旧 URL）。 */
    fun retry(context: Context, songId: Long) {
        val request = requests[songId] ?: return
        val task = _tasks.value[songId]
        if (task != null && (task.status == Status.DOWNLOADING || task.status == Status.WAITING)) return
        download(
            context = context,
            songId = request.songId,
            title = request.title,
            artist = request.artist,
            coverUrl = request.coverUrl,
            level = request.level,
            qualityLabel = request.qualityLabel
        )
    }

    /** 已下载歌曲占用的总字节数。 */
    suspend fun totalSizeBytes(context: Context): Long = withContext(Dispatchers.IO) {
        list(context).sumOf { it.sizeBytes }
    }

    /** 列出已下载歌曲：从公共 Download/FYMusic 读取，封面/歌词在私有目录 */
    suspend fun list(context: Context): List<LocalSong> = withContext(Dispatchers.IO) {
        val result = mutableListOf<LocalSong>()
        // MediaStore.Downloads 是 API 29 才有的集合。
        // Android 5.0~9 上直接查询会抛 IllegalArgumentException
        // （虽然被 runCatching 兜住不会崩，但每次都会刷一条异常日志）。
        // 低版本下载走私有目录，这里直接返回空即可。
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
            return@withContext result
        }
        runCatching {
            context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    MediaStore.MediaColumns.SIZE
                ),
                null, null, null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val pathIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
                val sizeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx) ?: continue
                    val path = cursor.getString(pathIdx) ?: ""
                    if (!path.contains(COVER_DIR_NAME)) continue
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (ext !in AUDIO_EXTS) continue
                    val base = name.substringBeforeLast('.')
                    val dash = base.indexOf(" - ")
                    result += LocalSong(
                        title = if (dash > 0) base.substring(dash + 3) else base,
                        artist = if (dash > 0) base.substring(0, dash) else "",
                        uri = findByName(context, name) ?: continue,
                        name = base,
                        coverUri = privateUri(context, "$base.jpg"),
                        lrcUri = privateUri(context, "$base.lrc"),
                        audioName = name,
                        sizeBytes = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                    )
                }
            }
        }
        result.sortedBy { it.title }
    }

    /** 按歌曲 ID 找本地音频（离线播放接管用） */
    suspend fun localUriBySongId(context: Context, songId: Long): Uri? = withContext(Dispatchers.IO) {
        val name = prefs(context).getString(songId.toString(), null) ?: return@withContext null
        localAudioUri(context, name)
    }

    /** 按歌曲 ID 读本地歌词（离线歌词用） */
    suspend fun readLocalLyricBySongId(context: Context, songId: Long): String? = withContext(Dispatchers.IO) {
        val name = prefs(context).getString(songId.toString(), null) ?: return@withContext null
        runCatching { privateFile(context, "$name.lrc")?.readText() }.getOrNull()
    }

    /** 按歌曲 ID 取本地封面 */
    suspend fun localCoverBySongId(context: Context, songId: Long): Uri? = withContext(Dispatchers.IO) {
        val name = prefs(context).getString(songId.toString(), null) ?: return@withContext null
        privateUri(context, "$name.jpg")
    }

    private val AUDIO_EXTS = listOf("flac", "mp3", "m4a", "ogg")
    private const val PREF_NAME = "fy_downloads"
    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    suspend fun delete(context: Context, item: LocalSong) = withContext(Dispatchers.IO) {
        runCatching { prefs(context).edit().remove(item.name).apply() }
        // 音频（公共目录）
        runCatching { context.contentResolver.delete(item.uri, null, null) }
        // 封面 / 歌词（私有目录）
        runCatching { privateFile(context, "${item.name}.jpg")?.delete() }
        runCatching { privateFile(context, "${item.name}.lrc")?.delete() }
        Unit
    }

    /** 批量删除（下载管理里的「清空全部」）。 */
    suspend fun deleteAll(context: Context, items: List<LocalSong>) = withContext(Dispatchers.IO) {
        items.forEach { delete(context, it) }
        Unit
    }

    /** 读取本地歌词（离线显示用） */
    suspend fun readLocalLyric(context: Context, item: LocalSong): String? = withContext(Dispatchers.IO) {
        runCatching {
            val uri = item.lrcUri ?: return@runCatching null
            context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
        }.getOrNull()
    }

    /* ── 内部工具 ── */

    /**
     * 封面 / 歌词存放在应用私有目录：
     * 不放 MediaStore，避免被系统当成图片索引进相册（用户不希望歌封面出现在相册里）。
     */
    private fun privateDir(context: Context): java.io.File =
        java.io.File(context.getExternalFilesDir(null), COVER_DIR_NAME).apply { if (!exists()) mkdirs() }

    private fun savePrivate(context: Context, name: String, write: (java.io.OutputStream) -> Unit) {
        runCatching {
            java.io.FileOutputStream(java.io.File(privateDir(context), name)).use { write(it) }
        }
    }

    private fun privateFile(context: Context, name: String): java.io.File? =
        java.io.File(privateDir(context), name).takeIf { it.exists() }

    private fun privateUri(context: Context, name: String): Uri? =
        privateFile(context, name)?.let { Uri.fromFile(it) }

    private fun findByName(context: Context, name: String): Uri? {
        // 同上：Android 10 以下没有 Downloads 集合，直接返回 null
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return null
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val args = arrayOf(name, "%$COVER_DIR_NAME%")
        context.contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, projection, selection, args, null)
            ?.use { c ->
                if (c.moveToFirst()) {
                    val id = c.getLong(c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
                    return Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id.toString())
                }
            }
        return null
    }

    private fun writeStream(
        context: Context,
        fileName: String,
        mime: String,
        write: (OutputStream) -> Unit
    ): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, REL_PATH)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            } else {
                put(MediaStore.MediaColumns.DATA, "${Environment.getExternalStorageDirectory()}/$REL_PATH/$fileName")
            }
        }
        // MediaStore.Downloads 是 API 29 才有的集合，低版本直接引用会抛
        // NoSuchFieldError（class 验证阶段就炸，连 try 都进不去）。
        // Android 5.0~9 走传统 File 输出（已经在 values 里用 DATA 指定路径）。
        val collection = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            MediaStore.Downloads.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Files.getContentUri("external")
        }
        val uri = context.contentResolver.insert(collection, values) ?: return null
        try {
            context.contentResolver.openOutputStream(uri)?.use { out -> write(out) }
        } finally {
            // 关键：无论写入成功还是抛异常，都必须解除 IS_PENDING，
            // 否则文件对播放器/其他应用始终不可读（表现为"下载完却播不出声"）
            val done = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            runCatching { context.contentResolver.update(uri, done, null, null) }
        }
        return uri
    }
}


/**
 * `URLConnection.getContentLengthLong()` 的兼容版本。
 *
 * 该方法是 Java 7 加的，但 **Android 直到 API 24（7.0）才有** ——
 * 在 5.0/6.0 上直接调用会抛 NoSuchMethodError，整个下载链路直接崩。
 * 低版本退回 `getContentLength()`（int，2GB 以内够用）。
 */
private fun java.net.URLConnection.contentLengthCompat(): Long =
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
        contentLengthLong
    } else {
        getHeaderField("Content-Length")?.toLongOrNull() ?: contentLength.toLong()
    }

/**
 * 清洗歌词文本。
 *
 * 网易云对一部分曲目（尤其新歌）的 `lrc.lyric` 字段返回的**不是标准 LRC**，
 * 而是它内部的逐字歌词 JSON：
 *   {"t":0,"c":[{"tx":"作曲 : xxx"},{"tx":"...","li":"...","or":"..."}]}
 * 这种内容写进音频标签后，播放器读出来是一串乱码。
 *
 * 这里做两件事：
 *   ① 如果是上述 JSON 格式，提取每行的 tx（正文）+ 时间 t，重新拼成标准 LRC；
 *   ② 如果是正常 LRC（以 [ 开头），原样返回。
 */
private fun sanitizeLyric(raw: String): String {
    val text = raw.trim()
    if (text.isEmpty()) return raw
    // 正常 LRC 直接返回
    if (text.startsWith("[")) return raw
    // 不是 JSON 对象也原样返回
    if (!text.startsWith("{")) return raw

    return runCatching {
        val root = kotlinx.serialization.json.Json.parseToJsonElement(text)
            .let { it as? kotlinx.serialization.json.JsonObject }
            ?: return raw
        val lines = root["c"] as? kotlinx.serialization.json.JsonArray ?: return raw
        val sb = StringBuilder()
        for (elem in lines) {
            val obj = elem as? kotlinx.serialization.json.JsonObject ?: continue
            val tx = (obj["tx"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull ?: continue
            val t = (obj["t"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.toLongOrNull()
            if (t == null) {
                // 无时间戳的信息行（作曲/作词）直接放在最前面
                if (sb.isEmpty()) sb.append(tx).append('\n')
                continue
            }
            val min = t / 60000
            val sec = (t % 60000) / 1000
            val cs = (t % 1000) / 10
            sb.append(String.format("[%02d:%02d.%02d]%s\n", min, sec, cs, tx))
        }
        val result = sb.toString().trim()
        android.util.Log.i("SongDownloader", "歌词格式转换：JSON → LRC，${result.lines().size} 行")
        if (result.isBlank()) raw else result
    }.getOrElse { raw }
}
