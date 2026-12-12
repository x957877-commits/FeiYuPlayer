# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }
-dontwarn org.slf4j.**
# 洛雪音源运行桥：@JavascriptInterface 方法不能被混淆/移除
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.rcmiku.music.data.LxWebRuntime$Bridge { *; }
-keep class com.rcmiku.music.data.MusicSource { *; }
-keep class com.rcmiku.music.data.MusicSourceStore { *; }

# ncmapi 会通过 Class.forName("com.rcmiku.music.BuildConfig") 反射读取 DEBUG，
# 必须保留，否则被 R8 移除后反射失败。
-keep class com.rcmiku.music.BuildConfig { *; }
-keep class com.rcmiku.music.data.** { *; }

# ══════════════════════════════════════════════════════════════
# kotlinx.serialization —— R8 混淆必需（否则运行时报
# "Serializer for class 'X' is not found" → 直接闪退）
# ══════════════════════════════════════════════════════════════
# 关键：必须保留注解。kotlinx.serialization 自带的 consumer 规则用的是
#   -if @kotlinx.serialization.Serializable class **
# 一旦 R8 把 @Serializable 注解属性删掉，这些条件就永远匹配不上，
# 序列化器会被当作死代码删除 → 启动时反序列化登录 Cookie / 歌单就闪退。
-keepattributes *Annotation*
-keepattributes RuntimeVisibleAnnotations, RuntimeInvisibleAnnotations
-keepattributes RuntimeVisibleParameterAnnotations, RuntimeInvisibleParameterAnnotations
-keepattributes InnerClasses, Signature, EnclosingMethod
# 保留行号，方便以后看崩溃日志
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# 序列化器本体与 Companion 一律保留
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class ** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers @kotlinx.serialization.Serializable class * {
    static **$Companion Companion;
    static ** Companion;
}
-if @kotlinx.serialization.Serializable class **
-keep class <1>$$serializer { *; }
-dontwarn kotlinx.serialization.**

# ══════════════════════════════════════════════════════════════
# Media3 / PlaybackService
# ══════════════════════════════════════════════════════════════
# PlaybackService 在 Manifest 里用 <intent-filter> 注册、exported=true，
# 由系统通过反射实例化。R8 看不到静态调用点，会把它当死代码删掉 ——
# 后果是「通知栏媒体控件点了没反应 / 系统找不到播放服务」。
-keep class com.rcmiku.music.playback.PlaybackService { *; }
-keep class androidx.media3.session.MediaSessionService { *; }
-keep class androidx.media3.session.MediaLibraryService { *; }
-keep class * extends androidx.media3.session.MediaSessionService { *; }
# Media3 的 SessionCommand / Bundle 传递依赖字段名（反射读写）
-keepclassmembers class androidx.media3.session.** { *; }
-dontwarn androidx.media3.**

# ══════════════════════════════════════════════════════════════
# Kotlin 协程 / 反射兜底
# ══════════════════════════════════════════════════════════════
-dontwarn kotlinx.coroutines.**
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# ══════════════════════════════════════════════════════════════
# 枚举的 values()/valueOf()（R8 有时会改写，序列化与 switch 会用到）
# ══════════════════════════════════════════════════════════════
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ══════════════════════════════════════════════════════════════
# Parcelable（Android 组件间传递，构造器需保留）
# ══════════════════════════════════════════════════════════════
-keepclassmembers class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}

# 保留 BuildConfig（ncmapi 反射读取 DEBUG，见上文；这里再兜一层）
-keep class com.rcmiku.music.BuildConfig { *; }
-keep class com.rcmiku.ncmapi.BuildConfig { *; }
