package com.rcmiku.ncmapi.api.home

import com.rcmiku.ncmapi.model.Artist
import com.rcmiku.ncmapi.model.Song
import com.rcmiku.ncmapi.model.SongAlbum
import com.rcmiku.ncmapi.utils.HttpManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * 首页板块数据（GET/POST `/weapi/homepage/block/page`）。
 *
 * 这个接口是网易云首页的「板块聚合」，标题由服务端下发，所以是**动态的**：
 * - `HOMEPAGE_BLOCK_STYLE_RCMD` → 「猜你喜欢的「欧美」好歌」/「专属你的「放松」精选」这类会变
 * - `HOMEPAGE_BLOCK_MGC_PLAYLIST` → 「网易云音乐的雷达歌单」（私人雷达/乐迷雷达/新歌雷达…）
 *
 * 这里的响应结构嵌套很深且字段不固定，用 JsonElement 动态解析，只取需要的字段。
 */
data class HomeBlock(
    val code: String,
    val title: String,
    val songs: List<Song> = emptyList(),
    val playlists: List<HomePlaylist> = emptyList(),
)

data class HomePlaylist(
    val id: Long,
    val rawName: String,
    val coverUrl: String? = null,
) {
    /** 网易云这类卡片名形如「找自己和更多好听的|华语私人雷达」，竖线后面才是真正的雷达名 */
    val title: String get() = rawName.substringAfterLast('|').trim().ifBlank { rawName }
    val subtitle: String?
        get() = rawName.substringBeforeLast('|', "")
            .trim()
            .takeIf { it.isNotBlank() && it != rawName }
}

object HomePageApi {

    private const val BLOCK_STYLE = "HOMEPAGE_BLOCK_STYLE_RCMD"
    private const val BLOCK_RADAR = "HOMEPAGE_BLOCK_MGC_PLAYLIST"
    const val BLOCK_RECOMMEND_PLAYLIST = "HOMEPAGE_BLOCK_PLAYLIST_RCMD"

    suspend fun blocks(): Result<List<HomeBlock>> = runCatching {
        val body = HttpManager.request(
            url = "/weapi/homepage/block/page",
            data = mapOf(
                "refresh" to "true",
                "cursor" to "",
                "offset" to "0",
                "limit" to "16",
                "order" to "true"
            ),
            crypto = HttpManager.CryptoType.WEAPI
        )
        val root = Json.parseToJsonElement(body).jsonObject
        val array = root["data"]?.jsonObject?.get("blocks")?.let { runCatching { it.jsonArray }.getOrNull() }
            ?: JsonArray(emptyList())
        array.mapNotNull { parseBlock(runCatching { it.jsonObject }.getOrNull() ?: return@mapNotNull null) }
    }

    /** 便捷方法：风格推荐板块（动态标题 + 歌曲） */
    suspend fun styleBlock(): HomeBlock? = blocks().getOrNull()?.firstOrNull { it.code == BLOCK_STYLE }

    /** 便捷方法：雷达歌单板块 */
    suspend fun radarBlock(): HomeBlock? = blocks().getOrNull()?.firstOrNull { it.code == BLOCK_RADAR }

    private fun parseBlock(block: JsonObject): HomeBlock? {
        val code = block.str("blockCode") ?: return null
        val title = block["uiElement"]?.jsonObject?.get("subTitle")?.jsonObject?.str("title").orEmpty()
        val songs = mutableListOf<Song>()
        val playlists = mutableListOf<HomePlaylist>()
        block["creatives"]?.let { runCatching { it.jsonArray }.getOrNull() }?.forEach { creative ->
            val resources = runCatching { creative.jsonObject["resources"]?.jsonArray }.getOrNull() ?: return@forEach
            resources.forEach { resource ->
                val res = runCatching { resource.jsonObject }.getOrNull() ?: return@forEach
                when (res.str("resourceType")) {
                    "song" -> parseSong(res)?.let(songs::add)
                    "list" -> parsePlaylist(res)?.let(playlists::add)
                }
            }
        }
        return HomeBlock(code, title, songs, playlists)
    }

    private fun parseSong(res: JsonObject): Song? {
        val id = res["resourceId"]?.jsonPrimitive?.longOrNull ?: return null
        val ui = res["uiElement"]?.jsonObject
        val ext = res["resourceExtInfo"]?.jsonObject
        // 首页板块里的 song / songData 两套字段名都兼容
        val raw = ext?.get("song")?.jsonObject ?: ext?.get("songData")?.jsonObject
        val name = ui?.get("mainTitle")?.jsonObject?.str("title")
            ?: raw?.str("name").orEmpty()
        val cover = ui?.get("image")?.jsonObject?.str("imageUrl")
            ?: raw?.get("al")?.jsonObject?.str("picUrl")
            ?: raw?.get("album")?.jsonObject?.str("picUrl")
        val artists = (raw?.get("ar") ?: raw?.get("artists"))?.let { runCatching { it.jsonArray }.getOrNull() }
            ?.mapNotNull { artist ->
                val o = runCatching { artist.jsonObject }.getOrNull() ?: return@mapNotNull null
                Artist(
                    id = o["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                    name = o.str("name").orEmpty()
                )
            }.orEmpty()
        val albumName = (raw?.get("al") ?: raw?.get("album"))?.jsonObject?.str("name").orEmpty()
        val duration = raw?.get("dt")?.jsonPrimitive?.longOrNull ?: 0L
        if (name.isBlank()) return null
        return Song(
            id = id,
            name = name,
            ar = artists,
            al = SongAlbum(name = albumName, picUrl = cover.orEmpty()),
            dt = duration
        )
    }

    private fun parsePlaylist(res: JsonObject): HomePlaylist? {
        val id = res["resourceId"]?.jsonPrimitive?.longOrNull ?: return null
        val ui = res["uiElement"]?.jsonObject
        val name = ui?.get("mainTitle")?.jsonObject?.str("title").orEmpty()
        if (name.isBlank()) return null
        val cover = ui?.get("image")?.jsonObject?.str("imageUrl")
        return HomePlaylist(id = id, rawName = name, coverUrl = cover)
    }

    private fun JsonObject.str(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()
}
