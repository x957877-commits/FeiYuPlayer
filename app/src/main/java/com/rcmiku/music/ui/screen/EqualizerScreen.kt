package com.rcmiku.music.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.rcmiku.music.constants.equalizerBandGainsKey
import com.rcmiku.music.constants.equalizerEnabledKey
import com.rcmiku.music.constants.equalizerPresetKey
import com.rcmiku.music.playback.AudioEqualizer
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import com.rcmiku.music.utils.rememberPreference

/**
 * 均衡器设置页。
 *
 * 提供预置方案 + 自定义 5 段调节。所有处理离线完成
 * （`android.media.audiofx.Equalizer`），不依赖音源。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerScreen(navController: NavHostController) {
    var enabled by rememberPreference(equalizerEnabledKey, false)
    var presetName by rememberPreference(equalizerPresetKey, "flat")
    var gainsStr by rememberPreference(equalizerBandGainsKey, "")

    // 当前增益（dB，-15~15）。preset != custom 时跟随预置方案。
    val currentGains: List<Float> = remember(presetName, gainsStr) {
        if (presetName == "custom" && gainsStr.isNotBlank()) {
            gainsStr.split(',').mapNotNull { it.trim().toShortOrNull() }
                .takeIf { it.size == AudioEqualizer.TARGET_BANDS_HZ.size }
                ?.map { (it / 100f) }
                ?: List(AudioEqualizer.TARGET_BANDS_HZ.size) { 0f }
        } else {
            AudioEqualizer.PRESETS.firstOrNull { it.id == presetName }?.gains
                ?.map { (it / 100f) }
                ?: List(AudioEqualizer.TARGET_BANDS_HZ.size) { 0f }
        }
    }

    /** 把增益写回 DataStore + 应用到设备。 */
    fun commit(newGains: List<Float>, asCustom: Boolean) {
        val asShort = newGains.map { (it * 100).toInt().toShort() }
        gainsStr = asShort.joinToString(",")
        if (asCustom) presetName = "custom"
        AudioEqualizer.setGains(asShort)
        AudioEqualizer.setEnabled(enabled)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("均衡器") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                    }
                },
            )
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(8.dp))

            // ── 总开关 ──
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("启用均衡器", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "对全部歌曲生效，完全离线处理",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = {
                            enabled = it
                            AudioEqualizer.setEnabled(it)
                        }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // ── 预置方案 ──
            Text(
                "预置方案",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                Column {
                    AudioEqualizer.PRESETS.forEach { preset ->
                        val selected = presetName == preset.id
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else androidx.compose.ui.graphics.Color.Transparent
                                )
                                .tvFocusOutline(RoundedCornerShape(8.dp))
                                .clickable {
                                    presetName = preset.id
                                    gainsStr = preset.gains.joinToString(",")
                                    AudioEqualizer.applyPreset(preset)
                                    AudioEqualizer.setEnabled(enabled)
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                preset.label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                    // 自定义（只有手动拖过才会选中）
                    val isCustom = presetName == "custom"
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isCustom) MaterialTheme.colorScheme.primaryContainer
                                else androidx.compose.ui.graphics.Color.Transparent
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "自定义",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isCustom) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // ── 5 段调节 ──
            Text(
                "频段调节",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                Column(Modifier.padding(16.dp)) {
                    AudioEqualizer.TARGET_BANDS_HZ.forEachIndexed { index, hz ->
                        val gain = currentGains.getOrElse(index) { 0f }
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    formatHz(hz),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.width(72.dp)
                                )
                                Slider(
                                    value = gain,
                                    onValueChange = { v ->
                                        val next = currentGains.toMutableList()
                                        next[index] = v
                                        commit(next, asCustom = true)
                                    },
                                    valueRange = -15f..15f,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    formatGain(gain),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(48.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        "调整任意频段会自动切换到「自定义」。设备实际段数：${AudioEqualizer.deviceBandCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!enabled) {
                        Text(
                            "均衡器当前未启用，上面的调整保存后会立即生效——请打开顶部开关。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // 让开悬浮导航胶囊 / 迷你播放条，否则滚到底会被遮住
            Spacer(
                Modifier.height(
                    32.dp + com.rcmiku.music.ui.components
                        .LocalFloatingNavContentPadding.current
                )
            )
        }
    }
}

/** 60 Hz / 230 Hz / 910 Hz / 3.6 kHz / 14 kHz */
private fun formatHz(hz: Int): String =
    if (hz >= 1000) "${hz / 1000f} kHz" else "$hz Hz"

/** +6.0 dB / -3.5 dB / 0 dB */
private fun formatGain(db: Float): String = when {
    kotlin.math.abs(db) < 0.05f -> "0 dB"
    db > 0 -> "+${"%.1f".format(db)} dB"
    else -> "${"%.1f".format(db)} dB"
}
