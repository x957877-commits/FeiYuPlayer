package com.rcmiku.ncmapi.api.account

import com.rcmiku.ncmapi.utils.HttpManager
import com.rcmiku.ncmapi.utils.json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 网易云**扫码登录**。
 *
 * 流程（与官方网页版一致）：
 *   1. [createQrKey]   —— 申请一个 unikey，页面把它渲染成二维码；
 *   2. 用户用网易云 App 扫码并确认；
 *   3. [checkQrState]  —— 轮询状态（每 2 秒一次），共三种结果：
 *        800 二维码过期 / 801 等待扫码 / 802 待确认 / 803 登录成功
 *   4. 803 时服务端已在响应里下发登录 Cookie，取出来持久化即可。
 *
 * 为什么值得做：现有登录要在一个整屏 WebView 里输账号密码，
 * 电视/平板上用遥控器或外接键盘输入非常难受；扫码只需手机扫一下。
 *
 * 加密方式用 WEAPI（登录前没有 Cookie，EAPI 需要额外 header，WEAPI 足够）。
 */
object QrLoginApi {

    /** 轮询状态的语义值。 */
    object QrCode {
        const val EXPIRED = 800
        const val WAITING_SCAN = 801
        const val WAITING_CONFIRM = 802
        const val SUCCESS = 803
    }

    data class QrKey(val unikey: String)

    data class QrCheck(
        /** 见 [QrCode] 的四个常量 */
        val code: Int,
        /** 803 成功后才有；其余情况为 null */
        val cookie: String?,
        /** 给界面直接显示的一句话 */
        val message: String,
    )

    /**
     * 申请二维码 unikey。
     *
     * ref: /weapi/login/qrcode/unikey，参数 type=1（固定值，表示二维码登录）。
     */
    suspend fun createQrKey(): Result<QrKey> = runCatching {
        val body = HttpManager.request(
            url = "/weapi/login/qrcode/unikey",
            data = mapOf("type" to "1"),
            crypto = HttpManager.CryptoType.WEAPI
        )
        val root = json.parseToJsonElement(body).jsonObject
        val key = root["unikey"]?.jsonPrimitive?.contentOrNullSafe()
            ?: error("未取到 unikey：${body.take(200)}")
        // 服务端偶尔返回 code=200 但 unikey 为空，这里一并当作失败
        if (key.isBlank()) error("unikey 为空")
        QrKey(key)
    }

    /**
     * 轮询扫码状态。
     *
     * @param unikey [createQrKey] 拿到的 key
     * @return [QrCheck.code] 为 803 时 [QrCheck.cookie] 有值
     */
    suspend fun checkQrState(unikey: String): Result<QrCheck> = runCatching {
        val body = HttpManager.request(
            url = "/weapi/login/qrcode/client/login",
            data = mapOf(
                "key" to unikey,
                "type" to "1"
            ),
            crypto = HttpManager.CryptoType.WEAPI
        )
        val root = json.parseToJsonElement(body).jsonObject
        val code = root["code"]?.jsonPrimitive?.intOrNull ?: -1

        when (code) {
            QrCode.SUCCESS -> {
                // HttpManager 在每次请求后会捕获响应里的 Set-Cookie 并并入
                // CookieProvider（见其 request 末尾）。这里直接读该池，
                // 序列化成 "k=v; k=v" 形式交给上层持久化。
                val pool = runCatching { com.rcmiku.ncmapi.utils.CookieProvider.get() }
                    .getOrDefault(emptyMap())
                val cookieStr = pool.entries
                    .filter { it.key.isNotBlank() }
                    .joinToString("; ") { "${it.key}=${it.value}" }
                QrCheck(
                    code = code,
                    cookie = cookieStr.takeIf { it.isNotBlank() },
                    message = "登录成功"
                )
            }

            QrCode.WAITING_SCAN ->
                QrCheck(code, null, "请使用网易云音乐 App 扫码")

            QrCode.WAITING_CONFIRM ->
                QrCheck(code, null, "已扫码，请在手机上确认登录")

            QrCode.EXPIRED ->
                QrCheck(code, null, "二维码已过期，请刷新")

            else -> QrCheck(
                code,
                null,
                root["message"]?.jsonPrimitive?.contentOrNullSafe() ?: "未知状态($code)"
            )
        }
    }

    /** 把 JsonPrimitive 安全转成字符串（null 时不崩）。 */
    private fun kotlinx.serialization.json.JsonPrimitive.contentOrNullSafe(): String? =
        runCatching { content }.getOrNull()?.takeIf { it != "null" }
}
