package com.rcmiku.music.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.rcmiku.music.utils.LrcKLine
import com.rcmiku.music.utils.sungWordCount

/**
 * 逐字高亮歌词行。
 *
 * 效果：已唱过的字用主色（实心），还没唱到的字用暗色。
 * 逐字推进是靠**重算 sungWordCount**，而不是给每个字做动画 ——
 * 一首歌有上千个字，逐个做 animate* 会让重组与动画对象数量爆炸；
 * 这里只在「播放位置跨越某个字」时才重算一次，开销可以忽略。
 *
 * @param positionMs 当前播放位置
 * @param activeColor 已唱部分的颜色
 * @param inactiveColor 未唱部分的颜色
 * @param isCurrentLine 是否当前行。非当前行整行用普通样式，不做逐字着色
 *                      （否则整首歌词都在着色，视觉上分不出重点）。
 */
@Composable
fun KaraokeText(
    line: LrcKLine,
    positionMs: Long,
    activeColor: androidx.compose.ui.graphics.Color,
    inactiveColor: androidx.compose.ui.graphics.Color,
    isCurrentLine: Boolean,
    modifier: Modifier = Modifier,
    fontSize: androidx.compose.ui.unit.TextUnit = 32.sp,
) {
    // 非当前行（或没有逐字数据）→ 整行单色，避免整屏花哨
    if (!isCurrentLine || line.words.isEmpty()) {
        Text(
            text = line.text,
            modifier = modifier.fillMaxWidth(),
            style = TextStyle(
                fontWeight = FontWeight.SemiBold,
                fontSize = fontSize,
                lineHeight = 1.2.em,
                textAlign = TextAlign.Center
            ),
            color = if (isCurrentLine) activeColor else inactiveColor
        )
        return
    }

    val sung = line.sungWordCount(positionMs)
    val annotated = buildAnnotatedString {
        line.words.forEachIndexed { index, word ->
            withStyle(
                SpanStyle(color = if (index < sung) activeColor else inactiveColor)
            ) {
                append(word.text)
            }
        }
    }

    Text(
        text = annotated,
        modifier = modifier.fillMaxWidth(),
        style = TextStyle(
            // 当前行加粗放大，视觉重心明确
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            lineHeight = 1.2.em,
            textAlign = TextAlign.Center
        )
    )
}
