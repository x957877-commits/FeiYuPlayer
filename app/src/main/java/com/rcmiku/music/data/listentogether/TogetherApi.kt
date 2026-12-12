package com.rcmiku.music.data.listentogether

import com.rcmiku.ncmapi.api.raw.RawApi
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.utils.HttpManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.IOException

/** 一起听房间成员 */
data class TogetherMember(
    val id: String,
    val name: String,
    val avatarUrl: String?,
)

/** 一起听房间 */
data class TogetherRoom(
    val id: String,
    val creatorId: String,
    val users: List<TogetherMember>,
) {
    fun memberName(userId: String?): String? =
        users.firstOrNull { it.id == userId }?.name
}

/** 一起听会话状态 */
data class TogetherState(
    val room: TogetherRoom? = null,
    val isHost: Boolean = false,
    val selfUserId: String? = null,
    val lastError: String? = null,
) {
    val active: Boolean get() = room != null

    /** 房主是否还在成员列表里（网易云没有专用暂离字段，用它推导） */
    val hostPresent: Boolean
        get() = room?.users?.any { it.id == room.creatorId } ?: false

    /** 我是听众且房主已不在：处于「等待房主」状态 */
    val waitingForHost: Boolean get() = active && !isHost && !hostPresent

    val selfMember: TogetherMember?
        get() = selfUserId?.let { id -> room?.users?.firstOrNull { it.id == id } }

    /** 除我以外的成员 */
    val otherMembers: List<TogetherMember>
        get() = room?.users?.filter { it.id != selfUserId }.orEmpty()
}

/** 一次 sync/playlist/get 返回的播放快照 */
data class TogetherSnapshot(
    val displaySongIds: List<Long>,
    val randomSongIds: List<Long>,
    val playMode: String?,
    val targetSongId: Long?,
    val formerSongId: Long?,
    val progressMs: Long,
    val isPlaying: Boolean,
    val commandUserId: String?,
    val commandType: String?,
    /** 服务端序号，用于判断是不是同一条命令 */
    val serverSeq: Long = -1L,
    /** 客户端序号（我们上报时带的 clientSeq 会被原样回显） */
    val clientSeq: Long = -1L,
)

/**
 * 网易云「一起听」接口。
 *
 * 端点家族与官方客户端一致（`/api/listen/together` 前缀，全部走 eapi 加密）：
 *  - 房间生命周期：create / check / invitation accept / status / end
 *  - 同步循环：sync/playlist/get（拉快照）+ heartbeat（上报心跳）
 *  - 上报：sync/list/command/report（队列）+ play/command/report（播放命令）
 *
 * 移植自像素播放器（XiangsuPlayerHQ）的 ListenTogetherApi，
 * 请求改走本项目自己的 [RawApi]。
 *
 * 所有解析均为防御式：字段缺失或类型漂移时降级而不是抛错。
 */
object TogetherApi {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** status/get 的空响应重试次数 */
    private const val STATUS_GET_ATTEMPTS = 3

    // ───────────────────────── 房间生命周期 ─────────────────────────

    /** 创建一起听房间（房主） */
    suspend fun createRoom(): TogetherRoom = withContext(Dispatchers.IO) {
        val root = RawApi.eapi(
            "/api/listen/together/room/create",
            mapOf("refer" to "songplay_more"),
        ).getOrThrow()
        parseRoom(root.obj("data").obj("roomInfo"))
            ?: throw IOException("网易云没有返回有效的一起听房间")
    }

