# 肥鱼音乐 10.3.9 · 源码包说明

## 一、目录结构

```
JetMelo-10.3.9/
├── app/                 # 主应用模块（UI、播放、设置、下载等）
│   ├── src/main/java/com/rcmiku/music/
│   ├── src/main/res/
│   ├── proguard-rules.pro     # ★ R8 混淆规则（已补全，见下文）
│   └── build.gradle.kts
├── ncmapi/              # 网易云接口模块（加密、评论、歌手、私信接口等）
├── gradle/              # Gradle Wrapper
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
└── release.keystore     # 签名密钥（构建 Release 包需要）
```

## 二、环境要求

| 项目 | 要求 |
|---|---|
| JDK | 21 |
| Android SDK | compileSdk 36（platforms;android-36） |
| Gradle | 用自带 wrapper 即可（`./gradlew`） |

`local.properties` 里的 `sdk.dir` 改成你自己机器上的 Android SDK 路径。

## 三、构建命令

```bash
# 常规包（未混淆，体积约 36MB，稳定）
./gradlew :app:assembleRelease

# Debug 测试包（applicationId 自动追加 .debug）
./gradlew :app:assembleDebug

# Debug 产物位置
app/build/outputs/apk/debug/app-debug.apk

# Release 产物位置
app/build/outputs/apk/release/app-release.apk
```

## 四、关于 R8 混淆（重要）

`app/build.gradle.kts` 的 release 配置中：

```kotlin
isMinifyEnabled = false      # 改成 true 即可开启 R8 混淆
isShrinkResources = false    # 改成 true 开启资源压缩
```

**开启 R8 时务必保留已补全的 `app/proguard-rules.pro`**，其中有两条是关键：

1. `-keepattributes *Annotation*` + 注解相关属性
   —— kotlinx.serialization 的 consumer 规则用 `-if @Serializable class **` 触发，
   R8 若删掉注解属性，这些条件永不匹配 → 序列化器被当死代码删除 → **启动闪退**。

2. `$$serializer` / `KSerializer serializer(...)` 保留规则

> 代码里所有序列化调用都已改成**显式传入 serializer**
> （如 `json.decodeFromString(Song.serializer(), text)`），
> 不再依赖运行时反射，因此即使规则有疏漏也不会崩。

## 五、签名

| 项 | 值 |
|---|---|
| 密钥文件 | `release.keystore`（与 `/workspace/桃喵音乐-签名密钥.jks` 相同文件） |
| 别名 | `jetmelo` |
| 密钥库密码 | 见 `local.properties`（不入库） |
| 密钥密码 | 见 `local.properties`（不入库） |
| 证书 SHA-256 | `74924eeac6268d29479604462c6fa61bc42dc3029b4951cfa39a72626262d9a4` |

⚠️ **务必长期备份密钥**：丢失后无法再给已安装用户推送更新（只能换包名重发）。

> 密码不写在本仓库里。构建前请在项目根目录创建 `local.properties`
> （已在 `.gitignore` 中），填入 `JETMELO_STORE_FILE` /
> `JETMELO_STORE_PASSWORD` / `JETMELO_KEY_ALIAS` / `JETMELO_KEY_PASSWORD` 四项。
> 也可用 `-PJETMELO_STORE_PASSWORD=...` 命令行传入，优先级更高。

## 六、基本配置

| 项 | 值 |
|---|---|
| 应用名 | 肥鱼音乐 |
| 包名 | `com.caiyutao.music` |
| namespace | `com.rcmiku.music` |
| minSdk | 30（Android 11） |
| targetSdk | 35 |

## 七、已实现的主要功能

- 洛雪 `globalThis.lx` 事件式 JS 音源（隐藏 WebView 注入 + HTTP 桥接），支持导入 `.js` 音源
- VIP / 付费歌曲 20 秒超时、免费歌曲 8 秒超时，自动回退网易云
- 播放页两种样式：原版 Material 3 / **大色块（封面模糊背景）**
- **莫奈取色**：从封面提取主色用于播放页与歌词页，设置里可开关
  （关闭后回主题色，**背景模糊保留**）
- 歌词页（当前行跟随取色、非当前行虚化可开关）
- 评论：读取 + 发送 + 回复 + 点赞 + 查看楼中楼
- 歌手主页：头像 / 简介 / 热门歌曲 / 专辑 / 关注
- 下载：`Download/FYMusic`，通知栏进度，封面歌词离线可用
- **下载管理**（设置 → 下载管理）：任务进度可见、取消进行中下载、失败一键重试、
  清除已结束任务、显示每首与总占用空间、一键清空全部下载
- **缓存管理**（设置 → 缓存管理）：分别查看并清理图片缓存（Coil 磁盘缓存）、
  临时缓存、音源直链缓存；已下载歌曲不计入其中，避免误删
- **本地听歌记录**：实际播放累计 30 秒后写入本机 protobuf DataStore（含来源、VIP 标记、
  听歌时长、时间），保留最近 1000 次，不上传网易云
- **听歌排行合并音源播放**（个人中心 → 听歌排行）：页内新增「显示音源播放」开关，
  打开后把本机音源播放次数并入排行（云端排行拿不到这些记录），
  并单列「仅音源播放」区块；每首歌显示合并后的总次数与其中音源次数
- **接口层补齐**（ncmapi，原先两个方法恒 `throw NotImplementedError`）：
  - `AccountApi.checkMusic(songId, br)`：`/weapi/song/enhance/player/url`，
    按 `code == 200 && data[0].code == 200` 判定可播放，返回
    `CheckMusicResult(success, message)`（不可播放时 message 为「亲爱的,暂无版权」）
  - `AccountApi.favoriteSongLikeChange(userId)`：`/weapi/song/like/get`，
    返回已红心歌曲的 `FavoriteSongResponse.ids`
  两者目前只补齐了接口本身，尚未在界面里调用
- **底栏磨砂玻璃**（设置 → 底栏磨砂玻璃，仅「悬浮胶囊」模式生效）：
  主胶囊、右侧搜索球、**以及迷你播放条**都改为半透明渐变蒙层（`FrostedSurface`），
  三者共用同一个开关，观感统一。**非真·背景模糊** ——
  设备/最低版本为 API 30，而 `Modifier.blur` 与窗口级 `setBackgroundBlurRadius`
  都需 API 31+，实时模糊身后滚动内容只能离屏渲染，会明显掉帧。默认关闭（实心表面）。
- **修复：榜单页封面不显示**（探索 → 排行榜 → 箭头进入的榜单列表页）。
  根因：`/api/toplist` 返回的封面字段是 `coverImgUrl`，实测**没有** `picUrl`（undefined），
  而 `ListScreen` 原先只读 `it.picUrl` → 封面恒为空。现改用模型的
  `cover` 属性（`coverImgUrl ?: picUrl ?: ""`），与 `Item.kt` 等页面的取值方式统一。
- 上一首 / 下一首预解析、启动预热、WebView 空闲自动暂停
