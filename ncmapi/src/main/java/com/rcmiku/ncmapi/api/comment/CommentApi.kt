package com.rcmiku.ncmapi.api.comment

import com.rcmiku.ncmapi.model.Comment
import com.rcmiku.ncmapi.model.CommentFloorData
import com.rcmiku.ncmapi.model.CommentFloorResponse
import com.rcmiku.ncmapi.model.CommentResponse
import com.rcmiku.ncmapi.utils.HttpManager
import com.rcmiku.ncmapi.utils.json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 歌曲评论（读 + 写）。
 *
 * 读接口免登录；写接口需要登录，未登录返回 301。
 * 写入类接口先走 EAPI（官方客户端），失败再退回 WEAPI —— 评论发送返回 250
 * 多数是加密方式/参数不匹配，两种都试可显著提高成功率。
 */
object CommentApi {

    const val CODE_OK = 200
    const val CODE_NEED_LOGIN = 301
    /** 风控：请求过于频繁 / 当前环境被限制 */
    const val CODE_RISK_CONTROL = -462

    /** linux/forward（PC 客户端通道）需要 PC 端 UA */
    private const val LINUX_UA =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.124 Safari/537.36"

    /** 评论列表（含精彩评论 + 最新评论 + 总数） */
    suspend fun songComments(
        songId: Long,
        offset: Int = 0,
        limit: Int = 20
    ): Result<CommentResponse> = runCatching {
        val rid = "R_SO_4_$songId"

        suspend fun eapiFetch(): CommentResponse? = runCatching {
            val body = HttpManager.request(
                url = "/api/v1/resource/comments/$rid",
                data = mapOf(
                    "rid" to rid,
                    "limit" to limit,
                    "offset" to offset,
                    "total" to true,
                    "csrf_token" to ""
                ),
                crypto = HttpManager.CryptoType.EAPI
            )
            json.decodeFromString(CommentResponse.serializer(), body)
        }.getOrNull()

        suspend fun weapiFetch(): CommentResponse? = runCatching {
            val body = HttpManager.request(
                url = "/api/v1/resource/comments/$rid",
                data = mapOf(
                    "rid" to rid,
                    "limit" to limit.toString(),
                    "offset" to offset.toString(),
                    "total" to "true",
                    "csrf_token" to ""
                ),
                crypto = HttpManager.CryptoType.WEAPI
            )
            json.decodeFromString(CommentResponse.serializer(), body)
        }.getOrNull()

        // ★ LINUXAPI（linux/forward）：与 EAPI 完全独立的通道。
        //   实测可正常返回评论列表，且同样带 showFloorComment.replyCount。
        //   当 EAPI 在个别环境被限流/返回空时，这一路能兜住。
        suspend fun linuxFetch(): CommentResponse? = runCatching {
            val body = HttpManager.request(
                url = "/api/linux/forward",
                data = mapOf(
                    "method" to "POST",
                    "url" to "https://music.163.com/api/v1/resource/comments/$rid",
                    "params" to mapOf(
                        "rid" to rid,
                        "limit" to limit,
                        "offset" to offset,
                        "total" to true
                    )
                ),
                crypto = HttpManager.CryptoType.LINUXAPI,
                ua = LINUX_UA
            )
            json.decodeFromString(CommentResponse.serializer(), body)
        }.getOrNull()

        fun CommentResponse?.ok() = this != null && code == CODE_OK &&
            (comments.isNotEmpty() || hotComments.isNotEmpty())

        // ★ 两条路都请求并「合并」，而不是谁先成功就用谁：
        //   实测确认 EAPI 版才返回 showFloorComment.replyCount（评论的回复数），
        //   WEAPI 版永远不返回 —— 但 WEAPI 更稳，EAPI 偶尔会被限流(-601)。
        //   任何一路失败，都还能靠另一路拿到完整数据，界面不会退化成"查看回复/1 条"。
        var eapi = eapiFetch()
        if (!eapi.ok()) {
            kotlinx.coroutines.delay(400)   // -601 多为瞬时限流，稍等重试一次
            eapi = eapiFetch() ?: eapi
        }
        // 两路都请求（而不是"EAPI 能出数据就不试 LINUX"）——
        // 因为实测存在"能出评论但不带 showFloorComment"的情况，
        // 这时必须换另一路才有回复数。
        var linux = linuxFetch()
        if (!eapi.ok() && !linux.ok()) {
            kotlinx.coroutines.delay(400)
            linux = linuxFetch() ?: linux
        }

        // ★ 以「带回复数的那一路」（EAPI / LINUXAPI）为【主数据源】，
        //   WEAPI 只用来补它没有的条目。
        //
        //   之前是反过来的（以 WEAPI 为主、再把回复数贴上去）。两路的评论集合
        //   和顺序并不一致，一旦错位，界面里就会混进「不属于当前歌曲」的评论，
        //   而拿这种评论去查楼层必然返回空（code=200, comments=0）——
        //   这正是"展开回复一直为空"的根源。
        val rich = if (eapi.ok()) eapi else linux
        val weapi = weapiFetch()

        if (rich.ok()) {
            val richIds = rich!!.comments.map { it.commentId }.toHashSet()
            // WEAPI 有、rich 没有的条目，作为补充追加在后面
            val extra = if (offset == 0) {
                weapi?.comments.orEmpty().filter { it.commentId !in richIds }
            } else {
                emptyList()
            }
            return@runCatching rich.copy(comments = rich.comments + extra)
        }

        // 两路都失败：退 WEAPI（没有 showFloorComment，但列表至少可用）
        weapi ?: error("评论列表获取失败")
    }

