package com.rcmiku.music.constants

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

val ncmCookieKey = stringPreferencesKey("ncmCookie")
val use40DpIconKey = booleanPreferencesKey("use40DpIcon")
val currentPlayMediaIdKey = longPreferencesKey("currentPlayMediaId")
val autoSkipNextOnErrorKey = booleanPreferencesKey("autoSkipNextOnError")
val audioQualityKey = stringPreferencesKey("audioQuality")
val userIdKye = longPreferencesKey("userId")

// 洛雪 JS 音源
val sourcePlaybackEnabledKey = booleanPreferencesKey("sourcePlaybackEnabled")
val activeSourceIdKey = stringPreferencesKey("activeSourceId")
val sourceQualityKey = stringPreferencesKey("sourceQuality")

// 底栏样式：原版底部导航栏 / 悬浮胶囊
val bottomBarStyleKey = stringPreferencesKey("bottomBarStyle")

object BottomBarStyle {
    const val DEFAULT = "default"
    const val FLOATING = "floating"

    val all = listOf(DEFAULT, FLOATING)
}

// 播放页样式：原版 Material 3 / 大色块（封面模糊背景）/ MIUIX（HyperOS 风格）
val playerStyleKey = stringPreferencesKey("playerStyle")

object PlayerStyle {
    const val MD3 = "md3"
    const val COLOR_BLOCK = "colorblock"
    const val MIUIX = "miuix"
    // 像素播放器（Pixel Player）移植的样式
    // （PIXEL_CLASSIC 已移除：观感与原版差距大，用户要求删掉）
    const val PIXEL_EXPRESSIVE = "pixel_expressive"

    val all = listOf(MD3, COLOR_BLOCK, MIUIX, PIXEL_EXPRESSIVE)
}

// 莫奈取色：从封面提取主色用于播放页/歌词页。
// 关闭后播放页与歌词页改用主题色（背景模糊效果保留）。
val monetColorEnabledKey = booleanPreferencesKey("monetColorEnabled")

// 歌词页：非当前行是否虚化
val lyricBlurEnabledKey = booleanPreferencesKey("lyricBlurEnabled")

// 用户自定义主题色（#RRGGBB；空字符串表示使用默认配色/动态取色）
val themeColorKey = stringPreferencesKey("themeColor")

/** 主题色预设（6 个） */
object ThemePresets {
    const val DEFAULT = ""

    val presets: List<Pair<String, String>> = listOf(
        "F26B8A" to "樱粉",
        "F5A65B" to "暖橙",
        "6BBF8A" to "青竹",
        "5B9BF5" to "天蓝",
        "8A6BF2" to "暮紫",
        "E05A5A" to "赤红"
    )
}

/** 外观风格：material3（类安卓）/ miuix（HyperOS）。仅调试版可切换 */
val appAppearanceKey = stringPreferencesKey("appAppearance")

object AppAppearance {
    /** 类安卓（Material 3）—— 默认 */
    const val MATERIAL3 = "material3"

    /** MIUIX / HyperOS 风格 */
    const val MIUIX = "miuix"

    val all = listOf(MATERIAL3, MIUIX)
}

// 听歌排行：是否把「本机音源播放」的次数合并进排行
val showSourcePlayRecordKey = booleanPreferencesKey("showSourcePlayRecord")

// 底栏磨砂玻璃：主胶囊与搜索球改成半透明表面（保持可读性）
val frostedBottomBarKey = booleanPreferencesKey("frostedBottomBar")

/**
 * 平板/大屏布局开关。
 *
 * 三个状态：
 *   · AUTO（默认）—— 按设备短边自动判断（≥600dp 视为平板，直接用双栏）
 *   · ON           —— 强制使用双栏/边栏的大屏形态
 *   · OFF          —— 强制使用手机形态（即使在大屏上）
 *
 * 为什么用三态而不是布尔：用户可能想把平板当手机用（单手操作），
 * 也可能想在手机上体验双栏。AUTO 负责「默认给对」，另两个负责覆盖。
 */
val tabletLayoutKey = stringPreferencesKey("tabletLayout")

object TabletLayout {
    const val AUTO = "auto"
    const val ON = "on"
    const val OFF = "off"

    val all = listOf(AUTO, ON, OFF)
}

/**
 * 电视（D-pad）布局开关。
 *
 *   · AUTO（默认）—— 检测到遥控器 / 无触摸屏 / 短边 ≥ 720dp 且横屏时启用
 *   · ON           —— 强制启用（方便在手机上预先验证焦点行为）
 *   · OFF          —— 强制关闭
 */
val tvLayoutKey = stringPreferencesKey("tvLayout")

