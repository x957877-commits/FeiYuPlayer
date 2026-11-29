package com.rcmiku.music.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.rcmiku.music.utils.dataStore
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 设置备份与恢复。
 *
 * 把 DataStore 里的偏好导出成 JSON，或从 JSON 还原。
 * 换设备 / 重装后能一次性恢复所有个性化设置，省得逐项重调。
 *
 * 设计取舍：
 *  - **只备份偏好，不备份登录态与音源脚本**。
 *    Cookie 泄漏有安全风险；音源脚本体积大且有自己的导入渠道。
 *    这里显式列在白名单里的才导出。
 *  - 导出格式带 `version` 字段，将来加字段时能做兼容判断。
 */
object SettingsBackup {

    private const val TAG = "SettingsBackup"
    private const val FORMAT_VERSION = 1

    /**
     * 可备份的偏好白名单。
     *
     * 刻意跳过：
     *  - ncmCookie / userId（登录凭据，跨设备恢复有安全与合规风险）
     *  - 音源相关（脚本另有一套安装流程）
     *  - 一次性状态（免责声明已读、首次引导已看等）
     */
    private val BACKUP_KEYS: List<Pair<String, String>> = listOf(
        // 播放
        "audioQuality" to "string",
        "autoSkipNextOnError" to "boolean",
        "playerStyle" to "string",
        "progressTrackStyle" to "string",
        "progressThumbStyle" to "string",
        "progressThumbSpin" to "boolean",
        "lyricFont" to "string",
        "lyricBlurEnabled" to "boolean",
        "equalizerEnabled" to "boolean",
        "equalizerPreset" to "string",
        "equalizerBandGains" to "string",
        // 外观
        "themeColor" to "string",
        "monetColorEnabled" to "boolean",
        "appAppearance" to "string",
        "bottomBarStyle" to "string",
        "frostedBottomBar" to "boolean",
        // 布局
        "tabletLayout" to "string",
        "tvLayout" to "string",
        // 下载
        "downloadSkipExisting" to "boolean",
        "downloadEmbedCover" to "boolean",
        "downloadEmbedLyric" to "boolean",
        "downloadSaveLrcFile" to "boolean",
        "broadcastLyric" to "boolean",
        // 音源（只备份开关与音质偏好，不含脚本本体）
        "sourcePlaybackEnabled" to "boolean",
        "sourceQuality" to "string",
        "showSourcePlayRecord" to "boolean",
        // 其它
        "use40DpIcon" to "boolean",
    )

    /** 导出结果为 JSON 字符串。 */
    suspend fun export(context: Context): String = withContext(Dispatchers.IO) {
        val prefs = context.dataStore.data.first()
        val root = JSONObject().apply {
            put("version", FORMAT_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("app", "肥鱼音乐")
        }
        val values = JSONObject()
        for ((key, type) in BACKUP_KEYS) {
            when (type) {
                "boolean" -> prefs[booleanPreferencesKey(key)]?.let { values.put(key, it) }
                "int" -> prefs[intPreferencesKey(key)]?.let { values.put(key, it) }
                "long" -> prefs[longPreferencesKey(key)]?.let { values.put(key, it) }
                "string" -> prefs[stringPreferencesKey(key)]?.let { values.put(key, it) }
            }
        }
        root.put("values", values)
        root.toString(2)
    }

    /** 导出到用户选的 Uri。 */
    suspend fun exportTo(context: Context, uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val json = export(context)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: error("无法写入目标文件")
            BACKUP_KEYS.size
        }.onFailure { Log.w(TAG, "导出失败", it) }
    }

    /**
     * 从 JSON 恢复。
     *
     * @return 成功写入的项数
     */
    suspend fun import(context: Context, json: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject(json)
            val version = root.optInt("version", 0)
            require(version in 1..FORMAT_VERSION) {
                "备份文件版本不支持（$version），当前 App 支持 1~$FORMAT_VERSION"
            }
            val values = root.optJSONObject("values") ?: error("备份文件缺少 values 字段")

            var count = 0
            context.dataStore.edit { prefs ->
                for ((key, type) in BACKUP_KEYS) {
                    if (!values.has(key)) continue
                    when (type) {
                        "boolean" -> {
                            prefs[booleanPreferencesKey(key)] = values.getBoolean(key)
                            count++
                        }
                        "int" -> {
                            prefs[intPreferencesKey(key)] = values.getInt(key)
                            count++
                        }
                        "long" -> {
                            prefs[longPreferencesKey(key)] = values.getLong(key)
                            count++
                        }
                        "string" -> {
                            prefs[stringPreferencesKey(key)] = values.getString(key)
                            count++
                        }
                    }
                }
            }
            count
        }.onFailure { Log.w(TAG, "导入失败", it) }
    }

    /** 从 Uri 读取并恢复。 */
    suspend fun importFrom(context: Context, uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val json = context.contentResolver.openInputStream(uri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            } ?: error("无法读取备份文件")
            import(context, json).getOrThrow()
        }.onFailure { Log.w(TAG, "从文件导入失败", it) }
    }
}