    /** 查看某条评论的回复（楼层） */
    suspend fun commentReplies(
        songId: Long,
        parentCommentId: Long,
        limit: Int = 20,
        cursor: Int = 0,
        time: Long = -1L
    ): Result<CommentFloorResponse> = runCatching {
        val rid = "R_SO_4_$songId"

        // 只走 EAPI 楼层接口（官方客户端用的就是这条）。
        //
        // ⚠️ 千万不要再退回 /weapi/v1/resource/comments/R_SO_4_x + parentCommentId：
        //    该接口不认 parentCommentId，会把「整首歌的主评论列表」当成回复返回，
        //    现象就是「不同的评论，展开后回复却一模一样」。
        suspend fun fetch(t: Long): CommentFloorResponse? = runCatching {
            val body = HttpManager.request(
                url = "/api/resource/comment/floor/get",
                data = mapOf(
                    "parentCommentId" to parentCommentId.toString(),
                    "threadId" to rid,
                    // time / limit / cursor 必须用「数字」类型：
                    // EAPI 服务端会校验参数类型，字符串 "-1" 会被判为参数错误。
                    "time" to t,
                    "limit" to limit,
                    "cursor" to cursor,
                    "csrf_token" to ""
                ),
                crypto = HttpManager.CryptoType.EAPI
            )
            json.decodeFromString(CommentFloorResponse.serializer(), body)
        }.getOrNull()

        fun CommentFloorResponse.hasData() =
            code == CODE_OK && data?.comments?.isNotEmpty() == true

        // ★ time 的优先级必须按调用方给的来：
        //   · 首页：time = -1（社区通用首页值）
        //   · 加载更多：time = 上一页返回的游标
        //   之前不管三七二十一先 fetch(-1)，导致"加载更多"永远拿回第 1 页，
        //   去重后一条新内容都没有 —— 表现就是「点了没用」。
        val order = if (time != -1L) listOf(time, -1L) else listOf(-1L)
        var lastResp: CommentFloorResponse? = null
        for (t in order) {
            val r = fetch(t) ?: continue
            if (r.hasData()) return@runCatching r
            // 登录/风控：透传真实结果，便于上层显示原因
            if (r.code == CODE_NEED_LOGIN || r.code == CODE_RISK_CONTROL) return@runCatching r
            lastResp = r
        }
        val first = if (time == -1L) lastResp else null
        val second = if (time != -1L) lastResp else null

        // ③ EAPI 拿不到 → 换 LINUXAPI（linux/forward）再试一次。
        //    实测该通道能正常返回楼层，且与 EAPI 相互独立。
        val viaLinux = runCatching {
            val body = HttpManager.request(
                url = "/api/linux/forward",
                data = mapOf(
                    "method" to "POST",
                    "url" to "https://music.163.com/api/resource/comment/floor/get",
                    "params" to mapOf(
                        "parentCommentId" to parentCommentId.toString(),
                        "threadId" to rid,
                        // 同样按调用方给的 time（加载更多 = 上一页游标），不能写死 -1
                        "time" to (if (time != -1L) time else -1L),
                        "limit" to limit,
                        "cursor" to cursor
                    )
                ),
                crypto = HttpManager.CryptoType.LINUXAPI,
                ua = LINUX_UA
            )
            json.decodeFromString(CommentFloorResponse.serializer(), body)
        }.getOrNull()
        if (viaLinux != null && viaLinux.hasData()) return@runCatching viaLinux

        // ④ 仍然拿不到：返回信息最全的那个，让上层能显示真实 code/message
        viaLinux ?: second ?: first ?: CommentFloorResponse(code = -1, message = "楼层接口无响应")
    }

    /** 发表评论；返回接口 code（200 成功 / 301 需要登录） */
    suspend fun addComment(songId: Long, content: String): Result<Int> = postWithFallback(
        path = "/api/resource/comments/add",
        data = mapOf(
            "threadId" to "R_SO_4_$songId",
            "content" to content,
            "csrf_token" to ""
        )
    )

    /** 回复某条评论 */
    suspend fun replyComment(songId: Long, commentId: Long, content: String): Result<Int> = postWithFallback(
        path = "/api/resource/comments/reply",
        data = mapOf(
            "threadId" to "R_SO_4_$songId",
            "commentId" to commentId.toString(),
            "content" to content,
            "csrf_token" to ""
        )
    )

    /** 给评论点赞 / 取消点赞 */
    suspend fun likeComment(songId: Long, commentId: Long, like: Boolean): Result<Int> = postWithFallback(
        path = "/api/v1/comment/like",
        data = mapOf(
            "threadId" to "R_SO_4_$songId",
            "commentId" to commentId.toString(),
            "type" to (if (like) "1" else "0"),
            "csrf_token" to ""
        )
    )

    /** 先 EAPI 后 WEAPI，返回第一个「成功/需登录」的 code */
    private suspend fun postWithFallback(path: String, data: Map<String, String>): Result<Int> = runCatching {
        var last = -1
        for (crypto in listOf(HttpManager.CryptoType.EAPI, HttpManager.CryptoType.WEAPI)) {
            val body = runCatching {
                HttpManager.request(url = path, data = data, crypto = crypto)
            }.getOrNull() ?: continue
            val code = runCatching {
                json.parseToJsonElement(body).jsonObject["code"]?.jsonPrimitive?.intOrNull
            }.getOrNull() ?: -1
            if (code == CODE_OK || code == CODE_NEED_LOGIN) return@runCatching code
            last = code
        }
        last
    }
}
