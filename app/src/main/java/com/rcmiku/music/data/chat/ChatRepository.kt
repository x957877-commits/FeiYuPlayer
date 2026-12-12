package com.rcmiku.music.data.chat

import com.rcmiku.ncmapi.api.raw.RawApi
import com.rcmiku.ncmapi.utils.HttpManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * 网易云私信 / 用户搜索关注 数据仓库。
 *
 * 移植自像素播放器（XiangsuPlayerHQ）的 NeteaseChatRepository，
 * 请求改走本项目自己的 [RawApi]（weapi + eapi，复用 ncmapi 的加密与 cookie）。
 *
 * ⚠️ 私信类接口必须登录；未登录时服务端返回非 200，此处统一抛异常。
 */
object ChatRepository {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** 用户搜索的 type 值（网易云约定：1002 = 用户） */
    private const val USER_SEARCH_TYPE = 1002

    /** 关注列表分页大小 */
    private const val FOLLOWS_PAGE_SIZE = 100

    /** 关注列表拉取上限：防御死循环 */
    private const val MAX_FOLLOWS = 1000

    // ───────────────────────── 会话 ─────────────────────────

    /**
     * 会话列表（对方 / 最后一条预览 / 未读数），按下发顺序即最新在前。
     *
     * @param selfId 当前登录用户 id，用于从 from/to 里挑出「对方」
     */
    suspend fun getConversations(
        selfId: Long,
        limit: Int = 50,
    ): Result<List<ChatContact>> = withContext(Dispatchers.IO) {
        runCatching {
            // weapi 偶发空响应/被风控时回退 eapi，避免会话列表随机为空
            val root = RawApi.weapiWithEapiFallback(
                "/api/msg/private/users",
                mapOf("limit" to limit, "total" to true, "offset" to 0),
            ).getOrThrow()

            root.list("msgs").mapNotNull { item ->
                val row = item as? JsonObject ?: return@mapNotNull null
                val from = row.obj("fromUser")
                val to = row.obj("toUser")
                val fromId = from.long("userId")
                val toId = to.long("userId")

                // 对方 = from/to 中不等于自己的一方；自己 uid 缺失时优先 toUser
                val other = when {
                    selfId > 0L && fromId == selfId -> to
                    selfId > 0L && toId == selfId -> from
                    toId > 0L -> to
                    else -> from
                }
                val otherId = other.long("userId").takeIf { it > 0L }
                    ?: maxOf(fromId, toId)
                if (otherId <= 0L) return@mapNotNull null

                val payload = parseMessagePayload(row.string("lastMsg"))
                val time = row.long("lastMsgTime").takeIf { it > 0L }
                    ?: row.long("time")
                val unread = row.int("newMsgCount").takeIf { it > 0 }
                    ?: row.int("unreadCount").takeIf { it > 0 }
                    ?: row.int("newCount")

                ChatContact(
                    userId = otherId,
                    nickname = other.string("nickname").ifBlank { otherId.toString() },
                    avatarUrl = other.string("avatarUrl").ifBlank { null },
                    lastMessagePreview = payload.preview(),
                    lastMessageTimeMs = time,
                    unreadCount = unread.coerceAtLeast(0),
                )
            }.sortedByDescending { it.lastMessageTimeMs }
        }
    }

    // ───────────────────────── 聊天记录 ─────────────────────────

    /**
     * 聊天记录。
     *
     * @param beforeTime 0 取最新一页；翻页传上一页最早一条的 time
     */
    suspend fun getHistory(
        userId: Long,
        beforeTime: Long = 0L,
        limit: Int = 30,
    ): Result<List<ChatMessage>> = withContext(Dispatchers.IO) {
        runCatching {
            val root = RawApi.weapiWithEapiFallback(
                "/api/msg/private/history",
                mapOf(
                    "userId" to userId,
                    "before" to beforeTime,
                    "limit" to limit,
                    "total" to true,
                ),
            ).getOrThrow()

            root.list("msgs").mapNotNull { item ->
                val row = item as? JsonObject ?: return@mapNotNull null
                val raw = row.string("msg")
                val payload = parseMessagePayload(raw)
                ChatMessage(
                    id = row.long("id"),
                    fromUserId = row.obj("fromUser").long("userId"),
                    toUserId = row.obj("toUser").long("userId"),
                    timeMs = row.long("time"),
                    text = payload.text,
                    resource = payload.resource,
                )
            }.reversed()   // 服务端最新在前，UI 需要时间正序
        }
    }

    // ───────────────────────── 发送 ─────────────────────────

