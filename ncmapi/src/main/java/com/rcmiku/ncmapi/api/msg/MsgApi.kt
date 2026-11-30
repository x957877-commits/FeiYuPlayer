package com.rcmiku.ncmapi.api.msg

import com.rcmiku.ncmapi.utils.HttpManager
import com.rcmiku.ncmapi.utils.json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class MsgSession(
    val userId: Long,
    val nickname: String,
    val avatarUrl: String?,
    val lastMsg: String,
    val unreadCount: Int
)

data class MsgItem(
    val id: Long,
    val fromUserId: Long,
    val content: String,
    val time: Long,
    val isMine: Boolean
)

/**
 * 网易云私信。
 *
 * 私信属于官方客户端接口，实际需要 **EAPI**（interface.music.163.com）：
 * 这里先走 EAPI，失败再退回 WEAPI，并尽量兼容不同版本的字段命名，
 * 避免出现"名字头像不显示 / 看不到消息"。
 */
object MsgApi {

    const val CODE_OK = 200
    const val CODE_NEED_LOGIN = 301

    suspend fun privateUsers(offset: Int = 0, limit: Int = 50): Result<List<MsgSession>> = runCatching {
        val body = requestFirstOk(
            listOf(Crypto.WEAPI, Crypto.EAPI),
            path = "/api/msg/private/users",
            data = mapOf(
                "offset" to offset.toString(),
                "limit" to limit.toString(),
                "total" to "true",
                "csrf_token" to ""
            )
        )
        val root = json.parseToJsonElement(body).jsonObject
        val selfId = root.findLong("userId") ?: 0L
        val arr = (root["msgs"] as? JsonArray)
            ?: (root.obj("data")?.get("msgs") as? JsonArray)
            ?: JsonArray(emptyList())
        arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            // 容错：昵称/头像可能在 user / fromUser / 顶层任意层
            val uid = o.findLong("userId") ?: o.findLong("id") ?: 0L
            if (uid <= 0L || uid == selfId) return@mapNotNull null
            MsgSession(
                userId = uid,
                nickname = o.findString("nickname")
                    ?: o.findString("remarkName")
                    ?: o.findString("nickName")
                    ?: "好友",
                avatarUrl = o.findString("avatarUrl") ?: o.findString("avatar"),
                lastMsg = o.findString("lastMsg")
                    ?: o.findString("content")
                    ?: o.findString("text")
                    ?: "",
                unreadCount = o.findInt("unreadCount") ?: o.findInt("newMsgCount") ?: 0
            )
        }
    }

    suspend fun privateHistory(
        userId: Long,
        offset: Int = 0,
        limit: Int = 50,
        selfUserId: Long = 0L
    ): Result<List<MsgItem>> = runCatching {
        val body = requestFirstOk(
            listOf(Crypto.WEAPI, Crypto.EAPI),
            path = "/api/msg/private/history",
            data = mapOf(
                "userId" to userId.toString(),
                "offset" to offset.toString(),
                "limit" to limit.toString(),
                "total" to "true",
                "csrf_token" to ""
            )
        )
        val root = json.parseToJsonElement(body).jsonObject
        val arr = (root["msgs"] as? JsonArray)
            ?: (root.obj("data")?.get("msgs") as? JsonArray)
            ?: (root["messages"] as? JsonArray)
            ?: JsonArray(emptyList())
        arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val fromId = o.obj("fromUser")?.findLong("userId")?.takeIf { it > 0 }
                ?: o.findLong("fromUserId")
                ?: o.findLong("userId")
                ?: 0L
            MsgItem(
                id = o.findLong("msgId") ?: o.findLong("id") ?: System.nanoTime(),
                fromUserId = fromId,
                content = readableContent(rawContentOf(o), o),
                time = o.findLong("time") ?: 0L,
                isMine = selfUserId > 0L && fromId == selfUserId
            )
        }
    }

    /** 发送私信；返回 code（200 成功 / 301 需要登录 / 400 参数错误） */
    suspend fun send(userId: Long, text: String): Result<Int> = runCatching {
        // 官方客户端 / 网页端 / 新旧版本参数不一，逐个尝试
        val payloads: List<Map<String, Any>> = listOf(
            mapOf("userIds" to "[$userId]", "text" to text, "csrf_token" to ""),
            mapOf("userId" to userId.toString(), "text" to text, "csrf_token" to ""),
            mapOf("userIds" to listOf(userId), "text" to text, "csrf_token" to ""),
            mapOf("userId" to userId.toString(), "msg" to text, "csrf_token" to ""),
            mapOf("userIds" to "[$userId]", "msg" to text, "csrf_token" to "")
        )
        var last = -1
        for (crypto in listOf(Crypto.WEAPI, Crypto.EAPI)) {
            for (p in payloads) {
                val body = runCatching {
                    HttpManager.request(
                        url = "/api/msg/private/send",
                        data = p + eapiExtrasFor(crypto == Crypto.EAPI),
                        crypto = crypto.type
                    )
                }.getOrNull() ?: continue
                val code = runCatching {
                    json.parseToJsonElement(body).jsonObject["code"]?.jsonPrimitive?.intOrNull
                }.getOrNull() ?: -1
                if (code == CODE_OK || code == CODE_NEED_LOGIN) return@runCatching code
                last = code
                LAST_SEND_RESPONSE = body.take(400)
            }
        }
        last
    }

    /** 最近一次发送失败的原始返回，供界面提示（便于定位 400） */
    var LAST_SEND_RESPONSE: String = ""
        private set

    /* ── 内部 ── */

    private enum class Crypto(val type: HttpManager.CryptoType) {
        EAPI(HttpManager.CryptoType.EAPI),
        WEAPI(HttpManager.CryptoType.WEAPI)
    }

    /** EAPI 接口（官方客户端）额外需要 header / e_r 参数，缺少会返回 400 */
    private fun Map<String, String>.withEapiExtras(crypto: Crypto): Map<String, String> =
        if (crypto == Crypto.EAPI) this + mapOf("header" to "{}", "e_r" to "false")
        else this

    /** 依次尝试不同加密方式，返回第一个「看起来正常」的响应体 */
    private suspend fun requestFirstOk(
        order: List<Crypto>,
        path: String,
        data: Map<String, String>
    ): String {
        var lastBody = ""
        for (c in order) {
            val body = runCatching {
                HttpManager.request(url = path, data = data.withEapiExtras(c), crypto = c.type)
            }.getOrNull() ?: continue
            lastBody = body
            val code = runCatching {
                json.parseToJsonElement(body).jsonObject["code"]?.jsonPrimitive?.intOrNull
            }.getOrNull() ?: CODE_OK
            // 301 表示未登录，无需再换加密方式
            if (code == CODE_OK) return body
            if (code == CODE_NEED_LOGIN) return body
        }
        return lastBody
    }
}

