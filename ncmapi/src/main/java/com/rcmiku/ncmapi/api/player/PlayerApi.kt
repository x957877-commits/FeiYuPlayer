package com.rcmiku.ncmapi.api.player

import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import com.rcmiku.ncmapi.model.LyricResponse
import com.rcmiku.ncmapi.utils.HttpManager
import com.rcmiku.ncmapi.utils.json

/**
 * 网易云音质档位。
 *
 * ⚠️ 已移除 sky / jyeffect / jymaster（沉浸声 / 音效 / 母带）：
 *   这三档是网易的**特殊音效档**，需要会员、且只在极少数特定曲目上才有资源。
 *   实测对绝大多数歌曲请求 `/weapi/song/enhance/player/url/v1` 返回的 url 为 null，
 *   而本项目没有做「拿不到地址就降级」的处理 —— 选中后表现为播放失败。
 *   保留下面 5 档，覆盖从标准到 Hi-Res 的常规请求，实际可用。
 */
enum class SongLevel(val level: String) {
    STANDARD("standard"),
    HIGHER("higher"),
    EXHIGH("exhigh"),
    LOSSLESS("lossless"),
    HIRES("hires"),
}

@Serializable
data class SongUrl(
    val id: Long,
    val url: String?,
    val br: Int,
    val size: Long,
    val md5: String?,
    val code: Int,
    val expi: Int,
    val type: String?,
    val gain: Double,
    val fee: Int,
    val uf: String? = null,
    val payed: Int,
    val flag: Int,
    val canExtend: Boolean,
    val freeTrialInfo: JsonElement? = null,
    val level: String?,
    val encodeType: String?,
    val freeTrialPrivilege: FreeTrialPrivilege? = null,
    val freeTimeTrialPrivilege: FreeTimeTrialPrivilege? = null,
    val urlSource: Int,
    val rightSource: Int,
    val podcastCtrp: String? = null,
    val effectTypes: String? = null,
    val time: Int
)

@Serializable
data class FreeTrialPrivilege(
    val resConsumable: Boolean,
    val userConsumable: Boolean,
    val listenType: Int? = null,
    val cannotListenReason: Int? = null,
    val playReason: String? = null,
    val freeLimitTagType: String? = null
)

@Serializable
data class FreeTimeTrialPrivilege(
    val resConsumable: Boolean,
    val userConsumable: Boolean,
    val type: Int? = null,
    val remainTime: Int? = null
)

@Serializable
data class SongUrlResponse(
    val code: Int,
    val data: List<SongUrl>
)

object PlayerApi {
    suspend fun songPlayUrlV1(id: String, level: String = "standard", songLevel: SongLevel? = null): Result<SongUrlResponse> {
        return runCatching {
            // ref: NeteaseCloudMusicApi -> /api/song/enhance/player/url/v1
            val finalLevel = songLevel?.level ?: level
            val data = mutableMapOf(
                "ids" to "[$id]",
                "level" to finalLevel,
                "encodeType" to "flac"
            )
            if (finalLevel == "sky") {
                data["immerseType"] = "c51"
            }
            val body = HttpManager.request(
                url = "/weapi/song/enhance/player/url/v1",
                data = data,
                crypto = HttpManager.CryptoType.WEAPI
            )
            val resp = json.decodeFromString(SongUrlResponse.serializer(), body)
            val first = resp.data.firstOrNull()
            // ★ 把**实际拿到的**音质也打出来。
            //   网易云对无权限的账号不会报错，而是静默降级返回一个低码率地址：
            //   请求 lossless/hires 却拿到 br=320000 的 MP3，用户看到的就是
            //   「选了无损，播的还是 MP3」。只有比对 br/type 才能发现。
            Log.w(
                "PlayerApi",
                "songPlayUrlV1 id=$id 请求=$finalLevel 实得 level=${first?.level} " +
                    "br=${first?.br} type=${first?.type} encode=${first?.encodeType} " +
                    "code=${resp.code} urlPresent=${first?.url != null} fee=${first?.fee}"
            )
            resp
        }
    }

