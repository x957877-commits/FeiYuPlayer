package com.rcmiku.ncmapi.api.artist

import com.rcmiku.ncmapi.model.ArtistAlbumResponse
import com.rcmiku.ncmapi.model.ArtistDescResponse
import com.rcmiku.ncmapi.model.ArtistHeadInfoResponse
import com.rcmiku.ncmapi.model.ArtistTopSong
import com.rcmiku.ncmapi.utils.HttpManager
import com.rcmiku.ncmapi.utils.json

object ArtistApi {
    suspend fun artistHeadInfo(id: Long): Result<ArtistHeadInfoResponse> {
        return runCatching {
            // ref: api-enhanced-main module/artist_detail.js => /api/artist/head/info/get
            val body = HttpManager.request(
                url = "/api/artist/$id",
                data = mapOf("id" to id.toString()),
                crypto = HttpManager.CryptoType.WEAPI
            )
            json.decodeFromString(ArtistHeadInfoResponse.serializer(), body)
        }
    }

    suspend fun artistDesc(id: Long): Result<ArtistDescResponse> {
        return runCatching {
            // ref: api-enhanced-main module/artist_desc.js => /api/artist/introduction
            val body = HttpManager.request(
                url = "/api/artist/introduction",
                data = mapOf("id" to id.toString()),
                crypto = HttpManager.CryptoType.WEAPI
            )
            json.decodeFromString(ArtistDescResponse.serializer(), body)
        }
    }
    
    suspend fun artistTopSong(id: Long): Result<ArtistTopSong> {
        return runCatching {
            // ref: api-enhanced-main module/artist_top_song.js => /api/artist/top/song
            val body = HttpManager.request(
                url = "/api/artist/top/song",
                data = mapOf("id" to id.toString()),
                crypto = HttpManager.CryptoType.WEAPI
            )
            json.decodeFromString(ArtistTopSong.serializer(), body)
        }
    }
    
    suspend fun artistAlbum(id: Long, limit: Int = 30, offset: Int = 0): Result<ArtistAlbumResponse> {
        return runCatching {
            // ref: api-enhanced-main module/artist_album.js => /api/artist/albums/{id}
            val body = HttpManager.request(
                url = "/api/artist/albums/$id",
                data = mapOf(
                    "limit" to limit,
                    "offset" to offset,
                    "total" to true
                ),
                crypto = HttpManager.CryptoType.WEAPI
            )
            json.decodeFromString(ArtistAlbumResponse.serializer(), body)
        }
    }

    /** 关注 / 取关歌手；返回接口 code（200 成功 / 301 未登录） */
    suspend fun subArtist(id: Long, sub: Boolean): Result<Int> {
        return runCatching {
            // 路径对齐官方 module/artist_sub.js：`/api/artist/{sub|unsub}`
            // ★ 用 EAPI 而非 WEAPI。
            //
            //   排查记录（都是实测）：
            //     · sublist（读）WEAPI → 200 正常
            //     · sub（写）WEAPI → -460「检测到您的网络环境存在风险」
            //     · 未登录时 sub WEAPI → 301 正常（说明风控只在带登录态时触发）
            //     · 补官方 UA / 加 csrf 兜底 → 仍 -460
            //
            //   项目里其它**能成功**的写操作（收藏歌曲、评论点赞）走的都是 EAPI
            //   （官方客户端加密 + 完整客户端 header）。这里照做。
            val body = HttpManager.request(
                url = if (sub) "/api/artist/sub" else "/api/artist/unsub",
                data = mapOf(
                    "artistId" to id.toString(),
                    "artistIds" to "[$id]"
                ),
                crypto = HttpManager.CryptoType.EAPI
            )
            kotlinx.serialization.json.Json.parseToJsonElement(body)
                .let { it as kotlinx.serialization.json.JsonObject }
                .get("code")
                ?.let { (it as kotlinx.serialization.json.JsonPrimitive).content.toIntOrNull() }
                ?: -1
        }
    }

    /**
     * 已关注的歌手列表。用来判断某个歌手当前是否已关注。
     *
     * ref: module/artist_sublist.js → `/api/artist/sublist`
     * 之前 UI 把 isFollowed 初值写死 false，导致「本来就关注了」的歌手
     * 显示成「关注」，用户点一下反而变成取消关注 —— 看起来就像「点了没用」。
     */
    suspend fun subArtistList(limit: Int = 100, offset: Int = 0): Result<List<Long>> {
        return runCatching {
            val body = HttpManager.request(
                url = "/api/artist/sublist",
                data = mapOf(
                    "limit" to limit.toString(),
                    "offset" to offset.toString(),
                    "total" to "true"
                ),
                crypto = HttpManager.CryptoType.WEAPI
            )
            val arr = kotlinx.serialization.json.Json.parseToJsonElement(body)
                .let { it as kotlinx.serialization.json.JsonObject }
                .get("data")
                ?.let { it as? kotlinx.serialization.json.JsonArray }
            arr?.mapNotNull { el ->
                (el as? kotlinx.serialization.json.JsonObject)
                    ?.get("id")
                    ?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.toLongOrNull() }
            }.orEmpty()
        }
    }
}
