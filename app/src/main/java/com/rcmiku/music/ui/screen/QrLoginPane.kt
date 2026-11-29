package com.rcmiku.music.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import com.rcmiku.music.ui.components.QrCodeImage
import com.rcmiku.ncmapi.api.account.QrLoginApi
import kotlinx.coroutines.delay

/**
 * 扫码登录面板。
 *
 * 为什么单独做这个而不是继续用网页登录：
 *   网页登录要在一个整屏 WebView 里输账号密码 —— 在电视（遥控器）
 *   或平板上输入体验极差。扫码只需要手机扫一下。
 *
 * 流程：
 *   进入 → 申请 unikey → 渲染二维码 → 每 2 秒轮询一次状态
 *     · 801 等待扫码
 *     · 802 已扫码，等待手机确认
 *     · 803 成功 → 把 cookie 交给上层持久化
 *     · 800 过期 → 提示并给「刷新二维码」按钮
 *
 * @param onSuccess 登录成功回调，参数是 "k=v; k=v" 形式的 cookie 串
 */
@Composable
fun QrLoginPane(
    onSuccess: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var unikey by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf("正在获取二维码…") }
    var expired by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    // 每次刷新 +1，用于重启 LaunchedEffect
    var refreshTick by remember { mutableStateOf(0) }

    // ① 申请 unikey
    LaunchedEffect(refreshTick) {
        loading = true
        expired = false
        statusText = "正在获取二维码…"
        unikey = null
        QrLoginApi.createQrKey()
            .onSuccess {
                unikey = it.unikey
                statusText = "请使用网易云音乐 App 扫码"
            }
            .onFailure {
                statusText = "获取二维码失败：${it.message ?: "网络异常"}"
                expired = true
            }
        loading = false
    }

    // ② 轮询状态
    LaunchedEffect(unikey) {
        val key = unikey ?: return@LaunchedEffect
        while (true) {
            delay(2000)
            val res = QrLoginApi.checkQrState(key)
            val check = res.getOrNull()
            if (check == null) {
                // 网络抖动：不打断轮询，继续下一次
                continue
            }
            when (check.code) {
                QrLoginApi.QrCode.SUCCESS -> {
                    statusText = "登录成功"
                    val cookie = check.cookie
                    if (!cookie.isNullOrBlank()) {
                        onSuccess(cookie)
                    } else {
                        // cookie 为空说明 Set-Cookie 没接住，给出可读提示
                        statusText = "登录成功但未取到登录凭据，请重试"
                        expired = true
                    }
                    return@LaunchedEffect
                }
                QrLoginApi.QrCode.EXPIRED -> {
                    statusText = "二维码已过期，请刷新"
                    expired = true
                    return@LaunchedEffect
                }
                else -> statusText = check.message
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "扫码登录",
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "打开 网易云音乐 App → 左上角菜单 → 扫一扫",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))

        // 二维码区（白底圆角，保证深色主题下也能扫）
        //
        // ★ 二维码内容必须是**完整登录 URL**，不能只放 unikey。
        //   之前只放了裸 UUID（形如 5e6183f4-...），网易云 App 扫到后
        //   不认识这个类型，直接提示「暂不支持该类型」。
        //   官方约定的格式是 https://music.163.com/login?codekey=<unikey>，
        //   App 扫码后按其中的 codekey 去服务端换取登录态。
        QrCodeImage(
            content = unikey?.let { "https://music.163.com/login?codekey=$it" } ?: "",
            size = 220.dp
        )

        Spacer(Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(18.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { refreshTick++ },
                modifier = Modifier
                    .weight(1f)
                    .tvFocusOutline(RoundedCornerShape(12.dp))
            ) {
                Text(if (expired) "刷新二维码" else "换一张")
            }
            OutlinedButton(
                onClick = { refreshTick++ },
                modifier = Modifier
                    .weight(1f)
                    .tvFocusOutline(RoundedCornerShape(12.dp))
            ) {
                Text("重新加载")
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = "扫码后在手机上点「确认登录」即可",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
