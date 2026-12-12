import java.util.Properties
import com.android.build.gradle.tasks.PackageAndroidArtifact

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.protobuf)
}

android {
    namespace = "com.rcmiku.music"
    compileSdk = 36

    defaultConfig {
        // 交付要求的安装包名（namespace 仍为 com.rcmiku.music，源码包结构不变）
        applicationId = "com.caiyutao.music"
        // 10.8.0：minSdk 30 → 21（Android 5.0）。
        // 所有依赖的 minSdk 都 ≤ 21（已逐个核对 AAR 的 AndroidManifest），
        // 代码里的高版本 API 也都有 Build.VERSION.SDK_INT 守卫。
        minSdk = 21
        targetSdk = 35
        // 与交付包文件名保持同步：肥鱼音乐-v10.7.0.apk ↔ versionName 10.7.0（调试包自动加 -debug 后缀）
        // 10.4.1：撤回 10.4.0 的「手表歌词」功能（该项目已放弃）。
        // 10.5.0：MIUIX 外观开始落地（自制列表/设置项 HyperOS 化）。
        // 10.6.0：MIUIX 外观大改 —— 引入自建 HyperOS 组件集（MiuixKit）与重写的播放页，
        //         设置页整页重做（实心彩色图标块 + 分组白卡 + 内缩发丝线 + HyperOS 开关）。
        // 10.6.1：修复 MIUIX 播放页背景模糊失效（云端把它换成了纯渐变）；
        //         歌曲菜单把「音乐卡片」提到最上，「歌曲评论」下移。
        // 10.6.2：内置「星海音乐源」（assets/builtin_music_source.js），
        //         首次启动自动装入并启用，用户无需手动导入。
        // 10.7.0：适配横屏与平板 ——
        //         手机横屏：播放页封面改为受高度约束，内容可滚动，控件不再被挤出屏幕；
        //         平板/大屏：新增左侧导航边栏取代底部导航（内容区自动让位），
        //                   并在设置里提供「平板 / 大屏布局」三态开关（自动 / 强制开 / 强制关）。
        // 10.7.1：横屏播放页右栏改为滚动歌词（左封面 + 右歌词），控件压到底部；
        //         侧边栏在播放页隐藏（之前会一直挂着）。
        // 10.7.2：MD3 原版与大色块播放页也适配横屏 ——
        //         封面改为按高度约束（原来按屏宽/固定值，横屏会撑满把内容挤出屏幕），
        //         并加可滚动兜底保证矮横屏也能摸到全部控件。
        // 10.7.3：MD3 原版与大色块播放页真正改成横屏左右双栏（此前只是缩小封面，
        //         控件仍会溢出屏幕）。左栏封面+歌名，右栏进度+控件。
        // 10.7.4：电视端适配 —— Manifest 声明无触摸屏/leanback 与电视桌面入口；
        //         新增 D-pad 焦点系统（列表整行高亮、侧边导航可聚焦、遥控器播放/返回键），
        //         设置里提供「电视 / 遥控器布局」三态开关。
        versionCode = 15
        versionName = "0.0.15"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // ── 签名配置 ──
    // 密码等敏感信息**不写在源码里**，只从 local.properties 读取
    //（该文件在 .gitignore 中，不会被提交）。
    // 覆盖优先级：-P 命令行参数 > local.properties > 空值
    val localProps = Properties()
    rootProject.file("local.properties").takeIf { it.exists() }?.let { f ->
        f.inputStream().use { localProps.load(it) }
    }
    fun secret(key: String, fallback: String = ""): String =
        providers.gradleProperty(key).getOrNull()
            ?: localProps.getProperty(key)
            ?: fallback

    signingConfigs {
        register("release") {
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
            enableV4Signing = true
            storeFile = rootProject.file(secret("JETMELO_STORE_FILE", "release.keystore"))
            storePassword = secret("JETMELO_STORE_PASSWORD")
            keyAlias = secret("JETMELO_KEY_ALIAS", "jetmelo")
            keyPassword = secret("JETMELO_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            // 注意：R8 压缩在本构建环境内存不足会偶发失败（OOM），
            // 为保证可交付暂时关闭；在你的开发机上把下面两行改成 true 即可获得更小体积。
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            // 交付包名 肥鱼音乐-v10.7.0-debug.apk ↔ versionName 10.7.0-debug，保持一一对应
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
        // ★ 核心库脱糖（core library desugaring）
        //   作用：把 Java 8+ 的 API（Map.putIfAbsent / Collection.removeIf /
        //   URLConnection.getContentLengthLong / java.time 等）在构建期替换成
        //   兼容实现，让它们在 Android 5.0（API 21）上也能用。
        //
        //   为什么必须开：minSdk 降到 21 后，这些 Java 8 默认方法在旧系统上
        //   会抛 NoSuchMethodError —— 表现就是「启动瞬间闪退」。
        //   光靠手写等价代码容易漏（本项目在 ncmapi 模块漏了 13 处），
        //   开了脱糖后即使漏写也不会崩。
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "21"
    }

    buildFeatures {
        compose = true
        // 关于页展示版本号需要生成 BuildConfig
        buildConfig = true
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/*.version", // https://stackoverflow.com/a/58956288
                "META-INF/**/LICENSE.txt",
                "DebugProbesKt.bin", // https://github.com/Kotlin/kotlinx.coroutines?tab=readme-ov-file#avoiding-including-the-debug-infrastructure-in-the-resulting-apk
                "kotlin-tooling-metadata.json"
            )
            pickFirsts += "META-INF/androidx.compose.ui_ui.version" // For Layout Inspector
        }
    }

    // https://stackoverflow.com/a/77745844
    tasks.withType<PackageAndroidArtifact> {
        doFirst { appMetadata.asFile.orNull?.writeText("") }
    }
}

protobuf {
    protoc {
        artifact = "com.google.protobuf:protoc:4.29.1"
    }
    generateProtoTasks {
        all().forEach { task ->
            task.builtins {
                register("java") {
                    option("lite")
                }
                register("kotlin") {
                    option("lite")
                }
            }
        }
    }
}


dependencies {
    // 脱糖库：与 isCoreLibraryDesugaringEnabled 配套
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation(libs.zxing.core)
    implementation(libs.jaudiotagger)
    implementation(libs.haze)


    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.core)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.datastore)
    implementation(libs.datastore.preferences)
    implementation(libs.protobuf.kotlin.lite)
    implementation(libs.media3)
    implementation(libs.media3.session)
    implementation(libs.hilt.android)
    implementation(libs.androidx.hilt.navigation.compose)
    ksp(libs.hilt.compiler)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.ktor.serialization.json)
    implementation(libs.androidx.paging.runtime.ktx)
    implementation(libs.androidx.paging.compose)
    implementation(libs.kotlinx.datetime)
    implementation(libs.reorderable)
    implementation(project(":ncmapi"))
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}