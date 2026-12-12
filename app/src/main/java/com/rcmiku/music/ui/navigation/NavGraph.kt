package com.rcmiku.music.ui.navigation

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import dev.chrisbanes.haze.hazeSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.rcmiku.music.constants.MiniPlayerHeight
import com.rcmiku.music.ui.screen.AboutScreen
import com.rcmiku.music.ui.screen.AlbumScreen
import com.rcmiku.music.ui.screen.AlbumSublistScreen
import com.rcmiku.music.ui.screen.ArtistScreen
import com.rcmiku.music.ui.screen.CacheScreen
import com.rcmiku.music.ui.screen.CloudSongScreen
import com.rcmiku.music.ui.screen.CommentScreen
import com.rcmiku.music.ui.screen.DownloadScreen
import com.rcmiku.music.ui.screen.ExploreScreen
import com.rcmiku.music.ui.screen.FmScreen
import com.rcmiku.music.ui.screen.ProgressBarStyleScreen
import com.rcmiku.music.ui.screen.HomeScreen
import com.rcmiku.music.ui.screen.LibraryScreen
import com.rcmiku.music.ui.screen.ListScreen
import com.rcmiku.music.ui.screen.LoginScreen
import com.rcmiku.music.ui.screen.MusicSourcesScreen
import com.rcmiku.music.ui.screen.PlaylistScreen
import com.rcmiku.music.ui.screen.ProgramRadioScreen
import com.rcmiku.music.ui.screen.RecordScreen
import com.rcmiku.music.ui.screen.SearchScreen
import com.rcmiku.music.ui.screen.SettingsScreen
import com.rcmiku.music.ui.screen.UserPlaylistScreen

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun NavGraph(
    navController: NavHostController,
    bottomPadding: Dp,
    showMiniPlayer: Boolean,
    /** 内容区修饰符 */
    modifier: Modifier = Modifier,
    /** 磨砂玻璃的模糊源状态（由 MainScreen 提供） */
    hazeState: dev.chrisbanes.haze.HazeState = androidx.compose.runtime.remember {
        dev.chrisbanes.haze.HazeState()
    },
    /** 打开全屏播放页（首页「继续播放」大卡需要） */
    onOpenPlayer: () -> Unit = {},
) {
    SharedTransitionLayout {
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            // bottomPadding 由 MainScreen 按底栏样式算好（已折算迷你条高度）：
            // - 原版底栏：底栏高度 + 系统栏 + 迷你条
            // - 悬浮胶囊：0（页面完全 edge-to-edge，底部让位交给各页面列表的 contentPadding）
            // hazeSource 挂在这里（内容根节点），底栏的 hazeEffect 才能取到模糊源
            modifier
                .hazeSource(hazeState)
                .windowInsetsPadding(WindowInsets(bottom = bottomPadding)),
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    navController = navController,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedContentScope = this@composable
                )
            }
            composable(Screen.Fm.route) { FmScreen(navController = navController) }

            // 网易云私信
            composable(Screen.Together.route) {
                com.rcmiku.music.ui.screen.TogetherScreen(navController = navController)
            }
            composable(Screen.ChatList.route) {
                com.rcmiku.music.ui.screen.ChatListScreen(navController = navController)
            }
            composable(
                route = Screen.Chat.route,
                arguments = listOf(
                    androidx.navigation.navArgument("userId") {
                        type = androidx.navigation.NavType.LongType
                        defaultValue = 0L
                    }
                )
            ) { entry ->
                com.rcmiku.music.ui.screen.ChatScreen(
                    navController = navController,
                    userId = entry.arguments?.getLong("userId") ?: 0L,
                )
            }
            composable(Screen.ProgressBarStyle.route) { ProgressBarStyleScreen(navController = navController) }
            composable(Screen.Equalizer.route) {
                com.rcmiku.music.ui.screen.EqualizerScreen(navController = navController)
            }
            composable(Screen.PlatformRoutes.route) {
                com.rcmiku.music.ui.screen.PlatformRoutesScreen(navController = navController)
            }
            composable(Screen.Explore.route) {
                ExploreScreen(
                    navController = navController,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedContentScope = this@composable
                )
            }
            composable(Screen.Library.route) {
                LibraryScreen(
                    navController = navController,
                )
            }
            composable(Screen.Settings.route) { SettingsScreen(navController = navController) }
            // 设置二级页：一级页点分类进来，只显示该分类的设置项
            composable(
                route = Screen.SettingsCategory.route,
                arguments = listOf(
                    androidx.navigation.navArgument("category") {
                        type = androidx.navigation.NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { backStackEntry ->
                SettingsScreen(
                    navController = navController,
                    onlyCategory = backStackEntry.arguments?.getString("category")
                )
            }
            composable(Screen.Login.route) { LoginScreen(navController = navController) }
            composable(Screen.Search.route) { SearchScreen(navController = navController) }
            composable(Screen.MusicSources.route) { MusicSourcesScreen(navController = navController) }
            composable(Screen.Cache.route) { CacheScreen(navController = navController) }
            composable(Screen.About.route) { AboutScreen(navController = navController) }
            composable<PlaylistNav> {
                PlaylistScreen(
                    navController = navController,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedContentScope = this@composable
                )
            }
            composable<AlbumNav> {
                AlbumScreen(
                    navController = navController,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedContentScope = this@composable
                )
            }
            composable(Screen.TopList.route) {
                ListScreen(
                    navController = navController,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedContentScope = this@composable
                )
            }
            composable(Screen.AlbumSublist.route) {
                AlbumSublistScreen(
                    navController = navController,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedContentScope = this@composable
                )
            }
            composable<UserPlayListNav> {
                UserPlaylistScreen(
                    navController = navController,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedContentScope = this@composable
                )
            }
            composable<RecordNav> {
                RecordScreen(navController = navController)
            }
            composable<CommentsNav> {
                CommentScreen(navController = navController)
            }
            composable<DownloadsNav> {
                DownloadScreen(navController = navController)
            }
            composable<CloudSongNav> {
                CloudSongScreen(navController = navController)
            }
            composable<ArtistNav> {
                ArtistScreen(navController = navController)
            }
            composable<RadioNav> {
                ProgramRadioScreen(
                    navController = navController,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedContentScope = this@composable
                )
            }
        }
    }
}