package com.rcmiku.music.playback

import android.media.audiofx.Equalizer
import android.util.Log
import com.rcmiku.music.constants.equalizerBandGainsKey
import com.rcmiku.music.constants.equalizerEnabledKey
import com.rcmiku.music.constants.equalizerPresetKey
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 系统均衡器封装（`android.media.audiofx.Equalizer`）。
 *
 * 绑定到 ExoPlayer 的 audioSessionId，完全离线生效，不依赖任何音源。
 *
 * 设计要点：
 *  - 频段不硬编码数量：`Equalizer` 的段数与频点是设备决定的（常见 5 段，
 *    也有 3 / 10 段）。这里只做「把用户期望的 5 段映射到设备实际段数」。
 *  - 所有 setter 都包了 try/catch：部分设备在 sessionId 失效后会抛
 *    `IllegalStateException`，不能让均衡器把播放搞崩。
 *  - 只在实际播放时才 enable，避免空会话占用音频效果槽。
 */
object AudioEqualizer {

    private const val TAG = "AudioEqualizer"

    /** 用户可调的目标频段（Hz）。设备段数不同时按就近原则映射。 */
    val TARGET_BANDS_HZ = listOf(60, 230, 910, 3600, 14000)

    /** 预置方案：id → (显示名, 5 段增益 dB) */
    data class Preset(val id: String, val label: String, val gains: List<Short>)

    val PRESETS = listOf(
        Preset("flat", "平坦", listOf(0, 0, 0, 0, 0)),
        Preset("bass", "重低音", listOf(600, 400, 100, 0, -100)),
        Preset("vocal", "人声", listOf(-200, 0, 400, 500, 200)),
        Preset("rock", "摇滚", listOf(500, 200, -100, 300, 500)),
        Preset("pop", "流行", listOf(-100, 200, 400, 200, -100)),
        Preset("classical", "古典", listOf(400, 100, -100, 200, 400)),
    )

    private var equalizer: Equalizer? = null
    private var currentSessionId: Int = 0
    private var enabled: Boolean = false
    private var currentGains: List<Short> = List(TARGET_BANDS_HZ.size) { 0 }

    /** 设备实际支持的段数（未初始化时为 0）。 */
    val deviceBandCount: Int
        get() = runCatching { equalizer?.numberOfBands?.toInt() ?: 0 }.getOrDefault(0)

    /**
     * 绑定到指定音频会话。
     *
     * 播放器重建（切歌不重建，但暂停恢复/换设备可能重建）时会换 sessionId，
     * 必须重新 attach，否则均衡器对新的会话无效。
     */
    fun attach(sessionId: Int) {
        if (sessionId == 0 || sessionId == currentSessionId) return
        release()
        currentSessionId = sessionId
        runCatching {
            equalizer = Equalizer(0, sessionId).apply {
                this.enabled = false
            }
            applyToDevice()
            Log.i(TAG, "均衡器已绑定 sessionId=$sessionId 段数=$deviceBandCount")
        }.onFailure {
            Log.w(TAG, "均衡器绑定失败 sessionId=$sessionId: ${it.message}")
            equalizer = null
        }
    }

    /** 从 DataStore 读取设置并应用（应用启动 / 播放器重建时调用）。 */
    fun loadAndApply(scope: CoroutineScope, context: android.content.Context) {
        scope.launch {
            val prefs = context.dataStore.data.first()
            enabled = prefs[equalizerEnabledKey] ?: false
            val presetId = prefs[equalizerPresetKey] ?: "flat"
            val gainsStr = prefs[equalizerBandGainsKey].orEmpty()
            currentGains = if (presetId == "custom" && gainsStr.isNotBlank()) {
                gainsStr.split(',').mapNotNull { it.trim().toShortOrNull() }
                    .takeIf { it.size == TARGET_BANDS_HZ.size }
                    ?: List(TARGET_BANDS_HZ.size) { 0 }
            } else {
                PRESETS.firstOrNull { it.id == presetId }?.gains
                    ?: List(TARGET_BANDS_HZ.size) { 0 }
            }
            withContext(Dispatchers.Main) { applyToDevice() }
        }
    }

    /** 开关。 */
    fun setEnabled(on: Boolean) {
        enabled = on
        applyToDevice()
    }

    /** 切换预置方案。 */
    fun applyPreset(preset: Preset) {
        currentGains = preset.gains
        applyToDevice()
    }

    /** 手动设置各段增益（dB）。 */
    fun setGains(gains: List<Short>) {
        currentGains = gains.take(TARGET_BANDS_HZ.size)
        applyToDevice()
    }

    /** 当前各段增益的拷贝。 */
    fun gains(): List<Short> = currentGains

    /** 把当前设置写进系统均衡器。 */
    private fun applyToDevice() {
        val eq = equalizer ?: return
        runCatching {
            eq.enabled = false
            val deviceBands = eq.numberOfBands.toInt()
            if (deviceBands <= 0) return
            val range = eq.bandLevelRange // [min, max]，通常是 [-1500, 1500]（毫贝）
            for (i in 0 until deviceBands) {
                // 设备段数可能不是 5：按频率就近找到目标段的增益
                val bandFreq = runCatching { eq.getCenterFreq(i.toShort()) / 1000 }.getOrDefault(0)
                val targetIndex = TARGET_BANDS_HZ
                    .mapIndexed { idx, hz -> idx to kotlin.math.abs(hz - bandFreq) }
                    .minByOrNull { it.second }?.first ?: 0
                val gainDb = currentGains.getOrElse(targetIndex) { 0 }
                // 用户调的是 dB（-15~15），设备要的是毫贝（-1500~1500）
                val millibel = (gainDb * 100).coerceIn(range[0].toInt(), range[1].toInt())
                eq.setBandLevel(i.toShort(), millibel.toShort())
            }
            eq.enabled = enabled
        }.onFailure {
            Log.w(TAG, "应用均衡器设置失败: ${it.message}")
        }
    }

    /** 释放系统资源。 */
    fun release() {
        runCatching {
            equalizer?.enabled = false
            equalizer?.release()
        }
        equalizer = null
        currentSessionId = 0
    }
}
