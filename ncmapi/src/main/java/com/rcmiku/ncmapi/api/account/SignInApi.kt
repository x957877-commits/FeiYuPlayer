package com.rcmiku.ncmapi.api.account

import com.rcmiku.ncmapi.utils.HttpManager
import com.rcmiku.ncmapi.utils.json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 每日签到。
 *
 * ref: TH911/NeteaseCloudMusicApi 的 module/daily_signin.js
 *      → `POST /api/point/dailyTask`，参数 `type`（0 = 安卓端 3 点经验，1 = 网页端 2 点）
 *
 * 服务端返回结构：
 * ```json
 * 成功    {"android":{"point":3,"code":200}, "web":{...}}
 * 重复签到 {"android":{"code":-2,"msg":"重复签到"}}
 * 未登录  {"android":{"code":301}}
 * ```
 *
 * 注意：**「重复签到」是正常结果，不是错误**。每日自动签到的场景下，
 * 同一天多次启动应用必然遇到 -2，上层应当把它当作「今天已完成」而不是失败。
 */
object SignInApi {

    /** 签到结果。 */
    enum class Result {
        /** 本次签到成功 */
        SUCCESS,
        /** 今天已经签过了 */
        ALREADY_DONE,
        /** 未登录（没有有效 cookie） */
        NOT_LOGGED_IN,
        /** 其它失败（网络 / 服务端异常） */
        FAILED,
    }

    data class SignInOutcome(
        val result: Result,
        /** 成功时获得的经验点数；其余情况为 0 */
        val point: Int = 0,
        /** 供界面/日志展示的一句话 */
        val message: String = "",
    )

    /**
     * 执行签到。
     *
     * @param android 是否走「安卓端」签到（3 点经验，比网页端多 1 点）
     */
    suspend fun dailySignIn(android: Boolean = true): SignInOutcome {
        val body = runCatching {
            HttpManager.request(
                url = "/api/point/dailyTask",
                data = mapOf("type" to if (android) "0" else "1"),
                crypto = HttpManager.CryptoType.WEAPI
            )
        }.getOrElse { return SignInOutcome(Result.FAILED, message = "网络异常：${it.message}") }

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return SignInOutcome(Result.FAILED, message = "响应解析失败")

        // 服务端按签到渠道分组返回，优先看我们请求的那个渠道
        val branch = root[if (android) "android" else "web"]?.jsonObject ?: root
        val code = branch["code"]?.jsonPrimitive?.intOrNull ?: -1
        val point = branch["point"]?.jsonPrimitive?.intOrNull ?: 0
        val msg = branch["msg"]?.jsonPrimitive?.contentOrNull()

        return when (code) {
            200 -> SignInOutcome(Result.SUCCESS, point, "签到成功，+$point 点经验")
            -2 -> SignInOutcome(Result.ALREADY_DONE, message = msg ?: "今日已签到")
            301 -> SignInOutcome(Result.NOT_LOGGED_IN, message = "未登录，无法签到")
            else -> SignInOutcome(Result.FAILED, message = msg ?: "签到失败（code=$code）")
        }
    }

    private fun kotlinx.serialization.json.JsonPrimitive.contentOrNull(): String? =
        runCatching { content }.getOrNull()?.takeIf { it != "null" }
}