    /** 查询当前账号所在的一起听房间；不在房间时返回 null */
    suspend fun roomStatus(): TogetherRoom? = withContext(Dispatchers.IO) {
        // status/get 固定走 weapi，只在**空响应**时降级 eapi：
        // 真实的服务端错误（登录失效等）必须原样抛出，
        // 否则会被伪装成「不在房间」，房间会莫名其妙消失。
        var sawEmpty = false
        for (attempt in 0 until STATUS_GET_ATTEMPTS) {
            val r = runCatching {
                RawApi.weapi("/api/listen/together/status/get").getOrThrow()
            }
            r.getOrNull()?.let { return@withContext parseStatus(it) }
            val err = r.exceptionOrNull()
            if (err?.message?.contains("空") == true || err is EmptyResponse) {
                sawEmpty = true
                if (attempt < STATUS_GET_ATTEMPTS - 1) {
                    kotlinx.coroutines.delay(180L * (attempt + 1))
                }
            } else {
                throw err ?: IOException("一起听状态查询失败")
            }
        }
        if (!sawEmpty) return@withContext null
        parseStatus(RawApi.eapi("/api/listen/together/status/get").getOrThrow())
    }

    /** 检查房间是否可加入；可加入返回 null，否则返回原因 */
    suspend fun checkRoomUnjoinableReason(roomId: String): String? =
        withContext(Dispatchers.IO) {
            val root = RawApi.eapi(
                "/api/listen/together/room/check",
                mapOf("roomId" to roomId),
            ).getOrThrow()
            val data = root.obj("data").takeIf { it.isNotEmpty() }
                ?: throw IOException(root.str("message").ifBlank { "房间状态未知" })

            val joinable = data.bool("joinable") || data.bool("canJoin")
            if (joinable) return@withContext null

            val status = data.str("status").trim()
            val type = data.str("type").trim()
            val serverMessage = root.str("message").ifBlank { root.str("msg") }.trim()
            when {
                status.equals("FULL", true) -> "一起听房间人数已满"
                status.equals("END", true) || status.equals("ENDED", true) ||
                    status.equals("CLOSED", true) -> "一起听房间已结束"
                serverMessage.isNotBlank() -> serverMessage
                status.isNotBlank() -> "该房间当前无法加入（status=$status）"
                type.isNotBlank() -> "该房间当前无法加入（type=$type）"
                else -> "该房间当前无法加入"
            }
        }

    /** 接受邀请加入房间 */
    suspend fun acceptInvite(roomId: String, inviterId: String): TogetherRoom =
        withContext(Dispatchers.IO) {
            val root = RawApi.eapi(
                "/api/listen/together/play/invitation/accept",
                mapOf(
                    "refer" to "inbox_invite",
                    "roomId" to roomId,
                    "inviterId" to inviterId,
                ),
            ).getOrThrow()
            parseRoom(root.obj("data").obj("roomInfo"))
                ?: throw IOException("加入成功，但未能读取房间信息")
        }

    /** 结束一起听（房主） */
    suspend fun endRoom(roomId: String) = withContext(Dispatchers.IO) {
        RawApi.eapi("/api/listen/together/end/v2", mapOf("roomId" to roomId)).getOrThrow()
        Unit
    }

    // ───────────────────────── 同步 ─────────────────────────

    /**
     * 拉取房间播放快照（队列 + 播放命令）。
     *
     * 播放/暂停状态的字段位置在服务端不稳定
     * （playCommand.playStatus / data.playStatus / 只有 commandType），
     * 这里按优先级逐个尝试，都拿不到才退化为「按命令类型推断」。
     */
    suspend fun playback(roomId: String): TogetherSnapshot = withContext(Dispatchers.IO) {
        val root = RawApi.eapi(
            "/api/listen/together/sync/playlist/get",
            mapOf("roomId" to roomId),
        ).getOrThrow()
        val data = root.obj("data").takeIf { it.isNotEmpty() }
            ?: throw IOException("房间暂时没有播放数据")
        val playlist = data.obj("playlist")
        val command = data.obj("playCommand")

        val displayIds = playlist.longList("displaySongIds")
        val randomIds = playlist.longList("randomSongIds")
        val target = command.long("targetSongId").takeIf { it > 0L }
            ?: data.long("targetSongId").takeIf { it > 0L }
        val former = command.long("formerSongId").takeIf { it > 0L }
        val progress = command.long("progress").takeIf { it > 0L }
            ?: data.long("progress")
        val cmdType = command.str("commandType").ifBlank { null }

        val playing = when {
            command.containsKey("playStatus") -> command.bool("playStatus")
            data.containsKey("playStatus") -> data.bool("playStatus")
            cmdType != null -> !cmdType.equals("PAUSE", true)
            else -> true
        }

        TogetherSnapshot(
            displaySongIds = displayIds,
            randomSongIds = randomIds,
            playMode = playlist.str("playMode").ifBlank { null },
            targetSongId = target,
            formerSongId = former,
            progressMs = progress,
            isPlaying = playing,
            commandUserId = command.str("userId").ifBlank { null },
            commandType = cmdType,
            serverSeq = command.long("serverSeq").takeIf { it > 0L }
                ?: data.long("sequence").takeIf { it > 0L }
                ?: -1L,
            clientSeq = command.long("clientSeq").takeIf { it > 0L } ?: -1L,
        )
    }

