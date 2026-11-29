package com.rcmiku.music.data

import android.content.Context
import com.rcmiku.music.constants.activeSourceIdKey
import com.rcmiku.music.constants.sourcePlaybackEnabledKey
import com.rcmiku.music.constants.sourceQualityKey
import com.rcmiku.music.utils.dataStore
import com.rcmiku.ncmapi.api.player.SongLevel
import kotlinx.coroutines.flow.first

/**
 * 「用洛雪音源解析播放地址」的运行时开关。
 *
 * 洛雪音源分为两类：一类自带搜索（如聚合源的 qsvip），另一类只提供 musicUrl（如星海）。
 * 后者依赖 App 侧提供的歌曲信息，因此开启本开关后，网易云歌曲会改用音源解析播放地址，
 * 解析失败时自动回退到网易云官方接口。
 */
object SourcePlayback {

    @Volatile
    private var enabled = false

    @Volatile
    private var activeId: String? = null

    /** 音源音质跟随应用「音质」设置 */
    const val AUTO = "auto"

    @Volatile
    private var qualityValue: String = AUTO

    /** 当前生效的音源 id；未开启时返回 null。 */
    fun activeSourceId(): String? = if (enabled) activeId else null

    /** 音源设置页里选的音质（可能是 [AUTO]，表示跟随应用音质） */
    val quality: String get() = qualityValue

    /**
     * 把应用「音质」设置（[SongLevel]）换算成音源可用的音质值。
     * 音源脚本通常自带降级逻辑（例如星海的 mapQuality），超出其能力时会自动降到最接近的档位。
     */
    /**
     * 应用音质 → 音源（洛雪）音质。
     *
     * ★ 取值必须跟洛雪脚本的 `qualitys` 约定一致，否则脚本直接回
     *   「不支持音质 xxx」，聚合音源的全部后端都会失败、回退网易云：
     *
     *     "128k" / "320k"          — 有损档
     *     "flac"                   — 无损 16bit
     *     "flac24bit"              — 24bit 无损 / Hi-Res（**不是 "24bit"，也不是 "hires"**）
     *
     *   实测日志（墨澜聚合音源）：传 "24bit" → 落月v2/v3、云记QQ 全部报
     *   「不支持音质 24bit」，7 个后端无一可用。
     */
    fun songLevelToSourceQuality(level: SongLevel): String = when (level) {
        SongLevel.STANDARD -> "128k"
        SongLevel.HIGHER -> "192k"
        SongLevel.EXHIGH -> "320k"
        SongLevel.LOSSLESS -> "flac"
        SongLevel.HIRES -> "flac24bit"
    }

    fun apply(enabled: Boolean, sourceId: String?, quality: String) {
        val changed = this.enabled != enabled || this.activeId != sourceId || this.qualityValue != quality
        this.enabled = enabled
        this.activeId = sourceId?.takeIf { it.isNotBlank() }
        this.qualityValue = quality
        // 设置变化后允许重新尝试音源
        if (changed) SourceFallback.clear()
    }

    suspend fun refresh(context: Context) {
        val prefs = context.dataStore.data.first()
        apply(
            enabled = prefs[sourcePlaybackEnabledKey] ?: false,
            sourceId = prefs[activeSourceIdKey],
            quality = prefs[sourceQualityKey] ?: AUTO
        )
    }
}
