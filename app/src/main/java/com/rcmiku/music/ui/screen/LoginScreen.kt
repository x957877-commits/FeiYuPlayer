package com.rcmiku.music.ui.screen

import android.annotation.SuppressLint
import kotlinx.serialization.builtins.serializer
import android.os.Build
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import com.rcmiku.music.R
import com.rcmiku.music.constants.ncmCookieKey
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.utils.getDeviceID
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.ncmapi.utils.CookieKeys
import com.rcmiku.ncmapi.utils.json
import com.rcmiku.ncmapi.utils.parseCookieString


@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    navController: NavController,
) {

    var ncmCookie by rememberPreference(ncmCookieKey, "")
    var webView: WebView? = null

    // 登录方式：0 = 扫码（默认，输入最省事）/ 1 = 网页登录
    var tab by remember { mutableStateOf(0) }

    // 把 cookie 串解析成 Map 并补上设备信息后持久化。
    // 与网页登录分支共用同一套逻辑，避免两处各写一份导致字段不一致。
    fun persistCookie(rawCookie: String) {
        val map = parseCookieString(rawCookie.trimIndent()).toMutableMap()
        map[CookieKeys.DEVICE_ID] = getDeviceID()
        map[CookieKeys.OS_VER] = Build.VERSION.RELEASE
        map[CookieKeys.MOBILE_NAME] = Build.MODEL
        ncmCookie = json.encodeToString(
            kotlinx.serialization.builtins.MapSerializer(
                String.serializer(),
                String.serializer()
            ),
            map
        )
        navController.navigate(Screen.Home.route)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.login)) },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (webView?.canGoBack() == true)
                                webView?.goBack()
                            else
                                navController.navigateUp()
                        },
                        modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null
                        )
                    }
                }
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            // 顶部切换：扫码 / 网页
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    label = { Text("扫码登录") },
                    modifier = Modifier.tvFocusOutline(RoundedCornerShape(50))
                )
                FilterChip(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    label = { Text("网页登录") },
                    modifier = Modifier.tvFocusOutline(RoundedCornerShape(50))
                )
            }

            if (tab == 0) {
                // 扫码：不创建 WebView，省内存也更快
                QrLoginPane(
                    onSuccess = { cookie -> persistCookie(cookie) },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
        Box(
            Modifier
                .padding(top = padding.calculateTopPadding())
                .fillMaxSize()
        ) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        this.layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(
                                view: WebView?,
                                url: String?,
                            ) {
                                if (url?.startsWith("https://y.music.163.com/m") == true) {
                                    val cookie = CookieManager.getInstance().getCookie(url)
                                    val cookieMap =
                                        parseCookieString(cookie.trimIndent()).toMutableMap()
                                    cookieMap[CookieKeys.DEVICE_ID] = getDeviceID()
                                    cookieMap[CookieKeys.OS_VER] = Build.VERSION.RELEASE
                                    cookieMap[CookieKeys.MOBILE_NAME] = Build.MODEL
                                    ncmCookie = json.encodeToString(
                                            kotlinx.serialization.builtins.MapSerializer(
                                                String.serializer(),
                                                String.serializer()
                                            ),
                                            cookieMap
                                        )
                                    webView?.clearCache(true)
                                    navController.navigate(Screen.Home.route)
                                }
                            }
                        }
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            cacheMode
                        }
                        webView = this
                        loadUrl("https://music.163.com/m/login")
                    }
                }
            )
            }   // ← else 分支结束
            }   // ← if (tab==1) 结束
        }       // ← Column 结束
    }           // ← Scaffold content lambda 结束
}               // ← fun LoginScreen 结束