    /** 上报心跳（保持房间活跃） */
    suspend fun heartbeat(roomId: String) = withContext(Dispatchers.IO) {
        RawApi.eapi(
            "/api/listen/together/heartbeat",
            mapOf("roomId" to roomId, "refer" to "songplay_more"),
        ).getOrThrow()
        Unit
    }

    /**
     * 上报播放命令（PLAY / PAUSE / NEXT / PREV / GOTO / PROGRESS）。
     *
     * 房主每次切歌、暂停、拖动进度都要上报，否则听众端不同步。
     */
    /**
     * 上报播放命令。
     *
     * ⚠️ 协议要求所有字段塞进一个叫 `commandInfo` 的 JSON 字符串里，
     * 而不是平铺成顶层参数。之前平铺传参导致服务端解析不到 commandType，
     * 表现就是房主切歌/暂停对方完全没反应。
     *
     * 字段对照（与像素播放器一致）：
     *  - commandType : PLAY / PAUSE / NEXT / PREV / GOTO / PROGRESS
     *  - progress    : 当前播放位置（毫秒）
     *  - playStatus  : PLAY / PAUSE（必填，服务端据此校正播放态）
     *  - formerSongId: 上一首 id，空时填 "-1"
     *  - targetSongId: 目标歌曲 id
     *  - clientSeq   : 递增序号，服务端用它丢弃乱序的旧命令
     */
    private val commandSeq = java.util.concurrent.atomic.AtomicInteger(1)

    suspend fun reportPlayCommand(
        roomId: String,
        commandType: String,
        targetSongId: Long? = null,
        progressMs: Long? = null,
        formerSongId: Long? = null,
        isPlaying: Boolean = true,
    ) = withContext(Dispatchers.IO) {
        val songId = targetSongId ?: 0L
        if (songId <= 0L) return@withContext

        val commandInfo = buildString {
            append("{")
            append("\"commandType\":\"").append(commandType).append("\",")
            append("\"progress\":").append(progressMs?.coerceAtLeast(0L) ?: 0L).append(",")
            append("\"playStatus\":\"").append(if (isPlaying) "PLAY" else "PAUSE").append("\",")
            append("\"formerSongId\":\"").append(formerSongId ?: -1L).append("\",")
            append("\"targetSongId\":\"").append(songId).append("\",")
            append("\"clientSeq\":").append(commandSeq.getAndIncrement().coerceAtLeast(1))
            append("}")
        }
        val params = buildMap<String, Any?> {
            put("roomId", roomId)
            put("commandInfo", commandInfo)
        }
        RawApi.eapi("/api/listen/together/play/command/report", params).getOrThrow()
        Unit
    }

    /** 队列版本号，每次上报递增；服务端靠它丢弃过期的 REPLACE */
    private val queueVersion = java.util.concurrent.atomic.AtomicInteger(1)

