package com.rcmiku.music.constants

import android.os.Bundle
import androidx.media3.session.SessionCommand

object MediaSessionConstants {
    const val ACTION_TOGGLE_LIKE = "TOGGLE_LIKE"
    const val ACTION_TOGGLE_SHUFFLE = "TOGGLE_SHUFFLE"
    val CommandToggleLike = SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY)
    val CommandToggleShuffle = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)

    /** 对外广播歌词：把当前歌词行写进媒体标题（通知栏/锁屏/蓝牙可见） */
    const val ACTION_BROADCAST_LYRIC = "BROADCAST_LYRIC"
    val CommandBroadcastLyric = SessionCommand(ACTION_BROADCAST_LYRIC, Bundle.EMPTY)

    /** 恢复原始歌曲标题（关闭广播歌词时用） */
    const val ACTION_RESTORE_TITLE = "RESTORE_TITLE"
    val CommandRestoreTitle = SessionCommand(ACTION_RESTORE_TITLE, Bundle.EMPTY)
}
