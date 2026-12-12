package com.rcmiku.music.ui.screen

import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.rcmiku.music.R
import com.rcmiku.music.constants.ncmCookieKey
import com.rcmiku.music.ui.components.Dialog
import com.rcmiku.music.ui.components.LibraryListButton
import com.rcmiku.music.ui.components.NavigationTitle
import com.rcmiku.music.constants.miuixDp
import com.rcmiku.music.ui.components.miuix.MiuixTileColors
import com.rcmiku.music.ui.components.TopBar
import com.rcmiku.music.ui.theme.LocalIsMiuix
import com.rcmiku.music.ui.icons.AudioLines
import com.rcmiku.music.ui.icons.Album
import com.rcmiku.music.ui.icons.Cloud
import com.rcmiku.music.ui.icons.Favorite
import com.rcmiku.music.ui.icons.Leaderboard
import com.rcmiku.music.ui.icons.LibraryMusic
import com.rcmiku.music.ui.icons.Logout
import com.rcmiku.music.ui.icons.Star
import com.rcmiku.music.ui.icons.VipFill
import com.rcmiku.music.ui.navigation.CloudSongNav
import com.rcmiku.music.ui.icons.Comment
import com.rcmiku.music.ui.icons.Down
import com.rcmiku.music.ui.navigation.DownloadsNav
import com.rcmiku.music.ui.navigation.PlaylistNav
import com.rcmiku.music.ui.navigation.RecordNav
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.ui.navigation.UserPlayListNav
import com.rcmiku.music.utils.rememberPreference
import com.rcmiku.music.viewModel.LibraryScreenViewModel
import com.rcmiku.ncmapi.api.account.UserPlaylistType

