package com.rcmiku.music.ui.components

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.rcmiku.music.R
import com.rcmiku.ncmapi.api.player.SongLevel

@Composable
fun SongQualityDialog(
    currentLevel: SongLevel,
    onDismiss: () -> Unit,
    onQualitySelected: (SongLevel) -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = MaterialTheme.shapes.extraLarge
        ) {
            Column(
                modifier = Modifier
                    .selectableGroup()
                    .padding(vertical = 24.dp)
            ) {
                SongLevel.entries.forEach { level ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .selectable(
                                selected = (level == currentLevel),
                                onClick = {
                                    onQualitySelected(level)
                                    onDismiss()
                                },
                                role = Role.RadioButton,
                            )
                            .padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = level == currentLevel,
                            onClick = null
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = when (level) {
                                SongLevel.STANDARD -> stringResource(R.string.standard)
                                SongLevel.HIGHER -> stringResource(R.string.higer)
                                SongLevel.EXHIGH -> stringResource(R.string.exhigh)
                                SongLevel.LOSSLESS -> stringResource(R.string.lossless)
                                SongLevel.HIRES -> stringResource(R.string.hi_res)
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * 音质选择对话框（支持**音源动态档位**）。
 *
 * 为什么需要第二个版本：原来的只列 [SongLevel] 枚举的 5 个网易云官方档位，
 * 但开启音源解析后，音源脚本可能支持 atmos / master / jymaster 等枚举外的档位
 * （实测椰子音源支持 [128k,320k,flac,flac24bit,hires,atmos,atmos_plus,master]）。
 * 用户反馈「这里只显示了网易云官方的音质选项」。
 *
 * @param options 档位值列表（第一项通常是「跟随」哨兵）
 * @param labelOf 把档位值转成显示文字
 */
@Composable
fun SongQualityDialogDynamic(
    options: List<String>,
    current: String,
    onDismiss: () -> Unit,
    onSelected: (String) -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(shape = MaterialTheme.shapes.extraLarge) {
            Column(
                modifier = Modifier
                    .selectableGroup()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 16.dp)
            ) {
                options.forEach { value ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .selectable(
                                selected = value == current,
                                onClick = {
                                    onSelected(value)
                                    onDismiss()
                                },
                                role = Role.RadioButton,
                            )
                            .padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = value == current, onClick = null)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(text = songQualityLabel(value))
                    }
                }
            }
        }
    }
}

/** 音质档位的显示文字。 */
fun songQualityLabel(value: String): String = when (value) {
    "auto" -> "跟随音源自动"
    "standard", "128k" -> "标准（128k）"
    "higher", "192k" -> "较高（192k）"
    "exhigh", "320k" -> "极高（320k）"
    "lossless", "flac" -> "无损（FLAC）"
    "hires", "24bit", "flac24bit" -> "高解析无损（24bit）"
    "atmos" -> "全景声（Atmos）"
    "atmos_plus" -> "全景声增强"
    "master" -> "母带（Master）"
    "jymaster" -> "母带（JY Master）"
    "sky" -> "沉浸声（Sky）"
    "jyeffect" -> "空间音效"
    else -> value
}
