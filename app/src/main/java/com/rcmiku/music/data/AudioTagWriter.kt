package com.rcmiku.music.data

import android.content.Context
import android.net.Uri
import android.util.Log
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.AndroidArtwork
import java.io.File

/**
 * 把封面 / 歌词写入音频文件的**元数据标签**。
 *
 * 为什么要有这个：很多播放器（包括系统音乐 App、车机、其它第三方播放器）
 * 读的是文件内嵌的标签，而不是同名 .lrc/.jpg 文件。写进标签后，
 * 把歌曲拷到任何设备上都能显示封面和歌词。
 *
 * 技术选型：jaudiotagger（纯 Java 的标签库，支持 mp3/flac/m4a/ogg 等）。
 * 注意它不支持所有格式 —— 遇到不支持的格式时静默跳过，不能让下载失败。
 */
object AudioTagWriter {

    private const val TAG = "AudioTag"

    /**
     * 给音频文件写入封面。
     *
     * @param audioUri 音频文件的 Uri（必须是真实文件路径，content:// 需先转成 file）
     * @param imageBytes 封面图的字节
     * @return 是否写入成功
     */
    fun embedCover(audioUri: Uri, imageBytes: ByteArray): Boolean {
        val file = uriToFile(audioUri) ?: return false
        if (!file.exists() || imageBytes.isEmpty()) return false
        // 记录原始大小：写标签会重写整个文件，万一中途失败文件可能损坏。
        // 写完后对比大小，异常缩小说明写坏了（此时上层可选择重新下载）。
        val sizeBefore = file.length()
        return runCatching {
            val audioFile = AudioFileIO.read(file)
            val tag = audioFile.tag ?: audioFile.createDefaultTag().also {
                audioFile.tag = it
            }
            // 清掉旧封面再写，避免多张叠加
            runCatching { tag.deleteArtworkField() }
            val artwork = AndroidArtwork()
            artwork.setBinaryData(imageBytes)
            artwork.setMimeType(if (isPng(imageBytes)) "image/png" else "image/jpeg")
            // 封面用的是接收 Artwork 对象的重载，不是 FieldKey
            tag.setField(artwork)
            audioFile.commit()
            // 完整性校验：正常写入后文件只会变大（多了一张图）或基本不变，
            // 若反而大幅缩小，说明写坏了
            val sizeAfter = file.length()
            if (sizeAfter < sizeBefore * 0.5) {
                Log.e(TAG, "封面内嵌后文件异常缩小（$sizeBefore → $sizeAfter），可能已损坏")
                return false
            }
            Log.i(TAG, "封面已内嵌：${file.name}")
            true
        }.getOrElse {
            Log.w(TAG, "内嵌封面失败（格式可能不支持）：${it.message}")
            false
        }
    }

    /**
     * 给音频文件写入歌词。
     *
     * 不同格式用的字段名不一样，这里同时写几个常见字段：
     *   · LYRICS   —— 通用歌词字段（mp3 的 USLT）
     *   · UNSYNCEDLYRICS —— 另一个常见字段（部分播放器只读这个）
     */
    fun embedLyric(audioUri: Uri, lyric: String): Boolean {
        val file = uriToFile(audioUri) ?: return false
        val text = lyric.trim()
        if (!file.exists() || text.isEmpty()) return false
        val sizeBefore = file.length()
        return runCatching {
            val audioFile = AudioFileIO.read(file)
            val tag = audioFile.tag ?: audioFile.createDefaultTag().also {
                audioFile.tag = it
            }
            // jaudiotagger 的 FieldKey 只提供 LYRICS 一个歌词字段
            // （不同容器格式会映射到各自的实现，如 mp3 的 USLT）
            tag.setField(FieldKey.LYRICS, text)
            audioFile.commit()
            val sizeAfter = file.length()
            if (sizeAfter < sizeBefore * 0.5) {
                Log.e(TAG, "歌词内嵌后文件异常缩小（$sizeBefore → $sizeAfter），可能已损坏")
                return false
            }
            Log.i(TAG, "歌词已内嵌：${file.name}")
            true
        }.getOrElse {
            Log.w(TAG, "内嵌歌词失败（格式可能不支持）：${it.message}")
            false
        }
    }

    /**
     * 把 content:// 或 file:// 转成实际 File。
     * 拿不到真实路径时返回 null（内嵌功能会跳过）。
     */
    /**
     * 把音频 Uri 定位到实际文件。
     *
     * 下载走的是 MediaStore，拿到的是 `content://media/external/downloads/12345`，
     * **没有**可直接使用的文件路径。解析 content:// 的路径段在不同 ROM 上
     * 表现不一致（尤其 MIUI/EMUI），很容易失败。
     *
     * 所以这里用「已知目录 + 文件名」构造路径 —— 下载时写的就是
     * `Download/FYMusic/{name}.{ext}`，直接拼出来最可靠。
     *
     * @param displayName 文件名（含扩展名），如「歌手 - 歌名.mp3」
     */
    fun resolveAudioFile(displayName: String): File? {
        val root = android.os.Environment.getExternalStorageDirectory()
        val candidates = listOf(
            File(root, "Download/FYMusic/$displayName"),
            File(root, "Download/$displayName"),
            File(root, "Music/$displayName"),
        )
        return candidates.firstOrNull { it.exists() && it.length() > 0 }
    }

    /** 保留 uriToFile 用于 file:// 场景（下载接口可能直接返回 file Uri） */
    private fun uriToFile(uri: Uri): File? = when (uri.scheme) {
        "file" -> uri.path?.let { File(it) }
        "content" -> runCatching {
            val path = uri.path ?: return null
            if (path.contains("/external/")) {
                val parts = path.substringAfter("/external/")
                val volume = parts.substringBefore('/')
                val rest = parts.substringAfter('/')
                val root = if (volume.contains("primary")) "/storage/emulated/0" else "/storage/$volume"
                File("$root/$rest")
            } else null
        }.getOrNull()?.takeIf { it.exists() }
        else -> null
    }

    private fun isPng(bytes: ByteArray): Boolean =
        bytes.size > 4 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()

    /**
     * 从网络地址下载封面字节（供内嵌用）。
     * 失败返回 null，不抛异常。
     */
    fun fetchBytes(url: String, timeoutMs: Int = 8000): ByteArray? = runCatching {
        val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "Mozilla/5.0")
        }
        conn.inputStream.use { it.readBytes() }
    }.getOrNull()
}
