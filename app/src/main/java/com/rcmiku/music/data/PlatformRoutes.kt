package com.rcmiku.music.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.rcmiku.music.constants.platformRoutesKey
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.flow.first

/**
 * 平台路由表。
 *
 * 把「哪个平台用哪个音源」从全局单点设置，升级成按平台配置的优先级链：
 *
 * ```
 * wy  → [星海, 墨澜, 全豆要]     首个是首选，后面依次备用
 * tx  → [全豆要, 星海]
 * kw  → [墨澜]
 * ```
 *
 * 解析一首歌时，先看它属于哪个平台，再沿这条链逐个尝试音源，
 * 第一个给出可用地址的就赢。全部失败才回退网易云官方接口。
 *
 * 存储格式（够用且好调试）：
 * ```
 * wy:src1,src2,src3|tx:srcA,srcB
 * ```
 */
object PlatformRoutes {

    /** 平台 key → 音源 id 优先链 */
    @Volatile
    private var routes: Map<String, List<String>> = emptyMap()

    /** 当前内存中的路由表（只读）。 */
    fun current(): Map<String, List<String>> = routes

    /** 某个平台的音源优先链；没配置时返回空。 */
    fun chainFor(platform: String): List<String> = routes[platform.lowercase()].orEmpty()

    /** 从 DataStore 载入（应用启动 / 设置变更后调用）。 */
    suspend fun refresh(context: Context) {
        val raw = context.dataStore.data.first()[platformRoutesKey].orEmpty()
        routes = decode(raw)
    }

    /** 写入并持久化。 */
    suspend fun save(context: Context, table: Map<String, List<String>>) {
        routes = table
        val encoded = encode(table)
        context.dataStore.edit { prefs ->
            prefs[platformRoutesKey] = encoded
        }
    }

    /** `wy:a,b|tx:c` → Map */
    fun decode(raw: String): Map<String, List<String>> =
        raw.split('|').mapNotNull { seg ->
            val idx = seg.indexOf(':')
            if (idx <= 0) return@mapNotNull null
            val platform = seg.substring(0, idx).trim().lowercase()
            val ids = seg.substring(idx + 1).split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (platform.isBlank() || ids.isEmpty()) null else platform to ids
        }.toMap()

    /** Map → `wy:a,b|tx:c` */
    fun encode(table: Map<String, List<String>>): String =
        table.entries
            .filter { it.value.isNotEmpty() }
            .joinToString("|") { (platform, ids) ->
                "$platform:${ids.joinToString(",")}"
            }

    /**
     * 常见平台的中文名（UI 展示用）。
     *
     * 只列洛雪脚本里实际会出现的 key；未知的直接显示大写 key。
     */
    fun platformLabel(key: String): String = when (key.lowercase()) {
        "wy" -> "网易云音乐"
        "tx" -> "QQ音乐"
        "kw" -> "酷我音乐"
        "kg" -> "酷狗音乐"
        "mg" -> "咪咕音乐"
        "qs" -> "汽水VIP"
        "sd" -> "Suno"
        "joox" -> "JOOX"
        "local" -> "本地"
        else -> key.uppercase()
    }

    /** UI 里按这个顺序展示平台 */
    val KNOWN_PLATFORMS = listOf("tx", "wy", "kw", "kg", "mg", "qs")
}
