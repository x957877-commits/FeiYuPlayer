package com.rcmiku.music.ui.components

import com.rcmiku.music.ui.theme.LocalIsMiuix
import com.rcmiku.music.ui.adaptive.tvFocusOutline
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import com.rcmiku.music.ui.adaptive.tvRowHighlight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rcmiku.music.R
import com.rcmiku.music.constants.miuixDp
import com.rcmiku.music.ui.icons.ChevronRight

@Composable
fun NavigationTitle(
    title: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    thumbnail: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val isMiuix = LocalIsMiuix.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(miuixDp(12.dp, 14.dp)),
        modifier = modifier
            .fillMaxWidth()
            .focusable()
            .tvRowHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .clickable(enabled = onClick != null) {
                onClick?.invoke()
            }
            // HyperOS 的分区标题左右留白更大（16dp），上下呼吸感也更足
            .padding(
                horizontal = miuixDp(12.dp, 16.dp),
                vertical = miuixDp(12.dp, 10.dp)
            )
    ) {
        thumbnail?.invoke()

        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.weight(1f)
        ) {
            label?.let { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Text(
                text = title,
                // MIUIX：分区标题用正文色（HyperOS 的分组标题是中性黑/白，不用主题色）
                style = if (isMiuix) MaterialTheme.typography.titleMedium
                else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (isMiuix) MaterialTheme.colorScheme.onBackground
                else MaterialTheme.colorScheme.primary,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
            )
        }

        if (onClick != null) {
            if (isMiuix) {
                // HyperOS：可进入的分区标题右侧是「灰色小字 + 细箭头」，不是 M3 的圆形图标按钮
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.more),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else {
                IconButton(onClick = onClick, modifier = Modifier.tvFocusOutline(androidx.compose.foundation.shape.CircleShape)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = stringResource(R.string.more)
                    )
                }
            }
        }

    }
}
