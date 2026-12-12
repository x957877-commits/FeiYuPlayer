package com.rcmiku.ncmapi.api.raw

import com.rcmiku.ncmapi.utils.HttpManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 任意网易云接口的原始调用。
 *
 * 为什么需要：私信（/api/msg/xxx）和一起听（/api/listen/together/xxx）端点很多，
 * 为每个端点都写一个强类型方法成本太高、也不易跟进官方改动。
 * 这里提供一个通用的「给 path + 参数，拿 JSON」入口，
 * 上层业务（NeteaseChatRepository / ListenTogetherApi）自己解析。
 *
 * 本实现移植自像素播放器（XiangsuPlayerHQ）的 NcmApi.FullAccess.rawWeapi / rawEapi，
 * 但复用本项目已有的 [HttpManager] 与 [Crypto]，不引入额外 SDK。
 */
object RawApi {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** 走 weapi 加密调用任意接口。 */
    suspend fun weapi(path: String, params: Map<String, Any?> = emptyMap()): Result<JsonObject> =
        call(path, params, HttpManager.CryptoType.WEAPI)

    /**
     * 走 eapi 加密调用任意接口。
     *
     * 一起听系列端点**只认 eapi**（weapi 会返回空或有误），
     * 私信接口两组都支持、可互为回退。
     */
    suspend fun eapi(path: String, params: Map<String, Any?> = emptyMap()): Result<JsonObject> =
        call(path, params, HttpManager.CryptoType.EAPI)

    /**
     * 优先 weapi、失败自动回退 eapi。
     *
     * 网易云 weapi 偶发返回空响应或被风控，单通道直连的表现是
     * 「会话列表 / 好友列表时不时是空的」。两条通道互为兜底能显著降低这种概率。
     */
    suspend fun weapiWithEapiFallback(
        path: String,
        params: Map<String, Any?> = emptyMap(),
    ): Result<JsonObject> = withContext(Dispatchers.IO) {
        weapi(path, params).recoverCatching { first ->
            kotlinx.coroutines.delay(120)
            eapi(path, params).getOrElse { throw first }
        }
    }

    private suspend fun call(
        path: String,
        params: Map<String, Any?>,
        crypto: HttpManager.CryptoType,
    ): Result<JsonObject> = withContext(Dispatchers.IO) {
        runCatching {
            val data = params.entries
                .filter { it.value != null }
                .associate { it.key to stringify(it.value!!) }
                .toMutableMap()
            // eapi 需要 csrf/平台等附加参数，HttpManager 的 withEapiExtras 已有处理，
            // 这里只补 csrf_token（部分写接口要求）
            if (crypto == HttpManager.CryptoType.EAPI) {
                data.putIfAbsent("csrf_token", "")
            }
            val body = HttpManager.request(
                url = path,
                data = data,
                crypto = crypto,
            )
            val root = json.parseToJsonElement(body).jsonObject
            val code = root["code"]?.jsonPrimitive?.intOrNull
            if (code != null && code != 200) {
                val serverMsg = (root["message"] ?: root["msg"])
                    ?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                // 把服务端错误码翻译成用户能看懂的话。
                // 2201 是网易云的隐私限制：对方设置了「只有互关才能发私信」，
                // 这不是 App 的 bug，光显示 code 用户会以为是程序坏了。
                val friendly = when (code) {
                    2201 -> "对方设置了私信隐私，需要互相关注才能发送"
                    301 -> "请先登录网易云账号"
                    250 -> "登录状态已失效，请重新登录"
                    else -> null
                }
                error(
                    friendly ?: serverMsg?.let { "接口返回 code=$code：$it" }
                    ?: "接口 $path 返回 code=$code"
                )
            }
            root
        }
    }

    private fun stringify(v: Any): String = when (v) {
        is String -> v
        is Number, is Boolean -> v.toString()
        else -> v.toString()
    }
}