    /** 发送文本私信 */
    suspend fun sendText(userId: Long, text: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                RawApi.weapi(
                    "/api/msg/private/send",
                    mapOf(
                        "userIds" to "[$userId]",
                        "type" to "text",
                        "msg" to text,
                    ),
                ).getOrThrow()
                Unit
            }
        }

    /** 发送歌曲卡片私信 */
    suspend fun sendSong(
        userId: Long,
        songId: Long,
        message: String = "",
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val id = songId.toString()
            RawApi.weapi(
                "/api/msg/private/send",
                mapOf(
                    "userIds" to "[$userId]",
                    "type" to "song",
                    "id" to id,
                    "msg" to message,
                    "songId" to id,
                ),
            ).getOrThrow()
            Unit
        }
    }

    // ───────────────────────── 用户 ─────────────────────────

    /** 用户搜索（type=1002，结果在 result.userprofiles） */
    suspend fun searchUsers(
        keyword: String,
        limit: Int = 20,
        offset: Int = 0,
    ): Result<List<ChatUserSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val root = RawApi.weapi(
                "/api/cloudsearch/pc",
                mapOf(
                    "s" to keyword,
                    "type" to USER_SEARCH_TYPE,
                    "limit" to limit,
                    "offset" to offset,
                    "total" to true,
                ),
            ).getOrThrow()

            root.obj("result").list("userprofiles").mapNotNull { item ->
                val row = item as? JsonObject ?: return@mapNotNull null
                val uid = row.long("userId")
                if (uid <= 0L) return@mapNotNull null
                ChatUserSummary(
                    userId = uid,
                    nickname = row.string("nickname").ifBlank { uid.toString() },
                    avatarUrl = row.string("avatarUrl").ifBlank { null },
                    signature = row.string("signature").ifBlank { null },
                    followed = row.bool("followed"),
                )
            }
        }
    }

    /** 用户主页摘要 */
    suspend fun getUserDetail(userId: Long): Result<ChatUserDetail> =
        withContext(Dispatchers.IO) {
            runCatching {
                val root = RawApi.weapi("/api/v1/user/detail/$userId").getOrThrow()
                val profile = root.obj("profile")
                ChatUserDetail(
                    userId = profile.long("userId").takeIf { it > 0L } ?: userId,
                    nickname = profile.string("nickname"),
                    avatarUrl = profile.string("avatarUrl").ifBlank { null },
                    signature = profile.string("signature").ifBlank { null },
                    followed = profile.bool("followed"),
                    follows = profile.int("follows"),
                    followeds = profile.int("followeds"),
                    playlistCount = profile.int("playlistCount"),
                    level = root.int("level"),
                    listenSongs = root.long("listenSongs"),
                )
            }
        }

    /**
     * 关注 / 取关。
     *
     * 网络抖动或风控导致的偶发失败会重试一次，减少「点了没反应」的不稳定感。
     */
    suspend fun setFollowed(userId: Long, followed: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                var lastError: Throwable? = null
                for (attempt in 0 until 2) {
                    val r = runCatching {
                        val action = if (followed) "follow" else "delfollow"
                        RawApi.weapi("/api/user/$action/$userId").getOrThrow()
                        Unit
                    }
                    if (r.isSuccess) return@withContext Result.success(Unit)
                    lastError = r.exceptionOrNull()
                    if (attempt == 0) delay(350)
                }
                throw lastError ?: error("关注操作失败")
            }
        }

    /**
     * 一起听邀请候选：关注列表全量分页，合并最近会话去重。
     *
     * 分页拉取（每页 100，直到 more=false / 空页 / 上限 1000）——
     * 只取第一页会导致关注数超过一页时「好友列表时有时无」。
     */
    suspend fun getInviteCandidates(selfId: Long): Result<List<ChatContact>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val out = LinkedHashMap<Long, ChatContact>()
                var offset = 0
                while (offset < MAX_FOLLOWS) {
                    val pageResult = runCatching {
                        RawApi.weapiWithEapiFallback(
                            "/api/user/getfollows/$selfId",
                            mapOf("offset" to offset, "limit" to FOLLOWS_PAGE_SIZE, "order" to true),
                        ).getOrThrow()
                    }
                    // 一页都拉不到才算失败；已有数据时单页失败就停下，不丢弃已拿到的
                    if (pageResult.isFailure) {
                        if (out.isEmpty()) throw pageResult.exceptionOrNull()!!
                        break
                    }
                    val page = pageResult.getOrThrow()

                    val rows = page.list("follow")
                    if (rows.isEmpty()) break
                    rows.forEach { item ->
                        val row = item as? JsonObject ?: return@forEach
                        val uid = row.long("userId")
                        if (uid <= 0L || uid == selfId) return@forEach
                        out[uid] = ChatContact(
                            userId = uid,
                            nickname = row.string("nickname").ifBlank { uid.toString() },
                            avatarUrl = row.string("avatarUrl").ifBlank { null },
                            lastMessagePreview = row.string("signature"),
                            lastMessageTimeMs = 0L,
                            unreadCount = 0,
                        )
                    }
                    if (page.bool("more").not()) break
                    offset += FOLLOWS_PAGE_SIZE
                }

                // 合并最近会话（可能包含未关注的人）
                getConversations(selfId).getOrNull()?.forEach { c ->
                    out.putIfAbsent(c.userId, c)
                }
                out.values.toList()
            }
        }


    /**
     * 获取当前登录用户 id。
     *
     * 会话列表要靠它从 from/to 里挑出「对方」，拿不到就会把双方搞混。
     * 用 /api/nuser/account/get（登录态接口，未登录返回 code!=200）。
     */
    suspend fun getSelfUserId(): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val root = RawApi.weapi("/api/nuser/account/get").getOrThrow()
            // 兼容两种返回：顶层 profile，或 account+profile
            val profile = root.obj("profile")
            profile.long("userId").takeIf { it > 0L }
                ?: root.obj("account").long("id").takeIf { it > 0L }
                ?: error("未登录或无法获取用户信息")
        }
    }

    // ───────────────────────── 解析 ─────────────────────────

    /**
     * 解析私信正文。
     *
     * 网易云的 `msg` 字段是 JSON 字符串，形如：
     * ```json
     * { "msg": "你好", "type": 0 }
     * { "msg": "[歌曲] 名称", "type": 1 }   // 或带 resource
     * ```
     * 早期版本里 song/playlist/album 卡片也可能直接是纯文本，所以两种都尝试。
     */
    private fun parseMessagePayload(raw: String): Payload {
        if (raw.isBlank()) return Payload("", null)
        // 不是 JSON：当作纯文本
        if (!raw.trimStart().startsWith("{")) return Payload(raw, null)

        return runCatching {
            val o = json.parseToJsonElement(raw).jsonObject
            val text = o.string("msg")
            val resource = parseResource(o)
            // 部分消息正文是 JSON 字符串套 JSON
            when {
                text.isBlank() && resource == null -> Payload(raw, null)
                text.trimStart().startsWith("{") ->
                    parseMessagePayload(text).copy(resource = resource ?: parseMessagePayload(text).resource)
                else -> Payload(text.ifBlank { raw }, resource)
            }
        }.getOrElse { Payload(raw, null) }
    }

    /** 从消息体里解析歌曲 / 歌单 / 专辑卡片。 */
    private fun parseResource(o: JsonObject): ChatResource? {
        val type = o.string("type")
        val id = o.long("id").takeIf { it > 0L }
            ?: o.obj("resource").long("id").takeIf { it > 0L }
        if (id == null) return null

        return when {
            type == "song" || type == "1" || o.containsKey("song") -> {
                val s = o.obj("song").takeIf { it.isNotEmpty() } ?: o
                ChatResource.Song(
                    songId = id,
                    name = s.string("name").ifBlank { "歌曲 $id" },
                    artists = s.string("artists").ifBlank { s.string("artist") },
                    coverUrl = s.string("coverUrl").ifBlank { s.string("picUrl") }
                        .ifBlank { null },
                )
            }
            type == "playlist" || type == "2" -> ChatResource.Playlist(
                playlistId = id,
                name = o.string("name").ifBlank { "歌单 $id" },
                coverUrl = o.string("coverUrl").ifBlank { null },
                creator = o.string("creator").ifBlank { null },
            )
            type == "album" || type == "3" -> ChatResource.Album(
                albumId = id,
                name = o.string("name").ifBlank { "专辑 $id" },
                coverUrl = o.string("coverUrl").ifBlank { null },
            )
            else -> null
        }
    }

    private data class Payload(val text: String, val resource: ChatResource?) {
        fun preview(): String = when (val r = resource) {
            is ChatResource.Song -> "[歌曲] ${r.name}"
            is ChatResource.Playlist -> "[歌单] ${r.name}"
            is ChatResource.Album -> "[专辑] ${r.name}"
            null -> text.ifBlank { "[消息]" }
        }.take(60)
    }

    // ───────────────────────── JSON 便捷读取 ─────────────────────────

    private fun JsonObject.obj(key: String): JsonObject =
        (this[key] as? JsonObject) ?: JsonObject(emptyMap())

    private fun JsonObject.list(key: String): List<kotlinx.serialization.json.JsonElement> =
        (this[key] as? JsonArray)?.toList() ?: emptyList()

    private fun JsonObject.string(key: String): String =
        (this[key])?.jsonPrimitive?.contentOrNullSafe() ?: ""

    private fun JsonObject.long(key: String): Long =
        (this[key])?.jsonPrimitive?.longOrNull ?: 0L

    private fun JsonObject.int(key: String): Int =
        (this[key])?.jsonPrimitive?.intOrNull ?: 0

    private fun JsonObject.bool(key: String): Boolean =
        (this[key])?.jsonPrimitive?.booleanOrNull ?: false

    private fun kotlinx.serialization.json.JsonPrimitive.contentOrNullSafe(): String =
        runCatching { content }.getOrElse { "" }
}