/**
 * 私信里分享音乐/专辑等富文本消息，content 本身是一段 JSON 字符串，
 * 直接展示会变成 {"msg":...} 一大串。这里解出可读文案。
 */
private fun readableContent(raw: String, o: JsonObject): String {
    val trimmed = raw.trimStart()
    if (trimmed.startsWith("{")) {
        val parsed = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
        if (parsed != null) {
            val general = parsed.obj("generalMsg")
            val title = general?.findString("title")
            val tag = general?.findString("tag")
            val msg = parsed.findString("msg") ?: parsed.findString("pushMsg")
            return when {
                !title.isNullOrBlank() && !tag.isNullOrBlank() -> "[$tag] $title"
                !title.isNullOrBlank() -> title
                !msg.isNullOrBlank() -> msg
                else -> "[消息]"
            }
        }
    }
    if (raw.isBlank()) {
        return when (o.findInt("type")) {
            1 -> "[图片]"
            2 -> "[语音]"
            3 -> "[视频]"
            else -> "[消息]"
        }
    }
    return raw
}

/** 从消息对象里按优先级取「原始内容」（只看顶层，避免深度搜索抓到无关层级） */
private fun rawContentOf(o: JsonObject): String {
    for (key in listOf("msg", "content", "text", "pushMsg", "inboxBriefContent")) {
        val v = o[key] as? JsonPrimitive ?: continue
        if (!v.isString) continue
        val text = v.content
        if (text.isNotBlank()) return text
    }
    return ""
}

/* ── 深度容错读取：字段可能出现在任意层级 ── */
private fun JsonElement.findString(key: String): String? = when (this) {
    is JsonObject -> (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
        ?: entries.asSequence().mapNotNull { it.value.findString(key) }.firstOrNull()
    is JsonArray -> asSequence().mapNotNull { it.findString(key) }.firstOrNull()
    else -> null
}

private fun JsonElement.findLong(key: String): Long? = when (this) {
    is JsonObject -> (this[key] as? JsonPrimitive)?.longOrNull
        ?: entries.asSequence().mapNotNull { it.value.findLong(key) }.firstOrNull()
    is JsonArray -> asSequence().mapNotNull { it.findLong(key) }.firstOrNull()
    else -> null
}

private fun JsonElement.findInt(key: String): Int? = when (this) {
    is JsonObject -> (this[key] as? JsonPrimitive)?.intOrNull
        ?: entries.asSequence().mapNotNull { it.value.findInt(key) }.firstOrNull()
    is JsonArray -> asSequence().mapNotNull { it.findInt(key) }.firstOrNull()
    else -> null
}

private fun JsonObject.obj(k: String): JsonObject? = runCatching { this[k]?.jsonObject }.getOrNull()

/** EAPI 额外参数（Map<String, Any> 版本）；EAPI 缺 header/e_r 会返回 400 */
private fun eapiExtrasFor(isEapi: Boolean): Map<String, Any> =
    if (isEapi) mapOf("header" to "{}", "e_r" to false) else emptyMap()