    suspend fun songLyric(musicId: Long): Result<LyricResponse> {
        return runCatching {
            // ★ 改用新版接口 /api/song/lyric/v1 —— 只有它才返回**逐字歌词**（yrc）。
            //
            //   实测对比（同一首歌 id=1901371647）：
            //     /weapi/song/lyric      → lrc 1663 字符，klyric 0，无 yrc 字段
            //     /api/song/lyric/v1     → lrc 2428 字符，yrc 9869 字符（含逐字时间）
            //
            //   关键参数是 yv/ytv/yrv（逐字歌词 / 逐字翻译 / 逐字罗马音），
            //   只传 kv 是拿不到逐字的 —— 这也是之前一直没效果的根本原因。
            //   参数取值与社区实现一致（0 表示「不限制版本/要最新」）。
            val body = HttpManager.request(
                url = "/api/song/lyric/v1",
                data = mapOf(
                    "id" to musicId,
                    "cp" to false,
                    "lv" to 0,
                    "tv" to 0,
                    "rv" to 0,
                    "kv" to 0,
                    "yv" to 0,
                    "ytv" to 0,
                    "yrv" to 0
                ),
                crypto = HttpManager.CryptoType.WEAPI
            )
            // 诊断：确认接口是否真的返回了 klyric（逐字歌词）。
            // 网易云对部分歌曲只给 lrc、不给 klyric，这种情况下应用侧无能为力。
            //
            // ⚠️ 这里直接打印**响应体里的字段名**，而不是只看解析后的长度 ——
            //   如果 body 里根本没有 "klyric" 这个键，说明服务端确实没给；
            //   如果有键但 lyric 为空，说明该曲目没有逐字版权。
            android.util.Log.i(
                "Karaoke",
                "songLyric id=$musicId 原始响应含键: " +
                    "lrc=${body.contains("\"lrc\"")} " +
                    "klyric=${body.contains("\"klyric\"")} " +
                    "yrc=${body.contains("\"yrc\"")} " +
                    "tlyric=${body.contains("\"tlyric\"")} " +
                    "romalrc=${body.contains("\"romalrc\"")} " +
                    "bodyLen=${body.length}"
            )
            val parsed = json.decodeFromString(LyricResponse.serializer(), body)
            android.util.Log.i(
                "Karaoke",
                "songLyric id=$musicId lrc=${parsed.lrc?.lyric?.length ?: 0}字符 " +
                    "klyric=${parsed.klyric?.lyric?.length ?: 0}字符 " +
                    "tlyric=${parsed.tlyric?.lyric?.length ?: 0}字符"
            )
            parsed
        }
    }

    /**
     * 按歌曲 id 取封面地址。
     *
     * 用途：下载 VIP 曲目时，mediaMetadata 里的 artworkUri 可能为空
     * （音源解析路径拿到的歌曲信息不一定带封面），这里兜底查一次。
     *
     * @return 形如 `https://p1.music.126.net/...jpg?param=300y300`；失败返回 null
     */
    suspend fun songCoverUrl(musicId: Long): String? = runCatching {
        val body = com.rcmiku.ncmapi.utils.HttpManager.request(
            url = "/weapi/v3/song/detail",
            data = mapOf("c" to "[{\"id\":$musicId}]"),
            crypto = com.rcmiku.ncmapi.utils.HttpManager.CryptoType.WEAPI
        )
        val root = com.rcmiku.ncmapi.utils.json.parseToJsonElement(body).jsonObject
        val songs = root["songs"]?.jsonArray ?: return@runCatching null
        val first = com.rcmiku.ncmapi.utils.json.decodeFromJsonElement(
            ListSerializer(com.rcmiku.ncmapi.model.Song.serializer()),
            songs
        ).firstOrNull()
        first?.al?.picUrl?.takeIf { it.isNotBlank() }
    }.getOrNull()

}
