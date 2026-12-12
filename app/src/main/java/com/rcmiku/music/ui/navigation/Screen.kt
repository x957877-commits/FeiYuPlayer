package com.rcmiku.music.ui.navigation

import kotlinx.serialization.Serializable

sealed class Screen(val route: String) {
    data object Home : Screen("home")
    data object Explore : Screen("explore")
    data object Fm : Screen("fm")
    data object ProgressBarStyle : Screen("progressBarStyle")

    /** 一起听 */
    data object Together : Screen("together")

    /** 网易云私信会话列表 */
    data object ChatList : Screen("chatList")

    /** 与某个用户的聊天页 */
    data object Chat : Screen("chat/{userId}") {
        fun create(userId: Long) = "chat/$userId"
    }
    data object Equalizer : Screen("equalizer")
    data object PlatformRoutes : Screen("platformRoutes")
    data object Library : Screen("library")
    data object Settings : Screen("settings")

    /**
     * 设置二级页：只显示某一分类下的具体设置项。
     *
     * 设置项从 24 个平铺改成「一级分类 → 点进去看二级」，避免一屏塞满。
     * [category] 是分类 id（account / playback / appearance / layout / storage）。
     */
    data object SettingsCategory : Screen("settings/category/{category}") {
        fun createRoute(category: String) = "settings/category/$category"
    }
    data object TopList : Screen("topList")
    data object AlbumSublist : Screen("albumSublist")
    data object Login : Screen("login")
    data object Search : Screen("search")
    data object About : Screen("about")
    data object MusicSources : Screen("musicSources")
    data object Cache : Screen("cache")
}

@Serializable
data class PlaylistNav(val playlistId: Long, val limit: Int = 999, val noCache: Boolean = false)

@Serializable
data class RecordNav(val uid: Long)

@Serializable
data class CloudSongNav(val uid: Long)

@Serializable
data class ArtistNav(val artistId: Long)

@Serializable
data class AlbumNav(val albumId: Long)

@Serializable
data class RadioNav(val radioId: Long)

@Serializable
data class UserPlayListNav(val userId: Long, val type: String)

@Serializable
data class CommentsNav(
    val songId: Long,
    val songName: String = "",
    val artist: String = "",
    val coverUrl: String = ""
)



@Serializable
data object DownloadsNav