@Composable
fun LibraryScreen(
    navController: NavHostController,
    libraryScreenViewModel: LibraryScreenViewModel = hiltViewModel()
) {

    var ncmCookie by rememberPreference(ncmCookieKey, "")
    val userInfoBatchState by libraryScreenViewModel.userInfo.collectAsState()
    val favoriteSongState by libraryScreenViewModel.favoriteSong.collectAsState()
    var logout by rememberSaveable { mutableStateOf(false) }
    val isMiuix = LocalIsMiuix.current

    LaunchedEffect(ncmCookie) {
        if (ncmCookie.isNotEmpty()) {
            libraryScreenViewModel.fetchUserInfo()
        }
    }

    Scaffold(
        // 关键：不消费系统栏 inset，页面才能 edge-to-edge 铺到屏幕底部
        contentWindowInsets = WindowInsets(0),
        topBar = {
        TopBar(navController = navController, titleRes = R.string.library)
    }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            userInfoBatchState?.let {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = miuixDp(12.dp, 16.dp)),
                    // HyperOS：资料卡圆角更大（20dp），底色用纯白/深灰卡片色
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(
                        if (isMiuix) 20.dp else 12.dp
                    ),
                    colors = CardDefaults.cardColors()
                        .copy(
                            containerColor = if (isMiuix) MaterialTheme.colorScheme.surface
                            else MaterialTheme.colorScheme.surfaceContainer
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .padding(miuixDp(12.dp, 16.dp))
                            .height(64.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(miuixDp(64.dp, 56.dp)),
                            contentAlignment = Alignment.BottomEnd
                        ) {
                            AsyncImage(
                                model = it.profile?.avatarUrl,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(miuixDp(64.dp, 56.dp))
                                    .clip(CircleShape)
                            )
                            if ((it.profile?.vipType ?: 0) != 0)
                                Icon(
                                    imageVector = VipFill,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(24.dp)
                                )
                        }
                        Spacer(modifier = Modifier.width(12.dp))

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.SpaceAround
                        ) {
                            Text(
                                text = it.profile?.nickname ?: it.account.userName.orEmpty(),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                // HyperOS：昵称用正文色，不用主题色
                                color = if (isMiuix) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.primary
                            )
                            Badge(
                                content = {
                                    Text(
                                        text = stringResource(
                                            R.string.level,
                                            it.level?.data?.level ?: 0
                                        ),
                                        fontSize = 10.sp,
                                        fontStyle = FontStyle.Italic
                                    )
                                }
                            )
                        }

                        IconButton(onClick = {
                            logout = true
                        },
                            modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)
                        ) {
                            Icon(
                                imageVector = Logout,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
            }


            NavigationTitle(
                title = stringResource(R.string.mine),
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.padding(horizontal = miuixDp(12.dp, 16.dp)),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    bottom = com.rcmiku.music.ui.components.LocalFloatingNavContentPadding.current
                ),
                // HyperOS 的网格间距比 M3 略大，卡片之间更透气
                verticalArrangement = Arrangement.spacedBy(miuixDp(8.dp, 10.dp)),
                horizontalArrangement = Arrangement.spacedBy(miuixDp(8.dp, 10.dp))
            ) {
                item {
                    LibraryListButton(
                        title = stringResource(R.string.favorite_music),
                        icon = Favorite,
                        iconTint = if (isMiuix) MiuixTileColors.Red else MaterialTheme.colorScheme.primary,
                        onClick = {
                            favoriteSongState?.data?.id?.let {
                                navController.navigate(PlaylistNav(playlistId = it, noCache = true))
                            }
                        })
                }
                item {
                    LibraryListButton(
                        title = stringResource(R.string.favorite_album),
                        icon = Album,
                        iconTint = if (isMiuix) MiuixTileColors.Orange else MaterialTheme.colorScheme.primary,
                        onClick = {
                            favoriteSongState?.data?.id?.let {
                                navController.navigate(Screen.AlbumSublist.route)
                            }
                        })
                }
                item {
                    LibraryListButton(
                        title = stringResource(R.string.create_playlist),
                        icon = Icons.AutoMirrored.Outlined.List,
                        iconTint = if (isMiuix) MiuixTileColors.Blue else MaterialTheme.colorScheme.primary,
                        onClick = {
                            userInfoBatchState?.profile?.userId?.let {
                                navController.navigate(
                                    UserPlayListNav(
                                        userId = it,
                                        type = UserPlaylistType.CREATE.type
                                    )
                                )
                            }
                        })
                }
                item {
                    LibraryListButton(
                        title = stringResource(R.string.collect_playlist),
                        icon = Star,
                        iconTint = if (isMiuix) MiuixTileColors.Yellow else MaterialTheme.colorScheme.primary,
                        onClick = {
                            userInfoBatchState?.profile?.userId?.let {
                                navController.navigate(
                                    UserPlayListNav(
                                        userId = it,
                                        type = UserPlaylistType.COLLECT.type
                                    )
                                )
                            }
                        })
                }
                item {
                    LibraryListButton(
                        title = stringResource(R.string.record),
                        icon = Leaderboard,
                        iconTint = if (isMiuix) MiuixTileColors.Green else MaterialTheme.colorScheme.primary,
                        onClick = {
                            userInfoBatchState?.profile?.userId?.let {
                                navController.navigate(RecordNav(uid = it))
                            }
                        })
                }
                item {
                    LibraryListButton(
                        title = stringResource(R.string.cloud_music),
                        icon = Cloud,
                        iconTint = if (isMiuix) MiuixTileColors.Indigo else MaterialTheme.colorScheme.primary,
                        onClick = {
                            userInfoBatchState?.profile?.userId?.let {
                                navController.navigate(CloudSongNav(uid = it))
                            }
                        })
                }
                item {
                    LibraryListButton(
                        title = "我的下载",
                        icon = Down,
                        iconTint = if (isMiuix) MiuixTileColors.Teal else MaterialTheme.colorScheme.primary,
                        onClick = { navController.navigate(DownloadsNav) })
                }
                item {
                    LibraryListButton(
                        title = "私信",
                        icon = com.rcmiku.music.ui.icons.Comment,
                        iconTint = if (isMiuix) MiuixTileColors.Blue
                        else MaterialTheme.colorScheme.primary,
                        onClick = {
                            navController.navigate(
                                com.rcmiku.music.ui.navigation.Screen.ChatList.route
                            )
                        })
                }
                item {
                    LibraryListButton(
                        title = "一起听",
                        icon = AudioLines,
                        iconTint = if (isMiuix) MiuixTileColors.Pink
                        else MaterialTheme.colorScheme.primary,
                        onClick = {
                            navController.navigate(
                                com.rcmiku.music.ui.navigation.Screen.Together.route
                            )
                        })
                }
                item {
                    LibraryListButton(
                        title = stringResource(R.string.music_sources),
                        icon = LibraryMusic,
                        iconTint = if (isMiuix) MiuixTileColors.Purple else MaterialTheme.colorScheme.primary,
                        onClick = { navController.navigate(Screen.MusicSources.route) })
                }
            }
        }
    }
    if (logout) {
        Dialog(
            onConfirmation = {
                ncmCookie = ""
                logout = false
            },
            onDismissRequest = {
                logout = false
            },
            dialogTitle = stringResource(R.string.logout),
        )
    }
}

