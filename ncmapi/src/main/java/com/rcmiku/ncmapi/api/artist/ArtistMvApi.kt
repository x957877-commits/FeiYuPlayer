package com.rcmiku.ncmapi.api.artist

import com.rcmiku.ncmapi.model.ArtistVideoResponse
import com.rcmiku.ncmapi.utils.HttpManager
import com.rcmiku.ncmapi.utils.json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object ArtistMvApi {
    suspend fun artistVideo(
        artistId: Long,
        size: Int = 20,
        cursor: String = "0",
        order: Int = 0,
        tab: Int = 0,
    ): Result<ArtistVideoResponse> {
        return runCatching {
            val body = HttpManager.request(
                url = "/api/mlog/artist/video",
                data = mapOf(
                    "artistId" to artistId,
                    "page" to buildJsonObject {
                        put("size", size)
                        put("cursor", JsonPrimitive(cursor))
                    }.toString(),
                    "tab" to tab,
                    "order" to order,
                ),
                crypto = HttpManager.CryptoType.WEAPI
            )
            json.decodeFromString(ArtistVideoResponse.serializer(), body)
        }
    }
}
