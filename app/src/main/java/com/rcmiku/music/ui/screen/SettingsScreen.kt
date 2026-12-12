package com.rcmiku.music.ui.screen

import androidx.compose.material.icons.filled.Check
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.rcmiku.music.constants.miuixDp
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import com.rcmiku.music.ui.components.resolveFamily
import com.rcmiku.music.ui.components.displayName
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.Button
import androidx.compose.foundation.shape.RoundedCornerShape
import com.rcmiku.music.constants.AppAppearance
import com.rcmiku.music.constants.appAppearanceKey
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.rcmiku.music.R
import com.rcmiku.music.constants.SettingItemCorner
import com.rcmiku.music.constants.SettingItemHeight
import com.rcmiku.music.ui.icons.ChevronRight
import com.rcmiku.music.ui.theme.LocalIsMiuix
import com.rcmiku.music.constants.SettingItemSubCorner
import com.rcmiku.music.constants.PlayerStyle
import com.rcmiku.music.constants.themeColorKey
import com.rcmiku.music.constants.ThemePresets
import com.rcmiku.music.ui.components.ThemeColorDialog
import com.rcmiku.music.ui.components.miuix.AppearanceSwitch
import com.rcmiku.music.ui.components.miuix.MiuixCardGroup
import com.rcmiku.music.ui.components.miuix.MiuixRow
import com.rcmiku.music.ui.components.miuix.MiuixSectionLabel
import com.rcmiku.music.ui.components.miuix.MiuixTileColors
import com.rcmiku.music.ui.components.miuix.MiuixTopBar
import com.rcmiku.music.ui.icons.Album
import com.rcmiku.music.ui.icons.AudioLines
import com.rcmiku.music.ui.icons.DragHandle
import com.rcmiku.music.ui.icons.LibraryMusic
import com.rcmiku.music.ui.icons.Palette
import com.rcmiku.music.constants.audioQualityKey
import com.rcmiku.music.constants.bottomBarStyleKey
import com.rcmiku.music.constants.tabletLayoutKey
import com.rcmiku.music.constants.tvLayoutKey
import com.rcmiku.music.constants.TabletLayout
import com.rcmiku.music.constants.frostedBottomBarKey
import com.rcmiku.music.constants.BottomBarStyle
import com.rcmiku.music.constants.monetColorEnabledKey
import com.rcmiku.music.constants.playerStyleKey
import com.rcmiku.music.constants.autoSkipNextOnErrorKey
import com.rcmiku.music.constants.ncmCookieKey
import com.rcmiku.music.constants.use40DpIconKey
import com.rcmiku.music.ui.components.Dialog
import com.rcmiku.music.ui.components.SongQualityDialog
import com.rcmiku.music.ui.icons.GraphicEq
import com.rcmiku.music.ui.icons.Login
import com.rcmiku.music.ui.icons.Star
import com.rcmiku.music.ui.icons.Logout
import com.rcmiku.music.ui.icons.PlayPause
import com.rcmiku.music.ui.icons.SkipNext
import com.rcmiku.music.ui.icons.UserRound
import com.rcmiku.music.ui.icons.Down
import com.rcmiku.music.ui.navigation.DownloadsNav
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.utils.getItemShape
import com.rcmiku.music.utils.rememberEnumPreference
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.ncmapi.api.player.SongLevel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavHostController,
    /**
     * 只显示某个分类的设置项（二级页用）。
     * null = 一级页，显示分类入口。
     */
    onlyCategory: String? = null,
) {
    val uriHandler = LocalUriHandler.current

    var use40DpIcon by rememberPreference(use40DpIconKey, false)
    var audioQuality by rememberEnumPreference(audioQualityKey, defaultValue = SongLevel.STANDARD)
    var showDialog by remember { mutableStateOf(false) }
    var autoSkipNextOnError by rememberPreference(autoSkipNextOnErrorKey, false)
    var playerStyle by rememberPreference(playerStyleKey, PlayerStyle.MD3)
    // 莫奈取色开关
    var monetColorEnabled by rememberPreference(monetColorEnabledKey, true)
    // 底栏样式：原版 / 悬浮胶囊
    var bottomBarStyle by rememberPreference(bottomBarStyleKey, BottomBarStyle.DEFAULT)
    // 底栏磨砂玻璃（仅悬浮胶囊模式生效）
    var frostedBottomBar by rememberPreference(frostedBottomBarKey, false)
    // 平板/电视布局：auto（按设备自动）/ on / off
    var tabletLayout by rememberPreference(tabletLayoutKey, TabletLayout.AUTO)
    var showTabletLayoutDialog by remember { mutableStateOf(false) }
    // 电视（D-pad）布局
    var tvLayout by rememberPreference(tvLayoutKey, TabletLayout.AUTO)
    var showTvLayoutDialog by remember { mutableStateOf(false) }
    // 外观风格：material3 / miuix，设置里可自由切换
    var appearance by rememberPreference(appAppearanceKey, AppAppearance.MATERIAL3)
    // 当前是否 MIUIX 外观（决定整页用哪套排版渲染）
    val context = LocalContext.current
    val isMiuix = LocalIsMiuix.current

    var showBottomBarStyleDialog by remember { mutableStateOf(false) }
    var showPlayerStyleDialog by remember { mutableStateOf(false) }
    var themeColorHex by rememberPreference(themeColorKey, ThemePresets.DEFAULT)
    var showThemeColorDialog by remember { mutableStateOf(false) }
    var logout by rememberSaveable { mutableStateOf(false) }
    var ncmCookie by rememberPreference(ncmCookieKey, "")

    // ── 逐项构建（每项只建一次，两种外观的列表结构引用同一份数据）──
    val loginItem = SettingItemData(
        title = stringResource(if (ncmCookie.isNotEmpty()) R.string.logout else R.string.login),
        imageVector = if (ncmCookie.isNotEmpty()) Logout else Login,
        tileColor = if (ncmCookie.isNotEmpty()) MiuixTileColors.Red else MiuixTileColors.Blue,
        onClick = {
            if (ncmCookie.isNotEmpty())
                logout = true
            else
                navController.navigate(Screen.Login.route)
        }
    )
    // ── 每日签到 ──
    // 之前只做了「全自动静默签到」，用户既找不到入口、也看不出有没有生效。
    // 这里补上可见入口：开关 + 状态文字 + 点一下可手动补签。
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var autoSignIn by rememberPreference(com.rcmiku.music.constants.autoSignInKey, true)
    var lastSignDate by rememberPreference(com.rcmiku.music.constants.lastSignInDateKey, "")
    var signInBusy by remember { mutableStateOf(false) }
    var signInStatus by remember { mutableStateOf<String?>(null) }
    val todayStr = remember {
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
    }
    val signedToday = lastSignDate == todayStr

    val signInItem = SettingItemData(
        title = "每日签到",
        subtitle = signInStatus ?: when {
            autoSignIn && signedToday -> "今日已签到（$todayStr），明天自动继续"
            autoSignIn -> "开启：每次启动自动签到一次"
            else -> "已关闭自动签到（仍可点此手动签到）"
        },
        imageVector = Star,
        tileColor = if (signedToday) MiuixTileColors.Green else MiuixTileColors.Orange,
        trailingContent = {
            androidx.compose.material3.Switch(
                checked = autoSignIn,
                onCheckedChange = { autoSignIn = it }
            )
        },
        onClick = {
            if (!signInBusy) {
                signInBusy = true
                signInStatus = "正在签到…"
                scope.launch {
                    val outcome = com.rcmiku.ncmapi.api.account.SignInApi.dailySignIn()
                    signInStatus = outcome.message
                    if (outcome.result == com.rcmiku.ncmapi.api.account.SignInApi.Result.SUCCESS ||
                        outcome.result == com.rcmiku.ncmapi.api.account.SignInApi.Result.ALREADY_DONE
                    ) {
                        lastSignDate = todayStr
                    }
                    signInBusy = false
                }
            }
        }
    )

    // ── 歌词字体 ──
    var lyricFontName by rememberPreference(com.rcmiku.music.constants.lyricFontKey, "DEFAULT")
    var showLyricFontDialog by remember { mutableStateOf(false) }
    // 自定义字体：导入状态与文件选择器
    var customFontTick by remember { mutableStateOf(0) }
    // 已导入的自定义字体（可多个）；tick 用于导入/删除后强制刷新
    val customFonts = remember(customFontTick) {
        com.rcmiku.music.ui.components.CustomFontStore.list(context)
    }
    // 当前使用的自定义字体 id
    var lyricCustomFontId by rememberPreference(
        com.rcmiku.music.constants.lyricCustomFontIdKey, ""
    )
    val fontPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            val entry = com.rcmiku.music.ui.components.CustomFontStore.import(context, uri)
            customFontTick++
            if (entry != null) {
                // 导入成功后直接切到新字体
                lyricFontName = "CUSTOM"
                lyricCustomFontId = entry.id
                showLyricFontDialog = false
            }
        }
    }
    val lyricFontItem = SettingItemData(
        title = "歌词字体",
        subtitle = "当前：${com.rcmiku.music.ui.components.lyricFontFromName(lyricFontName).displayName()}",
        imageVector = GraphicEq,
        tileColor = MiuixTileColors.Pink,
        onClick = { showLyricFontDialog = true }
    )
    val progressBarItem = SettingItemData(
        title = "播放进度条",
        subtitle = "自定义轨道与滑块样式",
        imageVector = GraphicEq,
        tileColor = MiuixTileColors.Blue,
        onClick = { navController.navigate(Screen.ProgressBarStyle.route) }
    )
    // 设置备份：导出 / 导入的进行中状态
    var backupBusy by remember { mutableStateOf(false) }
    var backupMessage by remember { mutableStateOf<String?>(null) }
    val backupScope = rememberCoroutineScope()

    // 导出：系统文件选择器（用户选保存位置）
    val exportLauncher = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            backupBusy = true
            backupScope.launch {
                val r = com.rcmiku.music.data.SettingsBackup.exportTo(context, uri)
                backupBusy = false
                backupMessage = r.fold(
                    { "已导出 $it 项设置" },
                    { "导出失败：${it.message}" }
                )
            }
        }
    }
    // 导入：系统文件选择器
    val importLauncher = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            backupBusy = true
            backupScope.launch {
                val r = com.rcmiku.music.data.SettingsBackup.importFrom(context, uri)
                backupBusy = false
                backupMessage = r.fold(
                    { "已恢复 $it 项设置，部分改动需重启生效" },
                    { "导入失败：${it.message}" }
                )
            }
        }
    }

    var showBackupDialog by remember { mutableStateOf(false) }

    val backupItem = SettingItemData(
        title = "备份与恢复",
        subtitle = "导出当前设置为文件，或从文件恢复",
        imageVector = com.rcmiku.music.ui.icons.Copy,
        tileColor = MiuixTileColors.Green,
        onClick = { showBackupDialog = true }
    )

    // ── 应用字体（与歌词字体独立）──
    var appFontEnabled by rememberPreference(
        com.rcmiku.music.constants.appFontEnabledKey, false
    )
    var appFontName by rememberPreference(
        com.rcmiku.music.constants.appFontNameKey, ""
    )
    var fontMessage by remember { mutableStateOf<String?>(null) }

    // 文件选择器：选 .ttf / .otf
    val appFontPicker = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val result = com.rcmiku.music.ui.components.AppFont.importFrom(context, uri)
            result.onSuccess { name ->
                appFontName = name
                appFontEnabled = true
                fontMessage = "已导入：$name"
            }.onFailure {
                fontMessage = "导入失败：${it.message}"
            }
        }
    }

    val appFontItem = SettingItemData(
        title = "应用字体",
        subtitle = if (appFontEnabled && appFontName.isNotBlank()) appFontName
        else "默认（系统字体）",
        imageVector = com.rcmiku.music.ui.icons.Copy,
        tileColor = MiuixTileColors.Purple,
        onClick = { appFontEnabled = !appFontEnabled },
        trailingContent = {
            AppearanceSwitch(
                checked = appFontEnabled,
                onCheckedChange = { appFontEnabled = it }
            )
        }
    )
    val importFontItem = SettingItemData(
        title = "导入自定义字体",
        subtitle = "从设备选择 .ttf / .otf 字体文件，导入后立即生效",
        imageVector = com.rcmiku.music.ui.icons.Down,
        tileColor = MiuixTileColors.Green,
        onClick = { appFontPicker.launch(arrayOf("*/*")) }
    )

    val equalizerItem = SettingItemData(
        title = "均衡器",
        subtitle = "调整各频段增益，改善耳机/外放听感",
        imageVector = com.rcmiku.music.ui.icons.GraphicEq,
        tileColor = MiuixTileColors.Purple,
        onClick = { navController.navigate(Screen.Equalizer.route) }
    )

    val controlStyleItem = SettingItemData(
        title = stringResource(R.string.command_button),
        subtitle = stringResource(R.string.command_button_subtitle),
        imageVector = PlayPause,
        tileColor = MiuixTileColors.Purple,
        trailingContent = {
            AppearanceSwitch(
                checked = use40DpIcon,
                onCheckedChange = {
                    use40DpIcon = it
                }
            )
        },
        onClick = {
            use40DpIcon = !use40DpIcon
        }
    )
    val audioQualityItem = SettingItemData(
        title = stringResource(R.string.audio_quality),
        subtitle = when (audioQuality) {
            SongLevel.STANDARD -> stringResource(R.string.standard)
            SongLevel.HIGHER -> stringResource(R.string.higer)
            SongLevel.EXHIGH -> stringResource(R.string.exhigh)
            SongLevel.LOSSLESS -> stringResource(R.string.lossless)
            SongLevel.HIRES -> stringResource(R.string.hi_res)
        },
        imageVector = GraphicEq,
        tileColor = MiuixTileColors.Orange,
        // 无开关/尾部内容 → MIUIX 下渲染为导航行（右侧显示当前音质 + 箭头）
        onClick = {
            showDialog = true
        }
    )
    val autoSkipItem = SettingItemData(
        title = stringResource(R.string.auto_skip),
        imageVector = SkipNext,
        tileColor = MiuixTileColors.Green,
        trailingContent = {
            AppearanceSwitch(
                checked = autoSkipNextOnError,
                onCheckedChange = {
                    autoSkipNextOnError = it
                }
            )
        },
        onClick = {
            autoSkipNextOnError = !autoSkipNextOnError
        }
    )
    val playerStyleItem = SettingItemData(
        title = "播放页样式",
        subtitle = when (playerStyle) {
            PlayerStyle.COLOR_BLOCK -> "大色块（封面模糊背景）"
            PlayerStyle.MIUIX -> "MIUIX（HyperOS 风格）"
            PlayerStyle.PIXEL_EXPRESSIVE -> "像素表现力（封面主色）"
            else -> "原版（Material 3）"
        },
        imageVector = Album,
        tileColor = MiuixTileColors.Indigo,
        onClick = { showPlayerStyleDialog = true }
    )
    val themeColorItem = SettingItemData(
        title = "主题色",
        subtitle = themeColorHex.ifBlank { "默认（跟随系统动态取色）" },
        imageVector = Palette,
        tileColor = MiuixTileColors.Pink,
        onClick = { showThemeColorDialog = true }
    )
    val monetItem = SettingItemData(
        title = "莫奈取色",
        subtitle = if (monetColorEnabled) "播放页 / 歌词页颜色取自当前封面（背景模糊保留）"
        else "已关闭：播放页 / 歌词页改用主题色（背景模糊保留）",
        imageVector = AudioLines,
        tileColor = MiuixTileColors.Teal,
        trailingContent = {
            AppearanceSwitch(
                checked = monetColorEnabled,
                onCheckedChange = { monetColorEnabled = it }
            )
        },
        onClick = { monetColorEnabled = !monetColorEnabled }
    )
    val appearanceItem = SettingItemData(
        title = "MIUIX 外观",
        subtitle = if (appearance == AppAppearance.MIUIX) "当前：MIUIX（HyperOS 风格）"
        else "当前：类安卓（Material 3）",
        imageVector = Icons.Default.Settings,
        tileColor = MiuixTileColors.Blue,
        onClick = {
            appearance = if (appearance == AppAppearance.MIUIX) AppAppearance.MATERIAL3
            else AppAppearance.MIUIX
        },
        trailingContent = {
            AppearanceSwitch(
                checked = appearance == AppAppearance.MIUIX,
                onCheckedChange = {
                    appearance = if (it) AppAppearance.MIUIX else AppAppearance.MATERIAL3
                }
            )
        }
    )
    val bottomBarStyleItem = SettingItemData(
        title = "底栏样式",
        subtitle = if (bottomBarStyle == BottomBarStyle.FLOATING) "悬浮胶囊（首页 / 搜索 / 我的）"
        else "原版底部导航栏（首页 / 探索 / 搜索 / 个人中心）",
        imageVector = LibraryMusic,
        tileColor = MiuixTileColors.Yellow,
        onClick = { showBottomBarStyleDialog = true },
        summaryBelow = true
    )
    val frostedItem = SettingItemData(
        title = "底栏磨砂玻璃",
        subtitle = when {
            // 低版本没有 RenderEffect，模糊不可能生效 —— 如实告诉用户
            android.os.Build.VERSION.SDK_INT < 32 ->
                "当前系统（Android ${android.os.Build.VERSION.RELEASE}）不支持实时模糊，开启也不会生效"
            frostedBottomBar && bottomBarStyle != BottomBarStyle.FLOATING ->
                "已开启：底栏与播放条为半透明磨砂"
            frostedBottomBar -> "已开启：主胶囊与搜索球为半透明磨砂"
            else -> "已关闭：底栏为实心表面（对比度更稳）"
        },
        imageVector = DragHandle,
        tileColor = MiuixTileColors.Gray,
        trailingContent = {
            AppearanceSwitch(
                checked = frostedBottomBar,
                onCheckedChange = { frostedBottomBar = it }
            )
        },
        onClick = { frostedBottomBar = !frostedBottomBar }
    )
    val tvLayoutItem = SettingItemData(
        title = "电视 / 遥控器布局",
        subtitle = when (tvLayout) {
            TabletLayout.ON -> "已开启：方向键焦点框 + 遥控器按键"
            TabletLayout.OFF -> "已关闭：使用触摸操作"
            else -> "自动判断：检测到电视 / 无触摸屏时启用"
        },
        imageVector = Down,
        tileColor = MiuixTileColors.Purple,
        onClick = { showTvLayoutDialog = true },
        summaryBelow = true
    )
    val tabletLayoutItem = SettingItemData(
        title = "平板 / 大屏布局",
        subtitle = when (tabletLayout) {
            TabletLayout.ON -> "强制使用：左侧导航边栏 + 双栏内容"
            TabletLayout.OFF -> "强制关闭：即使在大屏上也用手机布局"
            else -> "自动判断：短边 ≥ 600dp 的屏幕使用平板布局"
        },
        imageVector = Down,
        tileColor = MiuixTileColors.Blue,
        onClick = { showTabletLayoutDialog = true },
        summaryBelow = true
    )
    // ── 下载行为开关（5 个）──
    var skipExisting by rememberPreference(com.rcmiku.music.constants.downloadSkipExistingKey, true)
    var embedCover by rememberPreference(com.rcmiku.music.constants.downloadEmbedCoverKey, true)
    var embedLyric by rememberPreference(com.rcmiku.music.constants.downloadEmbedLyricKey, true)
    var saveLrcFile by rememberPreference(com.rcmiku.music.constants.downloadSaveLrcFileKey, true)
    var broadcastLyric by rememberPreference(com.rcmiku.music.constants.broadcastLyricKey, false)

    val skipExistingItem = SettingItemData(
        title = "跳过已存在的文件",
        subtitle = "目标目录已有同名文件时直接跳过，不重复下载。",
        imageVector = Down,
        tileColor = MiuixTileColors.Blue,
        summaryBelow = true,
        trailingContent = {
            AppearanceSwitch(checked = skipExisting, onCheckedChange = { skipExisting = it })
        }
    )
    val embedCoverItem = SettingItemData(
        title = "内嵌封面",
        subtitle = "下载完成后把封面写进音频文件标签（本地封面也能内嵌）。",
        imageVector = Album,
        tileColor = MiuixTileColors.Orange,
        summaryBelow = true,
        trailingContent = {
            AppearanceSwitch(checked = embedCover, onCheckedChange = { embedCover = it })
        }
    )
    val embedLyricItem = SettingItemData(
        title = "内嵌歌词",
        subtitle = "把歌词写进音频文件标签，播放器可直接读取。",
        imageVector = LibraryMusic,
        tileColor = MiuixTileColors.Purple,
        summaryBelow = true,
        trailingContent = {
            AppearanceSwitch(checked = embedLyric, onCheckedChange = { embedLyric = it })
        }
    )
    val saveLrcItem = SettingItemData(
        title = "同时保存歌词文件",
        subtitle = "在音频同目录生成同名 .lrc 歌词文件。",
        imageVector = Palette,
        tileColor = MiuixTileColors.Teal,
        summaryBelow = true,
        trailingContent = {
            AppearanceSwitch(checked = saveLrcFile, onCheckedChange = { saveLrcFile = it })
        }
    )
    val broadcastLyricItem = SettingItemData(
        title = "对外广播歌词",
        subtitle = "打开后，系统媒体标题将实时刷新为当前播放的歌词，" +
            "可在应用外（通知栏/锁屏/蓝牙设备）显示歌词；关闭则恢复原始歌曲标题。",
        imageVector = AudioLines,
        tileColor = MiuixTileColors.Pink,
        summaryBelow = true,
        trailingContent = {
            AppearanceSwitch(checked = broadcastLyric, onCheckedChange = { broadcastLyric = it })
        }
    )

    val downloadItem = SettingItemData(
        title = "下载管理",
        subtitle = "查看已下载歌曲、重试失败任务、清理占用空间",
        imageVector = Down,
        tileColor = MiuixTileColors.Blue,
        onClick = { navController.navigate(DownloadsNav) },
        summaryBelow = true
    )
    val cacheItem = SettingItemData(
        title = "缓存管理",
        subtitle = "查看并清理图片缓存、临时缓存与音源直链缓存",
        imageVector = Icons.Default.Refresh,
        tileColor = MiuixTileColors.Orange,
        onClick = { navController.navigate(Screen.Cache.route) },
        summaryBelow = true
    )
    // 只保留「关于」一项（原「开发者」「源代码」已移除），
    // 作者/基于/原作链接/免责声明统一放在关于页的一个大卡片里
    val aboutItem = SettingItemData(
        title = stringResource(R.string.about),
        imageVector = com.rcmiku.music.ui.icons.Cloud,
        tileColor = MiuixTileColors.Gray,
        onClick = { navController.navigate(Screen.About.route) }
    )

    // Material 3：维持原有「基本设置一大组 + 关于」的结构
    // Material 3：按功能分组。
    //
    // 原先是「基本设置」一个大标题下平铺 15 项，没有任何分隔 ——
    // 登录、进度条、音质、主题、平板布局、下载、缓存全堆在一起，很难扫读。
    // 现与 MIUIX 的 miuixSections 保持一致的分组与顺序。
    // ★ 设置项只有这一份数据源。
    //
    //   历史上 MD3 与 MIUIX 各维护一份分组列表（baseSettingItems / miuixSections），
    //   新增功能时反复出现「只加进一份、另一份看不到」的事故（每日签到 / 平板布局 /
    //   电视布局 / 歌词字体 都踩过）。现改为唯一数据源 settingSections，
    //   两个主题各自只负责「渲染」这份数据，不再有内容分叉的可能。
    // ── 设置项总表（按分类）──
    //   一级页只显示分类入口，点进去才是具体设置项。
    //   24 个设置项平铺一屏太挤（用户反馈「设置有点杂乱」）。
    // 全部分类（一级页显示入口用）
    val allSections: List<Pair<String, List<SettingItemData>>> = listOf(
        "账号" to listOf(loginItem, signInItem),
        "播放" to listOf(controlStyleItem, audioQualityItem, autoSkipItem, playerStyleItem, progressBarItem, equalizerItem, lyricFontItem),
        "外观" to listOf(themeColorItem, monetItem, appearanceItem, bottomBarStyleItem, frostedItem, appFontItem, importFontItem),
        "布局" to listOf(tabletLayoutItem, tvLayoutItem),
        "存储" to listOf(
            downloadItem,
            skipExistingItem, embedCoverItem, embedLyricItem, saveLrcItem,
            broadcastLyricItem,
            backupItem,
            cacheItem
        ),
        "关于" to listOf(aboutItem)
    )

    /**
     * 一级页的分类入口：标题 + 图标 + 项数摘要。
     *
     * id 用于二级页路由；「关于」只有一个开关项，仍然走二级页保持一致性。
     */
    val settingCategories = listOf(
        SettingsCategoryEntry("account", "账号", UserRound, "登录、每日签到"),
        SettingsCategoryEntry("playback", "播放", com.rcmiku.music.ui.icons.PlayArrow, "播放页样式、音质、控件、歌词字体"),
        SettingsCategoryEntry("appearance", "外观", Palette, "主题色、取色、底栏、磨砂"),
        SettingsCategoryEntry("layout", "布局", com.rcmiku.music.ui.icons.GraphicEq, "平板 / 大屏、电视 / 遥控器"),
        SettingsCategoryEntry("storage", "存储", com.rcmiku.music.ui.icons.LibraryMusic, "下载、标签、缓存"),
        // 「关于」不再走二级页 —— 它只有一项，多一层点击没意义（用户反馈）。
    )
    // 分类 id → 该项列表；二级页按 id 取用
    val sectionById: Map<String, List<SettingItemData>> = allSections
        .mapNotNull { (label, items) -> categoryLabelToId(label)?.let { it to items } }
        .toMap()

    // ── 按 onlyCategory 过滤 ──
    //   一级页（onlyCategory == null）：渲染分类入口，不渲染具体设置项
    //   二级页：只渲染该分类的设置项
    val settingSections: List<Pair<String, List<SettingItemData>>> =
        if (onlyCategory == null) emptyList()
        else listOf(
            (allSections.firstOrNull { (label, _) ->
                categoryLabelToId(label) == onlyCategory
            }?.first ?: "") to
                (sectionById[onlyCategory] ?: emptyList())
        )

    // 顶栏标题：二级页显示分类名，一级页显示「设置」
    val screenTitle = when (onlyCategory) {
        "account" -> "账号"
        "playback" -> "播放"
        "appearance" -> "外观"
        "layout" -> "布局"
        "storage" -> "存储"
        "about" -> "关于"
        else -> stringResource(R.string.settings)
    }

    Scaffold(
        topBar = {
            if (isMiuix) {
                // HyperOS 大标题顶栏（返回箭头 + 30sp 粗体标题，坐在页面背景上）
                MiuixTopBar(
                    title = screenTitle,
                    showBack = true,
                    onBack = { navController.navigateUp() }
                )
            } else {
                TopAppBar(
                    title = { Text(screenTitle) },
                    navigationIcon = {
                        IconButton(onClick = {
                            navController.navigateUp()
                        },
                            modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null
                            )
                        }
                    },
                )
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(horizontal = miuixDp(12.dp, 0.dp)),
            verticalArrangement = Arrangement.spacedBy(miuixDp(2.dp, 0.dp)),
            // ★ 必须叠加「悬浮控件让位」：
            //   NavGraph 的 bottomPadding 是通过 windowInsetsPadding 缩小 NavHost 可视区实现的，
            //   而 Scaffold 会按自己的 inset 重新算一遍，把那份空间又补回来 ——
            //   结果列表底边正好落在迷你条下面，最后一项（「关于」）被永久遮挡、点不到。
            //   正确做法是给列表加 contentPadding（可滚动余量），而不是缩小容器。
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() +
                    com.rcmiku.music.ui.components.LocalFloatingNavContentPadding.current
            )
        ) {
            if (onlyCategory == null) {
                // ── 一级页：只显示分类入口，点进去才是具体设置项 ──
                //   之前 24 个设置项全平铺在这一页，又长又乱（用户反馈）。
                item { Spacer(Modifier.height(miuixDp(8.dp, 4.dp))) }
                if (isMiuix) {
                    item {
                        MiuixCardGroup(
                            contents = settingCategories.map { cat ->
                                {
                                    MiuixRow(
                                        title = cat.title,
                                        icon = cat.icon,
                                        tileColor = MiuixTileColors.Blue,
                                        summary = cat.subtitle,
                                        showChevron = true,
                                        onClick = {
                                            navController.navigate(
                                                Screen.SettingsCategory.createRoute(cat.id)
                                            )
                                        },
                                    )
                                }
                            }
                        )
                    }
                } else {
                    // MD3 也用卡片分组，和二级页保持一致的视觉语言。
                    // 之前这里是扁平 ListItem 平铺，跟二级页的卡片风格割裂（用户截图反馈）。
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        ) {
                            Column {
                                settingCategories.forEachIndexed { index, cat ->
                                    ListItem(
                                        headlineContent = { Text(cat.title) },
                                        supportingContent = {
                                            Text(
                                                cat.subtitle,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        },
                                        leadingContent = {
                                            Icon(
                                                cat.icon,
                                                null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        trailingContent = {
                                            Icon(
                                                com.rcmiku.music.ui.icons.ChevronRight,
                                                null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        colors = ListItemDefaults.colors(
                                            containerColor = Color.Transparent
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusable()
                                            .tvFocusOutline(RoundedCornerShape(12.dp))
                                            .clickable {
                                                navController.navigate(
                                                    Screen.SettingsCategory.createRoute(cat.id)
                                                )
                                            }
                                    )
                                    // 卡片内分隔线（最后一项不加）
                                    if (index != settingCategories.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(start = 56.dp),
                                            color = MaterialTheme.colorScheme.outlineVariant
                                                .copy(alpha = 0.5f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                // ── 「关于」直接放一级页（只有一项，不必多一层）──
                item { Spacer(Modifier.height(12.dp)) }
                if (isMiuix) {
                    item {
                        MiuixCardGroup(
                            contents = listOf {
                                MiuixRow(
                                    title = aboutItem.title,
                                    icon = aboutItem.imageVector,
                                    tileColor = MiuixTileColors.Gray,
                                    summary = aboutItem.subtitle,
                                    showChevron = true,
                                    onClick = aboutItem.onClick,
                                )
                            }
                        )
                    }
                } else {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        ) {
                            ListItem(
                                headlineContent = { Text(aboutItem.title) },
                                supportingContent = aboutItem.subtitle?.let {
                                    { Text(it, style = MaterialTheme.typography.bodySmall) }
                                },
                                leadingContent = aboutItem.imageVector?.let {
                                    { Icon(it, null, tint = MaterialTheme.colorScheme.primary) }
                                },
                                trailingContent = {
                                    Icon(
                                        com.rcmiku.music.ui.icons.ChevronRight,
                                        null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusable()
                                    .tvFocusOutline(RoundedCornerShape(12.dp))
                                    .clickable { aboutItem.onClick?.invoke() }
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            } else if (isMiuix) {
                // ── MIUIX 排版：分区标签 + 分组卡片（旧版平铺，保留）──
                settingSections.forEach { (label, items) ->
                    if (label.isNotEmpty()) {
                        item {
                            MiuixSectionLabel(text = label)
                        }
                    } else {
                        // 分组之间的呼吸感（参考 HyperOS 系统设置的间距）
                        item { Spacer(Modifier.height(20.dp)) }
                    }
                    item {
                        MiuixCardGroup(
                            contents = items.map { data ->
                                {
                                    // 带开关的行：副标题在标题下方；
                                    // 导航行：短副标题作为「当前值」放右侧 + 箭头；
                                    // 长副标题（summaryBelow）同样放标题下方 —— HyperOS 惯例
                                    val hasSwitch = data.trailingContent != null
                                    val below = hasSwitch || data.summaryBelow
                                    MiuixRow(
                                        title = data.title,
                                        icon = data.imageVector,
                                        tileColor = data.tileColor,
                                        summary = if (below) data.subtitle else null,
                                        rightText = if (!below) data.subtitle else null,
                                        showChevron = !hasSwitch && data.onClick != null,
                                        onClick = data.onClick,
                                        trailing = data.trailingContent
                                    )
                                }
                            }
                        )
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            } else {
                // ── Material 3 排版：按功能分组 ──
                settingSections.forEachIndexed { sectionIndex, (label, items) ->
                    item {
                        Text(
                            label,
                            modifier = Modifier.padding(
                                start = 12.dp,
                                end = 12.dp,
                                top = if (sectionIndex == 0) 12.dp else miuixDp(20.dp, 20.dp),
                                bottom = 6.dp
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    itemsIndexed(items) { index, item ->
                        val shape = getItemShape(
                            prevItem = items.getOrNull(index - 1),
                            nextItem = items.getOrNull(index + 1),
                            corner = SettingItemCorner,
                            subCorner = SettingItemSubCorner,
                        )
                        SettingCard(
                            title = item.title,
                            description = item.subtitle,
                            shape = shape,
                            imageVector = item.imageVector,
                            onClick = item.onClick,
                            trailingContent = item.trailingContent
                        )
                    }
                }
            }
        }
    }

    if (showLyricFontDialog) {
        AlertDialog(
            onDismissRequest = { showLyricFontDialog = false },
            title = { Text("歌词字体") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 480.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    // 内置字体
                    com.rcmiku.music.ui.components.LyricFont.entries
                        .filter { it != com.rcmiku.music.ui.components.LyricFont.CUSTOM }
                        .forEach { f ->
                            val selected = lyricFontName == f.name
                            FontRow(
                                name = f.displayName(),
                                selected = selected,
                                fontFamily = f.family,
                                weight = f.weight,
                                fontStyle = f.style
                            ) {
                                lyricFontName = f.name
                                showLyricFontDialog = false
                                lyricCustomFontId = ""
                            }
                        }

                    // ── 已导入的自定义字体（可多个）──
                    if (customFonts.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "已导入的字体",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        customFonts.forEach { entry ->
                            val selected = lyricFontName == "CUSTOM" &&
                                lyricCustomFontId == entry.id
                            FontRow(
                                name = entry.displayName,
                                selected = selected,
                                subtitle = "${entry.sizeBytes / 1024} KB",
                                fontFamily = com.rcmiku.music.ui.components.CustomFontStore
                                    .fontFamily(context, entry.id),
                                onDelete = {
                                    com.rcmiku.music.ui.components.CustomFontStore
                                        .remove(context, entry.id)
                                    if (lyricCustomFontId == entry.id) {
                                        lyricCustomFontId = ""
                                        if (lyricFontName == "CUSTOM") lyricFontName = "DEFAULT"
                                    }
                                    customFontTick++
                                }
                            ) {
                                lyricFontName = "CUSTOM"
                                lyricCustomFontId = entry.id
                                showLyricFontDialog = false
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { fontPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("导入字体文件（支持 zip）")
                    }
                    Text(
                        text = "可导入多个；zip 包里会自动提取第一个字体",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    fontMessage?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLyricFontDialog = false }) { Text("关闭") }
            }
        )
    }

    if (showThemeColorDialog) {
        ThemeColorDialog(
            currentHex = themeColorHex,
            onPick = { themeColorHex = it },
            onReset = { themeColorHex = ThemePresets.DEFAULT },
            onDismiss = { showThemeColorDialog = false }
        )
    }

    if (showTvLayoutDialog) {
        AlertDialog(
            onDismissRequest = { showTvLayoutDialog = false },
            title = { Text("电视 / 遥控器布局") },
            text = {
                Column {
                    listOf(
                        TabletLayout.AUTO to "自动判断（推荐）",
                        TabletLayout.ON to "强制开启（方向键焦点）",
                        TabletLayout.OFF to "强制关闭"
                    ).forEach { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable { tvLayout = value }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = tvLayout == value,
                                onClick = { tvLayout = value }
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTvLayoutDialog = false }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("完成") }
            }
        )
    }

    if (showTabletLayoutDialog) {
        AlertDialog(
            onDismissRequest = { showTabletLayoutDialog = false },
            title = { Text("平板 / 大屏布局") },
            text = {
                Column {
                    listOf(
                        TabletLayout.AUTO to "自动判断（推荐）",
                        TabletLayout.ON to "始终使用平板布局",
                        TabletLayout.OFF to "始终使用手机布局"
                    ).forEach { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable { tabletLayout = value }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = tabletLayout == value,
                                onClick = { tabletLayout = value }
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTabletLayoutDialog = false }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("完成") }
            }
        )
    }

    if (showBottomBarStyleDialog) {
        AlertDialog(
            onDismissRequest = { showBottomBarStyleDialog = false },
            title = { Text("底栏样式") },
            text = {
                Column {
                    listOf(
                        BottomBarStyle.DEFAULT to "原版底部导航栏",
                        BottomBarStyle.FLOATING to "悬浮胶囊（首页 / 搜索 / 我的）"
                    ).forEach { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable { bottomBarStyle = value }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = bottomBarStyle == value, onClick = { bottomBarStyle = value })
                            Spacer(Modifier.width(12.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBottomBarStyleDialog = false }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("完成") }
            }
        )
    }

    if (showPlayerStyleDialog) {
        AlertDialog(
            onDismissRequest = { showPlayerStyleDialog = false },
            title = { Text("播放页样式") },
            text = {
                Column {
                    listOf(
                        PlayerStyle.MD3 to "原版（Material 3）",
                        PlayerStyle.COLOR_BLOCK to "大色块（封面模糊背景）",
                        PlayerStyle.MIUIX to "MIUIX（HyperOS 风格）",
                        PlayerStyle.PIXEL_EXPRESSIVE to "像素表现力（封面主色）"
                    ).forEach { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusable()
                                .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable { playerStyle = value }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = playerStyle == value, onClick = { playerStyle = value })
                            Spacer(Modifier.width(12.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlayerStyleDialog = false }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))) { Text("完成") }
            }
        )
    }

    if (showBackupDialog) {
        BackupDialog(
            busy = backupBusy,
            message = backupMessage,
            onExport = {
                exportLauncher.launch("feiyu-settings-backup.json")
            },
            onImport = {
                importLauncher.launch(arrayOf("application/json", "*/*"))
            },
            onDismiss = {
                showBackupDialog = false
                backupMessage = null
            }
        )
    }

    if (showDialog) {
        SongQualityDialog(
            currentLevel = audioQuality,
            onDismiss = { showDialog = false },
            onQualitySelected = { audioQuality = it }
        )
    }

    if (logout) {
        Dialog(
            onConfirmation = {
                ncmCookie = ""
                logout = false
            },
            onDismissRequest = {
                logout = false
            },
            dialogTitle = stringResource(R.string.logout),
        )
    }
}

@Composable
fun SettingCard(
    title: String,
    description: String? = null,
    imageVector: ImageVector,
    shape: Shape,
    onClick: (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
) {
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        SettingItem(
            imageVector = imageVector,
            title = title,
            description = description,
            onClick = onClick,
            trailingContent = trailingContent
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingItem(
    imageVector: ImageVector,
    title: String,
    description: String? = null,
    onClick: (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SettingItemHeight)
            .combinedClickable(
                onClick = {
                    onClick?.invoke()
                },
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            imageVector = imageVector,
            contentDescription = null,
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.surfaceTint),
            modifier = Modifier.padding(start = 12.dp)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    top = 12.dp,
                    bottom = 12.dp
                ),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
        // 尾部内容（开关等）：右侧留出 12dp，与原版的 Spacer(12dp) 等价
        Box(modifier = Modifier.padding(end = 12.dp)) {
            trailingContent?.invoke()
        }
    }
}


/**
 * 一级设置页的分类入口。
 *
 * @param id 二级页路由用的分类 id
 * @param subtitle 摘要文案（让用户点之前知道里面有什么）
 */
data class SettingsCategoryEntry(
    val id: String,
    val title: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val subtitle: String,
)
data class SettingItemData(
    val title: String,
    val subtitle: String? = null,
    val imageVector: ImageVector,
    /** MIUIX 图标色块颜色（实心）；Unspecified 时渲染层回退到主色 */
    val tileColor: Color = Color.Unspecified,
    val onClick: (() -> Unit)? = null,
    val trailingContent: @Composable (() -> Unit)? = null,
    /** MIUIX 导航行：副标题较长时放标题下方（而非右侧当前值位置） */
    val summaryBelow: Boolean = false
)

/**
 * 字体选择对话框里的一行。
 *
 * @param onDelete 非空时右侧显示删除按钮（自定义字体才有）
 */
@Composable
private fun FontRow(
    name: String,
    selected: Boolean,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    weight: androidx.compose.ui.text.font.FontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
    fontStyle: androidx.compose.ui.text.font.FontStyle = androidx.compose.ui.text.font.FontStyle.Normal,
    subtitle: String? = null,
    onDelete: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .focusable()
            .tvRowHighlight(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = "山有木兮木有枝",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = fontFamily ?: androidx.compose.ui.text.font.FontFamily.Default,
                fontWeight = weight,
                fontStyle = fontStyle
            ),
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (onDelete != null) {
            TextButton(
                onClick = onDelete,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(6.dp)
            ) {
                Text("删除", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** 分类中文名 ↔ 路由 id 的映射（二级页取标题用）。 */
private fun categoryLabelToId(label: String): String? = when (label) {
    "账号" -> "account"
    "播放" -> "playback"
    "外观" -> "appearance"
    "布局" -> "layout"
    "存储" -> "storage"
    "关于" -> "about"
    else -> null
}

/**
 * 备份与恢复对话框：两个动作 + 结果提示。
 *
 * 只备份偏好设置（白名单），不含登录凭据与音源脚本。
 */
@Composable
private fun BackupDialog(
    busy: Boolean,
    message: String?,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("备份与恢复") },
        text = {
            Column {
                Text(
                    "把当前个性化设置导出为文件，换设备时能一次恢复。",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "包含：播放页样式、音质、均衡器、主题色、底栏、布局、下载选项等。\n" +
                        "不含：登录状态、音源脚本。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                message?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = onExport,
                enabled = !busy
            ) { Text(if (busy) "处理中…" else "导出") }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(
                onClick = onImport,
                enabled = !busy
            ) { Text("导入") }
        }
    )
}