    /**
     * 上报房间队列（REPLACE）。
     *
     * ⚠️ 同播放命令一样，参数必须包进一个叫 `playlistParam` 的 JSON 字符串，
     * 之前平铺传 displaySongIds/randomSongIds 服务端根本不认，
     * 导致听众那边队列一直是空的 —— 房主切下一曲时听众找不到目标歌，
     * 就只能干等着。这是「房主控制不了下一曲」的另一半原因。
     *
     * 字段对照（与像素播放器一致）：
     *  - version      : [{userId, version}] 数组，不是单个数字
     *  - displayList  : 展示顺序队列（**字符串** id 数组）
     *  - randomList   : 随机顺序队列（同上，空时回落 displayList）
     *  - anchorSongId : 锚点歌曲，空串
     *  - anchorPosition: 锚点位置，-1
     */
    suspend fun reportQueue(
        roomId: String,
        songIds: List<Long>,
        userId: String = "",
        playMode: String = "LOOP",
        targetSongId: Long? = null,
    ) = withContext(Dispatchers.IO) {
        val display = songIds.filter { it > 0L }.distinct()
        if (display.isEmpty()) return@withContext
        val random = display

        fun arr(ids: List<Long>) = ids.joinToString(",", "[", "]") { "\"$it\"" }

        val versionArr = "[{\"userId\":\"$userId\",\"version\":${queueVersion.getAndIncrement().coerceAtLeast(1)}}]"
        val playlistParam = buildString {
            append("{")
            append("\"commandType\":\"REPLACE\",")
            append("\"version\":").append(versionArr).append(",")
            append("\"anchorSongId\":\"\",")
            append("\"anchorPosition\":-1,")
            append("\"randomList\":").append(arr(random)).append(",")
            append("\"displayList\":").append(arr(display))
            append("}")
        }
        val params = buildMap<String, Any?> {
            put("roomId", roomId)
            put("playlistParam", playlistParam)
        }
        RawApi.eapi("/api/listen/together/sync/list/command/report", params).getOrThrow()
        Unit
    }


    /**
     * 按 songId 批量取歌曲详情。
     *
     * 用途：听众端收到房主的队列（只有 id 列表）后，必须把 id 换回完整的
     * [Song] 才能重建播放队列 —— 否则 listener 拿着 id 却没法建 MediaItem，
     * 房主切下一曲时它就只能干等着。
     *
     * 走 `/weapi/v3/song/detail`，`c` 参数是 `[{"id":1},{"id":2}]` 这种形式。
     */
    suspend fun songsByIds(ids: List<Long>): List<Song> = withContext(Dispatchers.IO) {
        val valid = ids.filter { it > 0L }.distinct()
        if (valid.isEmpty()) return@withContext emptyList()
        runCatching {
            val c = valid.joinToString(",", "[", "]") { "{\"id\":$it}" }
            val body = HttpManager.request(
                url = "/weapi/v3/song/detail",
                data = mapOf("c" to c),
                crypto = HttpManager.CryptoType.WEAPI,
            )
            val root = json.parseToJsonElement(body).jsonObject
            val songs = root["songs"] ?: return@runCatching emptyList()
            json.decodeFromJsonElement(
                kotlinx.serialization.builtins.ListSerializer(Song.serializer()),
                songs,
            )
        }.getOrDefault(emptyList())
    }

    /** 当前登录用户的网易云 uid（字符串形式，用于和房间成员比对）。 */
    suspend fun selfUserId(): String? = withContext(Dispatchers.IO) {
        runCatching {
            val root = RawApi.weapi("/api/nuser/account/get").getOrThrow()
            val profile = root.obj("profile")
            profile.long("userId").takeIf { it > 0L }?.toString()
                ?: root.obj("account").long("id").takeIf { it > 0L }?.toString()
        }.getOrNull()
    }

    // ───────────────────────── 解析 ─────────────────────────

    private fun parseStatus(root: JsonObject): TogetherRoom? {
        val data = root.obj("data").takeIf { it.isNotEmpty() } ?: return null
        val roomInfo = data.obj("roomInfo")
        val inRoom = if (data.containsKey("inRoom")) data.bool("inRoom")
        else roomInfo.isNotEmpty()
        if (!inRoom) return null
        return parseRoom(roomInfo)
    }

