package com.rcmiku.music.ui.components

import androidx.annotation.StringRes
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.rcmiku.music.R
import com.rcmiku.music.ui.components.miuix.MiuixTopBar
import com.rcmiku.music.ui.navigation.Screen
import com.rcmiku.music.ui.theme.LocalIsMiuix
import androidx.navigation.NavHostController

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopBar(navController: NavHostController, @StringRes titleRes: Int) {
    val actions: @Composable RowScope.() -> Unit = {
        IconButton(onClick = { navController.navigate(Screen.Search.route) }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = stringResource(R.string.search)
            )
        }
        IconButton(onClick = { navController.navigate(Screen.Settings.route) }, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = stringResource(R.string.settings)
            )
        }
    }

    if (LocalIsMiuix.current) {
        // MIUIX(HyperOS)：30sp 粗体大标题左对齐，直接坐在页面背景上（不抬升 AppBar）。
        // 所有 Tab 页都用这个 TopBar，改这里＝所有 Tab 页的顶栏都是 HyperOS 形态。
        MiuixTopBar(
            title = stringResource(titleRes),
            actions = actions
        )
    } else {
        TopAppBar(
            title = { Text(stringResource(titleRes)) },
            actions = actions
        )
    }
}
