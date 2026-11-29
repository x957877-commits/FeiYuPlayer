package com.rcmiku.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import androidx.compose.foundation.focusable
import com.rcmiku.music.ui.adaptive.tvFocusBorder
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController

/**
 * 平板 / 电视用的**左侧导航边栏**。
 *
 * 为什么大屏要换边栏而不是继续用底栏：
 *   · 横屏时底部是最不该占的位置（内容和手势都在那儿）；
 *   · 大屏横向空间充裕，把导航竖起来放左侧，内容区能拿到完整的宽度。
 *
 * 视觉沿用 HyperOS 的「无胶囊指示器」处理：选中项直接高亮图标与文字，
 * 再加一层极淡的圆角底衬（比 Material 3 的胶囊指示器克制）。
 */
@Composable
fun MiuixSideNavigation(
    navController: NavHostController,
    currentRoute: String?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(96.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        tabs.forEach { item ->
            val selected = currentRoute == item.route
            val tint = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                        else androidx.compose.ui.graphics.Color.Transparent
                    )
                    // 电视端：focusable 必须在 onFocusChanged 的外层（见 Item.kt 的说明）
                    .focusable()
                    .tvFocusBorder(RoundedCornerShape(16.dp))
                    .focusable()
                    .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .clickable {
                        navController.navigate(item.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = stringResource(id = item.titleRes),
                    tint = tint
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(id = item.titleRes),
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 大屏下给内容区的**左侧让位**。
 *
 * 侧边导航是覆盖在 Box 里的（和底栏同一套覆盖层机制），
 * 因此内容必须自己右移，否则会钻到边栏底下。
 */
@Composable
fun BoxScopeSideNavInset(content: @Composable () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.width(96.dp))
        Box(modifier = Modifier.weight(1f)) { content() }
    }
}