    private fun parseRoom(o: JsonObject): TogetherRoom? {
        if (o.isEmpty()) return null
        val roomId = o.str("roomId").ifBlank {
            o.str("id").ifBlank { o.long("roomId").takeIf { it > 0 }?.toString() ?: "" }
        }
        if (roomId.isBlank()) return null

        // ★ 成员数组字段名是 roomUsers（不是 users），且外层套了一层 userInfo。
        //   之前只找 "users" → 永远解析不到成员，用户看到「成员（0）」。
        //   两种都兼容：官方客户端与不同接口版本返回结构不完全一致。
        val rawUsers = o.list("roomUsers").ifEmpty { o.list("users") }
        val users = rawUsers.mapNotNull { el ->
            val entry = el as? JsonObject ?: return@mapNotNull null
            // 成员项可能是 { userInfo: {...} } 也可能是平铺的
            val profile = entry.obj("userInfo").takeIf { it.isNotEmpty() } ?: entry
            val id = profile.str("userId").ifBlank {
                profile.long("userId").takeIf { it > 0L }?.toString()
                    ?: profile.long("id").takeIf { it > 0L }?.toString() ?: ""
            }
            if (id.isBlank() || id == "0") return@mapNotNull null
            TogetherMember(
                id = id,
                name = profile.str("nickname").ifBlank {
                    profile.str("name").ifBlank { "网易云用户" }
                },
                avatarUrl = profile.str("avatarUrl").ifBlank { null },
            )
        }
        val creatorId = o.str("creatorId").ifBlank {
            o.long("creatorId").takeIf { it > 0L }?.toString()
                ?: users.firstOrNull()?.id ?: ""
        }
        return TogetherRoom(id = roomId, creatorId = creatorId, users = users)
    }

    class EmptyResponse : IOException("空响应")

    // ───────────────────────── JSON 便捷读取 ─────────────────────────

    private fun JsonObject.obj(key: String): JsonObject =
        (this[key] as? JsonObject) ?: JsonObject(emptyMap())

    private fun JsonObject.list(key: String): List<kotlinx.serialization.json.JsonElement> =
        (this[key] as? JsonArray)?.toList() ?: emptyList()

    private fun JsonObject.longList(key: String): List<Long> =
        list(key).mapNotNull { it.jsonPrimitive.longOrNull }

    private fun JsonObject.str(key: String): String =
        runCatching { (this[key])?.jsonPrimitive?.contentOrNull ?: "" }.getOrElse { "" }

    private fun JsonObject.long(key: String): Long =
        runCatching { (this[key])?.jsonPrimitive?.longOrNull ?: 0L }.getOrElse { 0L }

    private fun JsonObject.int(key: String): Int =
        runCatching { (this[key])?.jsonPrimitive?.intOrNull ?: 0 }.getOrElse { 0 }

    private fun JsonObject.bool(key: String): Boolean =
        runCatching { (this[key])?.jsonPrimitive?.booleanOrNull ?: false }.getOrElse { false }
}

/**
 * 生成一起听邀请链接（房主分享用）。
 *
 * 格式与官方客户端一致：
 * `https://st.music.163.com/listen-together/share/?roomId=...&inviterId=...`
 *
 * 好友点开会被网易云 App 唤起并加入同一房间；
 * 在第三方客户端里则需要手动把 roomId / inviterId 填进来。
 */
fun buildTogetherInviteLink(room: TogetherRoom, songId: Long? = null): String {
    val inviter = room.creatorId.ifBlank { room.users.firstOrNull()?.id.orEmpty() }
    val songPart = songId?.takeIf { it > 0L }?.let { "songId=$it&" } ?: ""
    return "https://st.music.163.com/listen-together/share/?" +
        "${songPart}roomId=${room.id}&inviterId=$inviter"
}
