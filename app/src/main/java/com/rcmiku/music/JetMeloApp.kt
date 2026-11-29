package com.rcmiku.music

import kotlinx.coroutines.flow.first
import android.app.Application
import kotlinx.serialization.builtins.serializer
import androidx.media3.common.util.UnstableApi
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.CachePolicy
import coil3.request.crossfade
import com.rcmiku.music.constants.ncmCookieKey
import com.rcmiku.music.playback.PlayerController
import com.rcmiku.music.utils.SongListUtil
import com.rcmiku.music.utils.UserAgentUtil
import com.rcmiku.music.utils.dataStore
import com.rcmiku.ncmapi.utils.CookieProvider
import com.rcmiku.ncmapi.utils.FileProvider
import com.rcmiku.ncmapi.utils.UserAgentProvider
import com.rcmiku.ncmapi.utils.json
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@HiltAndroidApp
class JetMeloApp : Application(), SingletonImageLoader.Factory {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @androidx.annotation.OptIn(UnstableApi::class)
    override fun onCreate() {

        // ★ 后台预热 DataStore。
        //   各页面的 rememberPreference 首次组合时会做阻塞式读取（runBlocking），
        //   而设置页有 8 个 rememberPreference —— 打开设置时会在主线程连续阻塞读盘，
        //   造成明显卡顿（连底栏退场动画一起掉帧）。
        //   启动时先在 IO 线程把快照读进内存，之后所有同步读取都命中内存，不再碰磁盘。
        applicationScope.launch {
            runCatching { dataStore.data.first() }
        }
        super.onCreate()
        PlayerController.init(this)
        FileProvider.init(cacheDir.resolve("ncm"))
        SongListUtil.init(filesDir.resolve("playlist"))
        UserAgentProvider.init(UserAgentUtil.DEFAULT_USER_AGENT)
        applicationScope.launch {
            UserAgentProvider.init(UserAgentUtil.DEFAULT_USER_AGENT)
            dataStore.data
                .map { it[ncmCookieKey] }
                .distinctUntilChanged()
                .collect { ncmCookie ->
                    if (ncmCookie?.isNotEmpty() == true) {
                        // 显式序列化器 + 兜底：R8 混淆后反射式反序列化会失败导致闪退
                        runCatching {
                            CookieProvider.init(
                                json.decodeFromString(
                                    kotlinx.serialization.builtins.MapSerializer(
                                        String.serializer(),
                                        String.serializer()
                                    ),
                                    ncmCookie
                                )
                            )
                        }.onFailure {
                            CookieProvider.init(emptyMap())
                        }
                    } else {
                        CookieProvider.init(emptyMap())
                    }
                }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .crossfade(true)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizeBytes(64 * 1024 * 1024L)
                    .strongReferencesEnabled(true)
                    .build()
            }
            .diskCachePolicy(CachePolicy.ENABLED)
            .diskCache {
                DiskCache.Builder()
                    .maxSizeBytes(512 * 1024 * 1024L)
                    .directory(cacheDir.resolve("coil"))
                    .build()
            }
            .build()
    }

}
