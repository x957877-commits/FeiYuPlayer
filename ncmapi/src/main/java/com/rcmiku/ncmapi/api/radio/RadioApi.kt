package com.rcmiku.ncmapi.api.radio

import com.rcmiku.ncmapi.model.ProgramRadioData
import com.rcmiku.ncmapi.model.ProgramRadioResponse
import com.rcmiku.ncmapi.model.Radio
import com.rcmiku.ncmapi.model.RadioInfoData
import com.rcmiku.ncmapi.model.RadioInfoResponse
import com.rcmiku.ncmapi.utils.HttpManager
import com.rcmiku.ncmapi.utils.json
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 播客（电台）相关接口。
 *
 * 之前这两个方法是未实现的桩，导致「搜索 → 播客 → 详情页」永远空白，现已补上。
 * 返回结构在不同服务端版本间有两种形态（`{programs:...}` 与 `{data:{programs:...}}`），
 * 这里都做了兼容。
 */
object RadioApi {

    /** 某个电台的节目列表（分页）。 */
    suspend fun programRadio(
        radioId: Long,
        limit: Int = 30,
        offset: Int = 0
    ): Result<ProgramRadioResponse> {
        return runCatching {
            val body = HttpManager.request(
                url = "/weapi/dj/program/byradio",
                data = mapOf(
                    "radioId" to radioId.toString(),
                    "limit" to limit.toString(),
                    "offset" to offset.toString(),
                    "asc" to "false"
                ),
                crypto = HttpManager.CryptoType.WEAPI
            )
            val root = json.parseToJsonElement(body).jsonObject
            val container = if (root["programs"] != null) root else (root["data"]?.jsonObject ?: root)
            val programsElement = container["programs"] ?: JsonArray(emptyList())
            val programs = json.decodeFromJsonElement(ListSerializer(Radio.serializer()), programsElement)

            ProgramRadioResponse(
                data = ProgramRadioData(
                    programs = programs,
                    more = container["more"]?.jsonPrimitive?.booleanOrNull ?: false,
                    count = container["count"]?.jsonPrimitive?.intOrNull ?: programs.size
                ),
                code = root["code"]?.jsonPrimitive?.intOrNull ?: 200
            )
        }
    }

    /** 电台详情（封面、名称、播放量、简介）。 */
    suspend fun radioInfo(radioId: Long): Result<RadioInfoResponse> {
        return runCatching {
            val body = HttpManager.request(
                url = "/weapi/djradio/get",
                data = mapOf("radioId" to radioId.toString()),
                crypto = HttpManager.CryptoType.WEAPI
            )
            val root = json.parseToJsonElement(body).jsonObject
            val infoElement = root["djRadio"] ?: root["data"] ?: root["radio"]
                ?: return@runCatching RadioInfoResponse(data = RadioInfoData())
            RadioInfoResponse(
                data = json.decodeFromJsonElement(RadioInfoData.serializer(), infoElement)
            )
        }
    }
}