// ── 每日自动签到 ──────────────────────────────────────────────────────
/**
 * 上次签到的日期（yyyy-MM-dd）。用来保证「每天只尝试一次」，
 * 避免每次打开应用都打一次接口 —— 服务端虽然会回「重复签到」，
 * 但一天几十次请求没必要，也容易被风控盯上。
 */
val lastSignInDateKey = stringPreferencesKey("lastSignInDate")

/** 自动签到开关（默认开；失败不打扰用户）。 */
val autoSignInKey = booleanPreferencesKey("autoSignIn")

// ── 播放进度条外观 ──────────────────────────────────────────────
/** 轨道样式（枚举名，如 STANDARD） */
val progressTrackStyleKey = stringPreferencesKey("progressTrackStyle")

/** 滑块样式（枚举名，如 DEFAULT） */
val progressThumbStyleKey = stringPreferencesKey("progressThumbStyle")

/** 播放时滑块是否持续旋转 */
val progressThumbSpinKey = booleanPreferencesKey("progressThumbSpin")

// ── 歌词外观 ──────────────────────────────────────────────────
/** 歌词字体（枚举名，如 SERIF） */
val lyricFontKey = stringPreferencesKey("lyricFont")

/** 当前选中的自定义字体 id（对应 CustomFontStore 清单里的 id） */
val lyricCustomFontIdKey = stringPreferencesKey("lyricCustomFontId")

// ── 下载行为开关 ──────────────────────────────────────────────
/** 目标目录已有同名文件时直接跳过，不重复下载（默认开） */
val downloadSkipExistingKey = booleanPreferencesKey("downloadSkipExisting")

/** 下载完成后把封面写入音频标签（默认开） */
val downloadEmbedCoverKey = booleanPreferencesKey("downloadEmbedCover")

/** 把歌词写入音频标签（默认开） */
val downloadEmbedLyricKey = booleanPreferencesKey("downloadEmbedLyric")

/** 在音频同目录生成同名 .lrc 文件（默认开） */
val downloadSaveLrcFileKey = booleanPreferencesKey("downloadSaveLrcFile")

/** 对外广播歌词：媒体标题实时刷新为当前播放的歌词行（默认关） */
val broadcastLyricKey = booleanPreferencesKey("broadcastLyric")

/** 是否已同意「脚本订阅源」的免责声明（首次进入时弹窗，同意后置 true） */
val sourceMarketDisclaimerAcceptedKey = booleanPreferencesKey("sourceMarketDisclaimerAccepted")

// ── 均衡器 ──

/** 均衡器总开关 */
val equalizerEnabledKey = booleanPreferencesKey("equalizerEnabled")

/** 当前预置方案 id（flat / bass / vocal / rock / pop / classical / custom） */
val equalizerPresetKey = stringPreferencesKey("equalizerPreset")

/**
 * 各频段增益（dB），逗号分隔的浮点串。
 * 频段固定为 60 / 230 / 910 / 3600 / 14000 Hz（5 段）。
 * 只在 preset == "custom" 时生效。
 */
val equalizerBandGainsKey = stringPreferencesKey("equalizerBandGains")

/** 是否已完成首次启动引导（完成或跳过都置 true） */
val onboardingDoneKey = booleanPreferencesKey("onboardingDone")

/**
 * 平台路由表：每个音乐平台（wy/tx/kw/kg/mg/qs…）对应音源优先链。
 *
 * 格式：`平台:音源id1,音源id2|平台:音源id1`
 * 第一个是首选（实线），后续是备用（虚线）；没出现在表里的平台走默认逻辑。
 *
 * 为什么需要：聚合音源各有强项——星海擅长 QQ/酷狗、墨澜擅长酷我。
 * 之前只能设一个全局音源，某个平台它不给力就整首歌失败；
 * 现在可以按平台给每个音源排序，失败自动下探下一个。
 */
val platformRoutesKey = stringPreferencesKey("platformRoutes")

/** 歌词页动画模式（classic / aurora / stardrift / vinyl） */
val lyricVisualizerKey = stringPreferencesKey("lyricVisualizer")

// ── 应用全局字体（与歌词字体独立）──

/** 是否启用导入的应用字体 */
val appFontEnabledKey = booleanPreferencesKey("appFontEnabled")

/** 已导入字体的显示名（仅用于设置页展示） */
val appFontNameKey = stringPreferencesKey("appFontName")

// ── 缓存上限（用户可调）──

/**
 * 图片磁盘缓存上限（MB）。0 = 跟随设备自动分档。
 * 可选：0(自动) / 100 / 200 / 400 / 800
 */
val imageCacheLimitMbKey = intPreferencesKey("imageCacheLimitMb")

/**
 * 图片内存缓存上限（MB）。0 = 跟随设备自动分档。
 * 可选：0(自动) / 16 / 32 / 64
 */
val memoryCacheLimitMbKey = intPreferencesKey("memoryCacheLimitMb")
