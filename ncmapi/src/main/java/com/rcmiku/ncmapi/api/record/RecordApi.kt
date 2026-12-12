package com.rcmiku.ncmapi.api.record

import com.rcmiku.ncmapi.model.RecordResponse
import com.rcmiku.ncmapi.model.SongRecordType
import com.rcmiku.ncmapi.utils.HttpManager
import com.rcmiku.ncmapi.utils.json

object RecordApi {
    suspend fun songRecord(uid: Long, type: SongRecordType = SongRecordType.WEEK): Result<RecordResponse> = runCatching {
        val body = HttpManager.request(
            url = "/weapi/v1/play/record",
            data = mapOf("uid" to uid.toString(), "type" to type.type.toString()),
            crypto = HttpManager.CryptoType.WEAPI
        )
        json.decodeFromString(RecordResponse.serializer(), body)
    }
}
