package com.rcmiku.ncmapi.api.lyric

import com.rcmiku.ncmapi.model.LyricResponse
import com.rcmiku.ncmapi.utils.HttpManager
import com.rcmiku.ncmapi.utils.json

object LyricApi {
    suspend fun songLyric(id: Long): Result<LyricResponse> = runCatching {
        val body = HttpManager.request(
            url = "/weapi/song/lyric",
            data = mapOf(
                "id" to id,
                "lv" to -1,
                "tv" to -1,
                "rv" to -1,
                "kv" to -1,
                "_nmclfl" to 1
            ),
            crypto = HttpManager.CryptoType.WEAPI
        )
        json.decodeFromString(LyricResponse.serializer(), body)
    }
}
