package com.rcmiku.music.ui.components

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.ui.graphics.vector.ImageVector
import com.rcmiku.music.R
import com.rcmiku.music.ui.icons.AudioLines
import com.rcmiku.music.ui.icons.ExploreMusic
import com.rcmiku.music.ui.icons.LibraryMusic
import com.rcmiku.music.ui.navigation.Screen

sealed class BottomBarTab(@StringRes val titleRes: Int, val icon: ImageVector, val route: String) {
    data object Home : BottomBarTab(
        titleRes = R.string.home,
        icon = Icons.Outlined.Home,
        route = Screen.Home.route
    )

    data object Explore : BottomBarTab(
        titleRes = R.string.explore,
        icon = ExploreMusic,
        route = Screen.Explore.route
    )

    /** 私人 FM：打开即听的入口，放底栏比藏在探索页里更好用。 */
    data object Fm : BottomBarTab(
        titleRes = R.string.fm_title,
        icon = AudioLines,
        route = Screen.Fm.route
    )

    data object Library : BottomBarTab(
        titleRes = R.string.personal_center,
        icon = LibraryMusic,
        route = Screen.Library.route
    )

    data object Search : BottomBarTab(
        titleRes = R.string.search,
        icon = Icons.Default.Search,
        route = Screen.Search.route
    )
}

val tabs = listOf(
    BottomBarTab.Home,
    BottomBarTab.Fm,
    BottomBarTab.Explore,
    // 搜索移到原来「媒体库」的位置
    BottomBarTab.Search,
    // 「媒体库」移到最后一格，并改名为「个人中心」
    BottomBarTab.Library,
)