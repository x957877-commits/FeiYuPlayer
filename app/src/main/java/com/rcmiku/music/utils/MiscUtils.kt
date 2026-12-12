package com.rcmiku.music.utils

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import com.rcmiku.ncmapi.utils.base64Encode
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID

fun getDeviceID(): String {
    val uuid = UUID.randomUUID().toString().replace("-", "").take(16)
    val deviceID = "null 02:00:00:00:00:00 $uuid unknown"
    return urlEncode(base64Encode(deviceID.toByteArray()))
}

fun <T> getItemShape(
    prevItem: T?,
    nextItem: T?,
    corner: Dp,
    subCorner: Dp,
): RoundedCornerShape {
    val shape = when {
        prevItem != null && nextItem != null -> RoundedCornerShape(subCorner)
        prevItem == null && nextItem == null -> RoundedCornerShape(corner)
        prevItem == null -> RoundedCornerShape(
            topStart = corner, topEnd = corner,
            bottomStart = subCorner, bottomEnd = subCorner
        )

        else -> RoundedCornerShape(
            topStart = subCorner, topEnd = subCorner,
            bottomStart = corner, bottomEnd = corner
        )
    }

    return shape
}

fun formatPlayCount(count: Double): String {
    val locale = Locale.getDefault()
    return when {
        count >= 1_0000_0000 -> String.format(locale, "%.1f亿", count / 1_0000_0000.0)
        count >= 1_0000 -> String.format(locale, "%.1f万", count / 1_0000.0)
        else -> count.toInt().toString()
    }
}

fun formatTimestamp(timestamp: Long): String {
    val localDateTime = Instant.fromEpochMilliseconds(timestamp)
        .toLocalDateTime(TimeZone.currentSystemDefault())
    return "${localDateTime.year}-${localDateTime.monthNumber}-${localDateTime.dayOfMonth}"
}


fun urlEncode(data: String): String = URLEncoder.encode(data, Charsets.UTF_8.name())

fun makeTimeString(duration: Long?): String {
    if (duration == null || duration < 0) return ""
    var sec = duration / 1000
    val day = sec / 86400
    sec %= 86400
    val hour = sec / 3600
    sec %= 3600
    val minute = sec / 60
    sec %= 60
    return when {
        day > 0 -> "%d:%02d:%02d:%02d".format(day, hour, minute, sec)
        hour > 0 -> "%d:%02d:%02d".format(hour, minute, sec)
        else -> "%d:%02d".format(minute, sec)
    }
}

data class LrcLine(val time: Long, val text: String)

/**
 * 把翻译歌词对齐到主歌词。
 *
 * 依次尝试：① 时间戳基本一致（±100ms）② 行数相同则逐行对应 ③ 最近邻（±1500ms）。
 * 网易云的 lrc 与 tlyric 行数通常一致，逐行对应最可靠；时间戳偶尔有偏差时由最近邻兜底。
 */
fun List<LrcLine>.alignTranslation(translation: List<LrcLine>): List<String?> {
    if (translation.isEmpty()) return List(size) { null }
    val sameSize = translation.size == size
    return mapIndexed { index, line ->
        val exact = translation.firstOrNull { kotlin.math.abs(it.time - line.time) <= 100 }?.text
        val indexed = if (sameSize) translation[index].text else null
        val nearest = translation
            .minByOrNull { kotlin.math.abs(it.time - line.time) }
            ?.takeIf { kotlin.math.abs(it.time - line.time) <= 1500 }
            ?.text
        sequenceOf(exact, indexed, nearest)
            .firstOrNull { !it.isNullOrBlank() }
    }
}

fun String.parseLrc(): List<LrcLine> {
    val regex = """\[(\d+):(\d+)\.(\d{2,3})]\s*(.*)""".toRegex()
    return this.lines().mapNotNull { it ->
        regex.matchEntire(it)?.destructured?.let { (min, sec, ms, text) ->
            val time = min.toLong() * 60 * 1000 + sec.toLong() * 1000 + ms.toLong().let {
                if (ms.length == 2) it * 10 else it
            }
            LrcLine(time, text)
        }
    }
}

/**
 * 一个字（或一段连续字符）及其起止时间。
 *
 * @param start 相对于整首歌的起始毫秒
 * @param end   结束毫秒（= start + 该字持续时长）
 */
data class LrcWord(val start: Long, val end: Long, val text: String)

/**
 * 一行逐字歌词：行起始时间 + 该行所有字。
 *
 * [text] 是拼接后的整行文本，用于「还没拿到逐字数据时」回退显示。
 */
data class LrcKLine(
    val time: Long,
    val endTime: Long,
    val text: String,
    val words: List<LrcWord>,
)

/**
 * 解析网易云的**逐字歌词**（klyric / yrc 格式）。
 *
 * 真实样本（已核对）：
 * ```
 * [190871,1984]For (190871,361)the (191232,172)first (191404,376)time(191780,1075)
 * ```
 * 结构是：
 *   `[行起始ms,行时长ms]` 后面紧跟若干 `文本(字起始ms,字时长ms)`（纯文本也算一段）。
 *
 * 设计考虑：
 *   · 时间戳都是**绝对毫秒**（相对歌曲开头），不是相对行首；
 *   · 括号前可能没有任何文本（纯空白），这类段直接跳过；
 *   · 行尾可能有换行/空白，用 trim 收掉；
 *   · 解析失败的行整行跳过，不能因为一行坏掉让整首歌词消失。
 *
 * 返回的 [LrcKLine] 列表按时间升序，且已过滤空行。
 */
