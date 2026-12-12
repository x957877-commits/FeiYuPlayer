package com.rcmiku.music.ui.screen

import com.rcmiku.music.constants.miuixDp
import com.rcmiku.music.BuildConfig
import com.rcmiku.music.R
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.rcmiku.music.ui.components.miuix.MiuixSectionLabel
import com.rcmiku.music.ui.components.miuix.MiuixTopBar
import com.rcmiku.music.ui.theme.LocalIsMiuix
import kotlinx.coroutines.launch

private const val AUTHOR = "才羽桃喵·deepseek"
private const val BASED_ON = "JetMelo"
private const val SOURCE_URL = "https://github.com/rcmiku/JetMelo"
// 本项目的 GitHub 仓库（云端 AI 新增）
private const val GITHUB_URL = "https://github.com/x957877-commits/JetMelo"
private const val DISCLAIMER =
    "本软件只提供JS加载引擎，用户通过JS 音源所获取的内容与本项目无关。本作只提供播放"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AboutScreen(navController: NavHostController) {
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val isMiuix = LocalIsMiuix.current

    Scaffold(
        snackbarHost = {
            com.rcmiku.music.ui.components.FloatingSafeSnackbarHost(snackbarHostState)
        },
        topBar = {
            if (isMiuix) {
                MiuixTopBar(
                    title = "关于",
                    showBack = true,
                    onBack = { navController.navigateUp() }
                )
            } else {
                TopAppBar(
                    title = { Text("关于") },
                    navigationIcon = {
                        IconButton(onClick = { navController.navigateUp() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                        }
                    }
                )
            }
        }
    ) { padding ->
        if (isMiuix) {
            // ── HyperOS 排版：分组卡片（应用信息 / 开发者 / 免责声明）──
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
            ) {
                Spacer(Modifier.height(8.dp))
                // 应用信息卡：大图标 + 名称 + 版本
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.about_app_icon),
                            contentDescription = null,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(
                                text = "肥鱼音乐（Beta）",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = BuildConfig.VERSION_NAME,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                MiuixSectionLabel(text = "开发者")
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(R.drawable.about_avatar),
                                contentDescription = "开发者头像",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "开发者",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = AUTHOR,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 12.dp),
                            thickness = 0.6.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        InfoRow(label = "基于", value = BASED_ON)
                        Spacer(Modifier.height(8.dp))
                        InfoRow(
                            label = "原作链接",
                            value = SOURCE_URL,
                            // 点击打开浏览器，长按复制链接
                            onClick = { runCatching { uriHandler.openUri(SOURCE_URL) } },
                            onLongClick = {
                                clipboard.setText(AnnotatedString(SOURCE_URL))
                                scope.launch { snackbarHostState.showSnackbar("已复制链接") }
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                        InfoRow(
                            label = "GitHub",
                            value = GITHUB_URL,
                            onClick = { runCatching { uriHandler.openUri(GITHUB_URL) } },
                            onLongClick = {
                                clipboard.setText(AnnotatedString(GITHUB_URL))
                                scope.launch { snackbarHostState.showSnackbar("已复制链接") }
                            }
                        )
                    }
                }

                MiuixSectionLabel(text = "免责声明")
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Text(
                        text = DISCLAIMER,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = miuixDp(12.dp, 16.dp))
        ) {
            // 所有信息放在同一个大卡片里，不拆分
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 应用图标 + 标题（图标放在「肥鱼音乐」左边）
                    androidx.compose.foundation.layout.Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.foundation.Image(
                            painter = painterResource(R.drawable.about_app_icon),
                            contentDescription = null,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "肥鱼音乐（Beta）",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // 开发者头像 + 作者
                    androidx.compose.foundation.layout.Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.foundation.Image(
                            painter = painterResource(R.drawable.about_avatar),
                            contentDescription = "开发者头像",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "开发者",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = AUTHOR,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    InfoRow(label = "作者", value = AUTHOR)
                    InfoRow(label = "基于", value = BASED_ON)
                    InfoRow(
                        label = "原作链接",
                        value = SOURCE_URL,
                        // 点击打开浏览器，长按复制链接
                        onClick = { runCatching { uriHandler.openUri(SOURCE_URL) } },
                        onLongClick = {
                            clipboard.setText(AnnotatedString(SOURCE_URL))
                            scope.launch { snackbarHostState.showSnackbar("已复制链接") }
                        }
                    )
                    InfoRow(
                        label = "GitHub",
                        value = GITHUB_URL,
                        onClick = { runCatching { uriHandler.openUri(GITHUB_URL) } },
                        onLongClick = {
                            clipboard.setText(AnnotatedString(GITHUB_URL))
                            scope.launch { snackbarHostState.showSnackbar("已复制链接") }
                        }
                    )

                    Spacer(Modifier.height(2.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(2.dp))

                    Text(
                        text = "免责声明",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = DISCLAIMER,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InfoRow(
    label: String,
    value: String,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null || onLongClick != null) {
                    Modifier.combinedClickable(
                        onClick = { onClick?.invoke() },
                        onLongClick = onLongClick
                    )
                } else Modifier
            )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = if (onClick != null) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface
        )
    }
}
