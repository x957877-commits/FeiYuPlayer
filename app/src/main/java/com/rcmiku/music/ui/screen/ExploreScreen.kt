package com.rcmiku.music.ui.screen

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import com.rcmiku.music.LocalPlayerController
import com.rcmiku.music.extensions.setPlaylist
import com.rcmiku.music.extensions.playMediaAtId
import com.rcmiku.music.ui.icons.AudioLines
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.R
import com.rcmiku.music.constants.miuixDp
import com.rcmiku.music.constants.ThumbnailCornerRadius
import com.rcmiku.music.ui.components.NavigationTitle
import com.rcmiku.music.ui.components.TopBar
import com.rcmiku.music.ui.components.TopListButton
import com.rcmiku.music.ui.components.TopListHeight
import com.rcmiku.music.ui.navigation.AlbumNav
import com.rcmiku.music.ui.navigation.PlaylistNav
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.viewModel.ExploreScreenViewModel

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ExploreScreen(
    navController: NavHostController,
    exploreScreenViewModel: ExploreScreenViewModel = hiltViewModel(),
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope
) {

    val topListState by exploreScreenViewModel.topList.collectAsState()
    val gridState = rememberLazyGridState()

    // ★ 之前 fmMessage 只在 ViewModel 里赋值、UI 从未读取 ——
    //   所以点击失败（最常见是未登录）时用户完全看不到提示，表现就是「点了没用」。
    val fmMessage by exploreScreenViewModel.fmMessage.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(fmMessage) {
        fmMessage?.let {
            snackbarHostState.showSnackbar(it)
            exploreScreenViewModel.consumeFmMessage()
        }
    }

    Scaffold(
        // 关键：不消费系统栏 inset，页面才能 edge-to-edge 铺到屏幕底部
        snackbarHost = {
            com.rcmiku.music.ui.components.FloatingSafeSnackbarHost(snackbarHostState)
        },
        contentWindowInsets = WindowInsets(0),
        topBar = {
        TopBar(navController = navController, titleRes = R.string.explore)
    }) { padding ->
        // 私人 FM 播放需要控制器；与其他页面保持同一种获取方式
        val mediaController = LocalPlayerController.current.controller
        // 注意：collectAsState 必须提到 LazyColumn 之外。
        // 在 item {} 里读 StateFlow 会让「读状态」发生在非 Composable 作用域，
        // 编译器会直接报 @Composable invocations can only happen...
        val fmLoading by exploreScreenViewModel.fmLoading.collectAsState()
        LazyColumn(
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() +
                    com.rcmiku.music.ui.components.LocalFloatingNavContentPadding.current
            )
        ) {
            item {
                topListState?.onSuccess {

                    NavigationTitle(
                        title = stringResource(R.string.top_list),
                        modifier = Modifier.animateItem(),
                        onClick = {
                            navController.navigate(Screen.TopList.route)
                        }
                    )

                    LazyHorizontalGrid(
                        rows = GridCells.Fixed(4),
                        contentPadding = PaddingValues(miuixDp(6.dp, 8.dp)),
                        state = gridState,
                        flingBehavior = rememberSnapFlingBehavior(
                            gridState,
                            snapPosition = SnapPosition.Start
                        ),
                        modifier = Modifier
                            .height((TopListHeight + 12.dp) * 4 + 12.dp)
                            .animateItem()
                    ) {
                        items(it.list, key = { t -> t.id }) { topList ->
                            TopListButton(
                                title = topList.name, onClick = {
                                    navController.navigate(
                                        PlaylistNav(
                                            playlistId = topList.id,
                                            limit = topList.trackCount
                                        )
                                    )
                                }, modifier = Modifier
                                    .padding(6.dp)
                                    .width(180.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}