fun String.parseKlyric(): List<LrcKLine> {
    if (isBlank()) return emptyList()

    // 行头：[起始,时长]
    val lineHead = Regex("""^\[(\d+),(\d+)]""")
    // 段：文本(起始,时长)
    val segment = Regex("""([^(]*?)\((\d+),(\d+)\)""")

    return this.lines().mapNotNull { rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty()) return@mapNotNull null

        val head = lineHead.find(line) ?: return@mapNotNull null
        val lineStart = head.groupValues[1].toLongOrNull() ?: return@mapNotNull null
        val lineDur = head.groupValues[2].toLongOrNull() ?: 0L

        // 行头之后的正文
        val body = line.substring(head.range.last + 1)

        val words = segment.findAll(body).mapNotNull { m ->
            val text = m.groupValues[1]
            val wStart = m.groupValues[2].toLongOrNull() ?: return@mapNotNull null
            val wDur = m.groupValues[3].toLongOrNull() ?: 0L
            if (text.isEmpty()) null
            else LrcWord(start = wStart, end = wStart + wDur, text = text)
        }.toList()

        // 行头之后若还有不属于任何段的尾巴（少见），忽略即可
        val fullText = words.joinToString("") { it.text }.trim()
        if (fullText.isEmpty()) return@mapNotNull null

        LrcKLine(
            time = lineStart,
            endTime = lineStart + lineDur,
            text = fullText,
            words = words
        )
    }.sortedBy { it.time }
}

/**
 * 给定播放位置，算出当前行里**已经唱到第几个字**（用于逐字高亮）。
 *
 * @return 已唱完的字数（0 表示还没开始）；越界时返回 words.size
 */
fun LrcKLine.sungWordCount(positionMs: Long): Int {
    if (words.isEmpty()) return 0
    if (positionMs < words.first().start) return 0
    // 找到第一个「还没结束」的字的位置
    val idx = words.indexOfFirst { positionMs < it.end }
    return if (idx < 0) words.size else idx
}

/**
 * 当前行内**正在唱的那个字的进度**（0f~1f），用于给该字做渐变填充。
 * 不在任何字内时返回 0。
 */
fun LrcKLine.currentWordProgress(positionMs: Long): Float {
    val w = words.firstOrNull { positionMs >= it.start && positionMs < it.end } ?: return 0f
    val span = (w.end - w.start).coerceAtLeast(1L)
    return ((positionMs - w.start).toFloat() / span).coerceIn(0f, 1f)
}

/**
 * 解析网易云**逐字歌词**（yrc 格式，来自 /api/song/lyric/v1 的 yv 参数）。
 *
 * 真实样本（已用接口实测核对，id=1901371647）：
 * ```
 * [4890,6250](4890,270,0)曲(5160,270,0)版(5430,270,0)权(5700,270,0)管...
 * ```
 * 结构：
 *   · `[行起始ms,行时长ms]` 是行头；
 *   · 后面每段是 `(字的绝对起始ms,字时长ms,保留字段)文字`；
 *   · **括号里的时间是绝对毫秒**（实测三行都等于行起始），不是相对偏移；
 *   · 部分行是纯 JSON（`{"t":0,"c":[...]}`），那是元信息行（作词/作曲等），跳过即可。
 *
 * 与旧的 parseKlyric（klyric 格式）区别：klyric 是
 * `[行起,行长]字(字起,字长)字(...)`（括号在文本**后面**），
 * yrc 是 `(字起,字长,保留)文字`（括号在文本**前面**，且多一个字段）。
 * 实测发现 klyric 字段恒为空，真正可用的是 yrc。
 */
fun String.parseYrc(): List<LrcKLine> {
    if (isBlank()) return emptyList()

    val lineHead = Regex("""^\[(\d+),(\d+)]""")
    // (开始,时长,保留) 后紧跟文本（文本可能为空）
    val segment = Regex("""\((\d+),(\d+),(-?\d+)\)([^(]*)""")

    return this.lines().mapNotNull { raw ->
        val line = raw.trim()
        if (line.isEmpty() || !line.startsWith("[")) return@mapNotNull null

        val head = lineHead.find(line) ?: return@mapNotNull null
        val lineStart = head.groupValues[1].toLongOrNull() ?: return@mapNotNull null
        val lineDur = head.groupValues[2].toLongOrNull() ?: 0L

        val body = line.substring(head.range.last + 1)
        val words = segment.findAll(body).mapNotNull { m ->
            val start = m.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            val dur = m.groupValues[2].toLongOrNull() ?: 0L
            val text = m.groupValues[4]
            if (text.isEmpty()) null else LrcWord(start = start, end = start + dur, text = text)
        }.toList()

        val fullText = words.joinToString("") { it.text }.trim()
        if (fullText.isEmpty()) return@mapNotNull null

        LrcKLine(
            time = lineStart,
            endTime = if (lineDur > 0) lineStart + lineDur else (words.lastOrNull()?.end ?: lineStart),
            text = fullText,
            words = words
        )
    }.sortedBy { it.time }
}
