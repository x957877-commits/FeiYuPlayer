package com.rcmiku.music.data

import android.content.Context
import androidx.datastore.core.Serializer
import androidx.datastore.dataStore
import com.google.protobuf.InvalidProtocolBufferException
import com.rcmiku.music.ListenHistory
import com.rcmiku.music.ListenRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.InputStream
import java.io.OutputStream

/** 本地听歌记录，使用独立的 protobuf DataStore 文件持久化。 */
object ListenHistorySerializer : Serializer<ListenHistory> {
    override val defaultValue: ListenHistory = ListenHistory.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): ListenHistory = try {
        ListenHistory.parseFrom(input)
    } catch (_: InvalidProtocolBufferException) {
        defaultValue
    }

    override suspend fun writeTo(t: ListenHistory, output: OutputStream) = t.writeTo(output)
}

val Context.listenHistoryDataStore by dataStore(
    fileName = "listen_history.pb",
    serializer = ListenHistorySerializer
)

/** 把本机听歌记录按歌曲聚合后的统计（供听歌排行合并显示「本机播放」）。 */
data class ListenStat(
    val mediaId: String,
    val title: String,
    val artist: String,
    val artworkUri: String,
    val playbackUri: String,
    /** 本机总次数（音源 + 官方） */
    val count: Int,
    /** 其中来自洛雪音源的次数 —— 云端排行不会包含这些 */
    val sourceCount: Int,
    val lastPlayedAtMs: Long,
    val vip: Boolean,
    val fromSource: Boolean
)

object ListenHistoryStore {
    const val MAX_RECORDS = 1000
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 写入已达到听歌阈值的记录；相同会话 key 重复提交时去重。 */
    fun record(context: Context, item: ListenRecord) {
        val appContext = context.applicationContext
        scope.launch {
            appContext.listenHistoryDataStore.updateData { current ->
                val records = current.recordsList.filterNot { it.sessionKey == item.sessionKey }.toMutableList()
                val insertAt = records.indexOfFirst { it.playedAtEpochMs <= item.playedAtEpochMs }
                    .let { if (it < 0) records.size else it }
                records.add(insertAt, item)
                while (records.size > MAX_RECORDS) records.removeAt(records.lastIndex)
                ListenHistory.newBuilder().addAllRecords(records).build()
            }
        }
    }

    /** 按最近一次达阈值的时间倒序观察本地记录。 */
    fun observe(context: Context): Flow<List<ListenRecord>> =
        context.applicationContext.listenHistoryDataStore.data.map { it.recordsList }

    /** 清空本地听歌记录。 */
    suspend fun clear(context: Context) {
        context.applicationContext.listenHistoryDataStore.updateData { ListenHistory.getDefaultInstance() }
    }

    /**
     * 按歌曲聚合统计次数（供听歌排行合并显示「本机播放」）。
     *
     * [includeSourceOnly] = false 时排除音源播放的记录 —— 对应排行页的
     * 「显示音源播放」开关关闭的状态。
     */
    fun observeStats(context: Context, includeSourceOnly: Boolean): Flow<List<ListenStat>> =
        context.applicationContext.listenHistoryDataStore.data.map { history ->
            history.recordsList
                .filter { includeSourceOnly || !it.isSourcePlayback() }
                .groupBy { it.statKey() }
                .map { (key, records) ->
                    val latest = records.maxByOrNull { it.playedAtEpochMs } ?: records.first()
                    ListenStat(
                        mediaId = key,
                        title = latest.title,
                        artist = latest.artist,
                        artworkUri = latest.artworkUri,
                        playbackUri = latest.playbackUri,
                        count = records.size,
                        sourceCount = records.count { it.isSourcePlayback() },
                        lastPlayedAtMs = latest.playedAtEpochMs,
                        vip = records.any { it.vip },
                        fromSource = records.all { it.isSourcePlayback() }
                    )
                }
                .sortedWith(compareByDescending<ListenStat> { it.count }.thenByDescending { it.lastPlayedAtMs })
        }
}

/** 该记录是否来自洛雪音源（非网易云官方地址）。 */
fun ListenRecord.isSourcePlayback(): Boolean = source == "洛雪音源"

/** 聚合键：能对上网易云 ID 就用它，否则退回唯一播放地址。 */
private fun ListenRecord.statKey(): String =
    mediaId.takeIf { it.toLongOrNull() != null } ?: playbackUri.ifBlank { mediaId }
