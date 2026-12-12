package com.rcmiku.music.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * 首次启动引导。
 *
 * 4 页横向滑动，最后一页点「开始使用」结束。
 * 每页只讲一件事，不堆文字 —— 用户装完 App 最想知道的是「怎么让它唱出声」。
 *
 * 跳过按钮常驻右上角，任何时候都能退出（不强迫看完）。
 */
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val pages = listOf(
        OnboardingPage(
            icon = com.rcmiku.music.ui.icons.LibraryMusic,
            title = "欢迎使用肥鱼音乐",
            body = "一个只做播放的本地音乐播放器：\n" +
                "不内置音源、不上传数据、不做任何推荐算法。\n\n" +
                "接下来介绍三步，让它能正常出声。",
            hint = null,
        ),
        OnboardingPage(
            icon = com.rcmiku.music.ui.icons.Login,
            title = "第 1 步：登录网易云账号",
            body = "在「设置 → 账号」里扫码或手机号登录。\n\n" +
                "登录后可以同步歌单、收藏、每日推荐。\n" +
                "不登录也能听，但部分曲目会受限。",
            hint = "账号只用于获取曲库信息，不会上传任何内容。",
        ),
        OnboardingPage(
            icon = com.rcmiku.music.ui.icons.Cloud,
            title = "第 2 步：安装音源脚本",
            body = "在「设置 → 音源管理 → 脚本订阅源」里挑一个装上。\n\n" +
                "音源脚本负责把歌名解析成真实的播放地址。\n" +
                "没有音源时，只能播网易云官方提供的那部分。",
            hint = "首次进入会有免责声明。脚本由社区维护，请自行判断与支持正版。",
        ),
        OnboardingPage(
            icon = com.rcmiku.music.ui.icons.GraphicEq,
            title = "第 3 步：按喜好调整",
            body = "「设置 → 播放」里可以改：\n" +
                "· 播放页样式（6 种）\n" +
                "· 音质（无损 / Hi-Res）\n" +
                "· 均衡器（改善耳机听感）\n" +
                "· 播放速度（0.5x ~ 2.0x）\n\n" +
                "现在可以开始了。",
            hint = null,
        ),
    )

    val pagerState = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val isLast = pagerState.currentPage == pages.lastIndex

    Surface(color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            // ── 跳过（常驻右上角）──
            TextButton(
                onClick = onFinish,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 16.dp, end = 8.dp)
            ) {
                Text("跳过", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(72.dp))

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) { index ->
                    val page = pages[index]
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // 图标
                        Box(
                            Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(28.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                page.icon,
                                null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(48.dp)
                            )
                        }

                        Spacer(Modifier.height(32.dp))

                        Text(
                            page.title,
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )

                        Spacer(Modifier.height(20.dp))

                        Text(
                            page.body,
                            style = MaterialTheme.typography.bodyLarge,
                            lineHeight = 26.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.fillMaxWidth()
                        )

                        page.hint?.let {
                            Spacer(Modifier.height(16.dp))
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // ── 页码指示 ──
                Row(
                    Modifier.padding(vertical = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    repeat(pages.size) { i ->
                        Box(
                            Modifier
                                .height(6.dp)
                                .width(if (i == pagerState.currentPage) 20.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (i == pagerState.currentPage) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
                                )
                        )
                    }
                }

                Button(
                    onClick = {
                        if (isLast) {
                            onFinish()
                        } else {
                            scope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text(
                        if (isLast) "开始使用" else "下一步",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

private data class OnboardingPage(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val body: String,
    val hint: String?,
)
