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
import com.rcmiku.music.constants.memoryCacheLimitMbKey
import com.rcmiku.music.constants.imageCacheLimitMbKey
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

        // ★ 启动时清理过期缓存（后台线程，不阻塞启动）。
        //
        //   原来完全没有自动清理，Coil 磁盘缓存只靠「超上限才淘汰」——
        //   用户实测用一阵后占用 231MB（缓存 60MB）。
        //   这里做两件事：
        //     1. 删除 cacheDir 下超过 7 天未访问的文件
        //     2. 清理超过 30 天的 Coil 图片缓存条目
        applicationScope.launch(Dispatchers.IO) {
            runCatching {
                val now = System.currentTimeMillis()
                val week = 7L * 24 * 60 * 60 * 1000
                // 1) 临时缓存：按最后修改时间清理
                cacheDir.listFiles()?.forEach { f ->
                    if (f.name == "coil") return@forEach   // Coil 自己管
                    runCatching {
                        if (now - f.lastModified() > week) f.deleteRecursively()
                    }
                }
                // 2) 清理超龄的图片缓存（Coil 的 diskCache 内部按 LRU 淘汰，
                //    但不看时间；手动删一遍旧的能更快腾出空间）
                val coilDir = cacheDir.resolve("coil")
                if (coilDir.exists()) {
                    val month = 30L * 24 * 60 * 60 * 1000
                    coilDir.walkTopDown().forEach { f ->
                        if (f.isFile && now - f.lastModified() > month) {
                            runCatching { f.delete() }
                        }
                    }
                }
            }
        }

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
        // ★ 缓存上限：用户可在「设置 → 存储 → 缓存管理」里自己选，
        //   选「自动」时按设备内存分档（0 = 自动）。
        //
        //   为什么在 Application 里读：Coil 的 ImageLoader 是单例，
        //   创建后无法修改缓存容量。用户改设置后我们重建一次 loader
        //   （见 CacheManager.applyCacheLimits），从 dataStore 的**同步快照**读新值。
        val prefs: androidx.datastore.preferences.core.Preferences? = runCatching {
            kotlinx.coroutines.runBlocking { dataStore.data.first() }
        }.getOrNull()

        val am = getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val deviceMb = am.memoryClass
        // 自动档的默认值
        val autoMem: Long = when {
            deviceMb <= 2048 -> 24
            deviceMb <= 4096 -> 32
            else -> 48
        }
        val autoDisk: Long = when {
            deviceMb <= 2048 -> 160
            deviceMb <= 4096 -> 256
            else -> 384
        }

        val userMem = prefs?.get(memoryCacheLimitMbKey) ?: 0
        val userDisk = prefs?.get(imageCacheLimitMbKey) ?: 0
        val memMb = if (userMem > 0) userMem.toLong() else autoMem
        val diskMb = if (userDisk > 0) userDisk.toLong() else autoDisk

        return buildImageLoader(context, memMb, diskMb)
    }

    /** 用指定上限构建 ImageLoader（也被 CacheManager 在用户改设置后调用）。 */
    fun buildImageLoader(
        context: PlatformContext,
        memMb: Long,
        diskMb: Long,
    ): ImageLoader = ImageLoader.Builder(context)
        .crossfade(true)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .memoryCache {
            MemoryCache.Builder()
                .maxSizeBytes(memMb * 1024 * 1024L)
                // 弱引用优先：内存吃紧时 GC 能直接回收，不会 OOM
                .strongReferencesEnabled(false)
                .build()
        }
        .diskCachePolicy(CachePolicy.ENABLED)
        .diskCache {
            DiskCache.Builder()
                .maxSizeBytes(diskMb * 1024 * 1024L)
                .directory(cacheDir.resolve("coil"))
                .build()
        }
        .build()

}
