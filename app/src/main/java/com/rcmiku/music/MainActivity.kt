package com.rcmiku.music

import kotlinx.coroutines.launch
import com.rcmiku.music.constants.onboardingDoneKey
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.datastore.preferences.core.edit
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.flow.first
import com.rcmiku.music.ui.theme.MiuixAppTheme
import com.rcmiku.music.constants.AppAppearance
import com.rcmiku.music.constants.appAppearanceKey
import com.rcmiku.music.constants.tabletLayoutKey
import com.rcmiku.music.constants.tvLayoutKey
import com.rcmiku.music.constants.TabletLayout
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.media3.common.util.UnstableApi
import com.rcmiku.music.data.MusicSourceResolver
import com.rcmiku.music.constants.ThemePresets
import com.rcmiku.music.constants.themeColorKey
import com.rcmiku.music.data.SourcePlayback
import com.rcmiku.music.utils.rememberPreference
import androidx.compose.ui.graphics.Color
import com.rcmiku.music.extensions.init
import com.rcmiku.music.playback.PlayerController
import com.rcmiku.music.playback.PlayerState
import com.rcmiku.music.playback.state
import com.rcmiku.music.ui.screen.MainScreen
import com.rcmiku.music.ui.theme.JetMeloTheme
import dagger.hilt.android.AndroidEntryPoint

