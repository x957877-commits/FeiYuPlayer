package com.rcmiku.ncmapi.api.recommend

import com.rcmiku.ncmapi.model.DailySongsResponse
import com.rcmiku.ncmapi.model.NewAlbumResponse
import com.rcmiku.ncmapi.model.PersonalizedPlaylistResponse
import com.rcmiku.ncmapi.model.RecommendPlaylistResponse
import com.rcmiku.ncmapi.model.PersonalizedNewsongResponse
import com.rcmiku.ncmapi.model.SimiSongResponse
import com.rcmiku.ncmapi.model.toSongList
import com.rcmiku.ncmapi.utils.HttpManager
import com.rcmiku.ncmapi.utils.json
import android.util.Log

object RecommendApi {
    private const val TAG = "NcmApiParse"

    suspend fun dailySongs(): Result<DailySongsResponse> {
        return runCatching {
            val body = HttpManager.request(
                url = "/api/v3/discovery/recommend/songs",
                data = emptyMap(),
                crypto = HttpManager.CryptoType.WEAPI
            )
            runCatching {
                json.decodeFromString(DailySongsResponse.serializer(), body)
            }.getOrElse { e ->
                Log.w(TAG, "decode failed: /api/v3/discovery/recommend/songs bodyPrefix=${body.take(400)}", e)
                throw e
            }
        }
    }

    suspend fun recommendSongs(): Result<DailySongsResponse> {
        return dailySongs()
    }

    suspend fun newAlbum(): Result<NewAlbumResponse> {
        return runCatching {
            val body = HttpManager.request(
                url = "/api/discovery/newAlbum",
                data = emptyMap(),
                crypto = HttpManager.CryptoType.WEAPI
            )
            runCatching {
                json.decodeFromString(NewAlbumResponse.serializer(), body)
            }.getOrElse { e ->
                Log.w(TAG, "decode failed: /api/discovery/newAlbum bodyPrefix=${body.take(400)}", e)
                throw e
            }
        }
    }
    
    suspend fun personalizedPlaylist(limit: Int = 30): Result<PersonalizedPlaylistResponse> {
        return runCatching {
            val body = HttpManager.request(
                url = "/api/personalized/playlist",
                data = mapOf(
                    "limit" to limit
                ),
                crypto = HttpManager.CryptoType.WEAPI
            )
            runCatching {
                json.decodeFromString(PersonalizedPlaylistResponse.serializer(), body)
            }.getOrElse { e ->
                Log.w(TAG, "decode failed: /api/personalized/playlist bodyPrefix=${body.take(400)}", e)
                throw e
            }
        }
    }
    
    suspend fun recommendPlaylist(): Result<RecommendPlaylistResponse> {
        return runCatching {
            val body = HttpManager.request(
                url = "/api/v1/discovery/recommend/resource",
                data = emptyMap(),
                crypto = HttpManager.CryptoType.WEAPI
            )
            runCatching {
                json.decodeFromString(RecommendPlaylistResponse.serializer(), body)
            }.getOrElse { e ->
                Log.w(TAG, "decode failed: /api/v1/discovery/recommend/resource bodyPrefix=${body.take(400)}", e)
                throw e
            }
        }
    }

    /**
     * 相似歌曲 —— 用于「心动模式」的「相似推荐」部分。
     * 实测可用：POST /weapi/discovery/simiSong
     */
    suspend fun simiSong(songId: Long, limit: Int = 30, offset: Int = 0): Result<SimiSongResponse> {
        return runCatching {
            val body = HttpManager.request(
                url = "/weapi/discovery/simiSong?csrf_token=",
                data = mapOf(
                    "songid" to songId.toString(),
                    "limit" to limit.toString(),
                    "offset" to offset.toString()
                ),
                crypto = HttpManager.CryptoType.WEAPI
            )
            json.decodeFromString(SimiSongResponse.serializer(), body)
        }
    }

    /**
     * 推荐新音乐 —— 用于首页「专属精选」横向列表（数据会随时间/地区轮换）。
     * 实测可用：POST /weapi/personalized/newsong（无需登录）
     */
    suspend fun personalizedNewsong(limit: Int = 30): Result<List<com.rcmiku.ncmapi.model.Song>> {
        return runCatching {
            val body = HttpManager.request(
                url = "/weapi/personalized/newsong",
                data = mapOf("limit" to limit.toString(), "areaId" to "0", "type" to "recommend"),
                crypto = HttpManager.CryptoType.WEAPI
            )
            json.decodeFromString(PersonalizedNewsongResponse.serializer(), body).toSongList()
        }
    }
}
