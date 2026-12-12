package com.rcmiku.ncmapi.api.player

import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.utils.HttpManager
import com.rcmiku.ncmapi.utils.json
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.put
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * 私人 FM。
 *
 * ref: TH911/NeteaseCloudMusicApi 的 module/personal_fm.js
 *      → `POST /api/v1/radio/get`（weapi 加密，无参数）
 *
 * 返回体结构：`{"code":200,"data":[{...歌曲对象...}]}`
 * 每次调用返回一批推荐曲目，播完再取下一批即可无限续播。
 *
 * 前提：需要登录（服务端按当前 cookie 的账号口味推荐）。
 */
object FmApi {

    /**
     * 拉取一批私人 FM 歌曲。
     *
     * @return 解析后的歌曲列表；未登录或服务端无数据时为空列表
     */
    suspend fun personalFm(): Result<List<Song>> = runCatching {
        val body = HttpManager.request(
            url = "/api/v1/radio/get",
            data = emptyMap(),
            crypto = HttpManager.CryptoType.WEAPI
        )
        val root = json.parseToJsonElement(body).jsonObject
        val arr: JsonArray = root["data"]?.jsonArray ?: JsonArray(emptyList())

        // ★ FM 接口的字段名与常规 Song 不一致，必须做归一化：
        //   它给的是 `artists` / `album`，而 Song 模型用的是 `ar` / `al`，
        //   其中 `ar` 是**无默认值的必填字段** —— 直接反序列化会整条失败，
        //   mapNotNull 把失败项全部丢掉 → 得到空列表 → 上层误判成「未登录」。
        //   这就是「明明登录了却提示需要登录」的真正原因。
        arr.mapNotNull { el ->
            val o = el.jsonObject
            val normalized = buildJsonObject {
                o.forEach { (k, v) -> put(k, v) }
                // 歌手：artists → ar（已存在则不覆盖）
                if (!o.containsKey("ar")) {
                    val artists = o["artists"] ?: JsonArray(emptyList())
                    put("ar", artists)
                }
                // 专辑：album → al
                if (!o.containsKey("al")) {
                    val album = o["album"]
                    if (album is JsonObject) {
                        put("al", album)
                    }
                }
                // 时长：接口给的是 duration(ms)，Song 用 dt
                if (!o.containsKey("dt")) {
                    val dur = o["duration"]
                    if (dur != null) put("dt", dur)
                }
            }
            runCatching { json.decodeFromJsonElement(Song.serializer(), normalized) }.getOrNull()
        }
    }

    /**
     * 「不喜欢」当前 FM 歌曲，之后不再推它。
     *
     * ref: module/fm_trash.js → `/api/radio/trash/add`，参数 `songId` + `alg=itembased&time=3`
     * 属于锦上添花：失败也不影响播放，所以上层可以忽略错误。
     */
    suspend fun trash(songId: Long): Result<Unit> = runCatching {
        HttpManager.request(
            url = "/api/radio/trash/add",
            data = mapOf(
                "songId" to songId.toString(),
                "alg" to "itembased",
                "time" to "3"
            ),
            crypto = HttpManager.CryptoType.WEAPI
        )
        Unit
    }


    /**
     * 拉取**一批**私人 FM（默认 30 首）。
     *
     * 为什么要这样拼：`/api/v1/radio/get` 是网易云按「一边听一边续」设计的，
     * **没有 limit 参数，一次只给 1~3 首**（实测匿名 1 首、登录后 3 首）。
     * 想要凑够一屏歌单只能连续请求多次。
     *
     * 实现要点：
     *   · 串行请求，避免并发打同一接口被限流；
     *   · 按 songId 去重（FM 会重复推同一首）；
     *   · 失败/空响应不中断，凑够数量或尝试次数用尽即止；
     *   · 每次之间留一点间隔，太快容易被风控。
     */
    suspend fun personalFmBatch(
        target: Int = 30,
        maxRounds: Int = 15,
    ): Result<List<Song>> = runCatching {
        val collected = LinkedHashMap<Long, Song>()
        var rounds = 0
        while (collected.size < target && rounds < maxRounds) {
            rounds++
            // 不用 getOrElse（inline lambda 里不能 break，需 Kotlin 2.2）
            val res = personalFm()
            val batch: List<Song> = if (res.isSuccess) {
                res.getOrNull().orEmpty()
            } else {
                // 单次失败不致命：已拿到的照样返回，一首都没有则抛出
                if (collected.isEmpty()) res.exceptionOrNull()?.let { throw it }
                emptyList()
            }
            batch.forEach { song ->
                if (collected.size < target) collected[song.id] = song
            }
            if (collected.size < target) {
                kotlinx.coroutines.delay(250)
            }
        }
        collected.values.toList()
    }
}