@UnstableApi
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private lateinit var playerController: PlayerController
    private var playerState by mutableStateOf<PlayerState?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        playerController = PlayerController
        setContent {
            // ── 首次启动引导 ──
            //   读 DataStore 的 onboardingDone；未完成时整屏显示引导，
            //   完成后写入标记并进入主界面。
            val onboardingScope = androidx.compose.runtime.rememberCoroutineScope()
            var onboardingDone by remember {
                mutableStateOf<Boolean?>(null)  // null = 还没读出来
            }
            LaunchedEffect(Unit) {
                onboardingDone = runCatching {
                    applicationContext.dataStore.data.first()[onboardingDoneKey] ?: false
                }.getOrDefault(true)  // 读取失败时不打扰用户，直接进主界面
            }
            LaunchedEffect(Unit) {
                SourcePlayback.refresh(applicationContext)
                // 载入平台路由表（按平台配置的音源优先级链）
                runCatching { com.rcmiku.music.data.PlatformRoutes.refresh(applicationContext) }
                // 预热音源运行时，避免首次播放要等脚本加载
                MusicSourceResolver.warmUp(applicationContext)

                // ★ 内置音源注入放在**这里**，不能放 Application.onCreate：
                //   注入要真实跑 WebView 执行脚本、等 inited 回调。而 WebView 必须
                //   挂到窗口上才会执行页面脚本，挂载需要 Activity ——
                //   在 Application 里 findActivity() 永远返回 null，
                //   结果就是「脚本没跑、inited 永远不来、音源一直装不上」。
                //   LaunchedEffect(Unit) 此时 Activity 已完成 onCreate/onResume。
                kotlinx.coroutines.delay(1500)
                runCatching {
                    val store = com.rcmiku.music.data.MusicSourceStore
                    if (!store.hasBuiltin(this@MainActivity)) {
                        // 最多试 3 次，**一旦成功立刻停**。
                        // 注意 repeat 里不能用 return@repeat 来「中止」——
                        // 它只是跳过本次迭代，后面还会继续跑（之前因此重复注入了两次）。
                        for (attempt in 0 until 3) {
                            if (store.hasBuiltin(this@MainActivity)) {
                                android.util.Log.i("BuiltinSource", "注入成功，第 ${attempt + 1} 次尝试")
                                break
                            }
                            kotlinx.coroutines.delay(3000L * (attempt + 1))
                        }
                    } else {
                        android.util.Log.i("BuiltinSource", "已存在内置音源，跳过自动注入")
                    }
                }

                // ── 每日自动签到 ──
                // 规则：
                //   · 每天最多请求一次（按本地日期去重，避免反复打接口被风控）；
                //   · 未登录 / 失败都**静默处理**，只在 logcat 留一行 ——
                //     签到是后台小福利，不该给用户弹任何提示；
                //   · 只有「今天已签过」标记为完成，失败的日期不写，明天会再试。
                runCatching {
                    val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                        .format(java.util.Date())
                    val prefs = applicationContext.dataStore.data.first()
                    val autoOn = prefs[com.rcmiku.music.constants.autoSignInKey] ?: true
                    val lastDate = prefs[com.rcmiku.music.constants.lastSignInDateKey]
                    if (autoOn && lastDate != today) {
                        val outcome = com.rcmiku.ncmapi.api.account.SignInApi.dailySignIn()
                        android.util.Log.i("SignIn", "自动签到（$today）：${outcome.result} ${outcome.message}")
                        // SUCCESS / ALREADY_DONE 都算「今天完成了」
                        if (outcome.result == com.rcmiku.ncmapi.api.account.SignInApi.Result.SUCCESS ||
                            outcome.result == com.rcmiku.ncmapi.api.account.SignInApi.Result.ALREADY_DONE
                        ) {
                            applicationContext.dataStore.edit { it[com.rcmiku.music.constants.lastSignInDateKey] = today }
                        }
                    }
                }.onFailure { android.util.Log.w("SignIn", "自动签到异常：${it.message}") }
            }
            playerController.controller?.run {
                init(applicationContext)
                // 只创建一次：state() 会注册 Player.Listener，
                // 每次重组都新建会不断累积监听器并拖慢界面
                if (playerState == null) playerState = state(applicationContext)
            }
            // 用户自定义主题色（设置里的调色盘）；空字符串表示使用默认配色
            val themeHex by rememberPreference(themeColorKey, ThemePresets.DEFAULT)
            val customColor = remember(themeHex) {
                if (themeHex.isBlank()) null
                else runCatching { Color(android.graphics.Color.parseColor("#$themeHex")) }.getOrNull()
            }
            // 外观风格（设置里可切换；仅调试版暴露入口）
            val appearance by rememberPreference(appAppearanceKey, AppAppearance.MATERIAL3)
            // 平板布局开关：AUTO 时按设备短边自动判断（≥600dp 视为平板）
            val tabletLayout by rememberPreference(tabletLayoutKey, TabletLayout.AUTO)
            val deviceAdaptive = com.rcmiku.music.ui.adaptive.rememberAdaptiveInfo()
            val tabletEnabled = when (tabletLayout) {
                TabletLayout.ON -> true
                TabletLayout.OFF -> false
                else -> deviceAdaptive.suggestsTablet
            }
            // 电视（D-pad）布局：AUTO 时探测设备类型（TV 模式 / 无触摸屏 / 方向键设备）
            val tvLayout by rememberPreference(tvLayoutKey, TabletLayout.AUTO)
            val isTvDevice = remember {
                com.rcmiku.music.ui.adaptive.isTvDevice(applicationContext)
            }
            val tvEnabled = when (tvLayout) {
                TabletLayout.ON -> true
                TabletLayout.OFF -> false
                else -> isTvDevice
            }
            val appContent: @Composable () -> Unit = {
                CompositionLocalProvider(
                    LocalPlayerController provides playerController,
                    LocalPlayerState provides playerState
                ) {
                    com.rcmiku.music.ui.adaptive.ProvideAdaptiveLayout(
                        // 电视一定是大屏，强制走宽屏布局
                        tabletEnabled = tabletEnabled || tvEnabled,
                        tvEnabled = tvEnabled
                    ) {
                        // 电视端：建立焦点根 + 遥控器按键（返回 / 播放暂停）
                        com.rcmiku.music.ui.adaptive.TvFocusRoot(
                            enabled = tvEnabled,
                            onBack = {
                                // 交给系统默认返回逻辑处理（页面栈 / 退出播放页）
                                onBackPressedDispatcher.onBackPressed()
                            },
                            onPlayPause = {
                                // 遥控器中间的播放/暂停键：直接控制播放器
                                val ctrl = playerController.controller
                                val playing = playerState?.isPlaying == true
                                if (playing) ctrl?.pause() else ctrl?.play()
                            }
                        ) {
                            // ★ 引导必须在主题**内部**渲染，否则拿不到深色主题
                            //   （之前放在主题外，深色模式下引导页仍是浅色，文字几乎看不见）。
                            if (onboardingDone == false) {
                                com.rcmiku.music.ui.screen.OnboardingScreen(
                                    onFinish = {
                                        onboardingScope.launch {
                                            runCatching {
                                                applicationContext.dataStore.edit {
                                                    it[onboardingDoneKey] = true
                                                }
                                            }
                                        }
                                        onboardingDone = true
                                    }
                                )
                            } else if (onboardingDone == true) {
                                MainScreen()
                            }
                            // null = 还在读 DataStore，什么都不画（避免闪一下）
                        }
                    }
                }
            }
            when (appearance) {
                AppAppearance.MIUIX -> MiuixAppTheme { appContent() }
                else -> JetMeloTheme(customColor = customColor) { appContent() }
            }
        }
    }

}

val LocalPlayerController = staticCompositionLocalOf<PlayerController> {
    error("No PlayerController provided")
}

val LocalPlayerState = staticCompositionLocalOf<PlayerState?> {
    error("No PlayerState provided")
}