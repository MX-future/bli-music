# bli音乐（Bli Music）

基于哔哩哔哩（B 站）公开接口的 **Android 原生音乐播放器**，使用 Kotlin + Jetpack Compose + Media3 编写。
纯客户端实现，无需自建服务器；安装包约 2.2 MB。

> 非官方项目，与哔哩哔哩无任何官方关联或背书。

## 🙏 参考来源与致谢

- **本项目参考并重写了 [wood3n/biu](https://github.com/wood3n/biu)（Biu 音乐播放器，Electron 桌面版）。**
  原项目的接口调用方式、WBI 签名、Cookie 处理、音频流解析、歌词读取与播放历史上报逻辑，以及产品形态与功能设计，均参考自 wood3n/biu。本项目是在其基础上的 Android 原生（Kotlin + Compose + Media3）重写版本，特此向原作者 [@wood3n](https://github.com/wood3n) 致以诚挚感谢。
- 感谢 [SocialSisterYi/bilibili-API-collect](https://github.com/SocialSisterYi/bilibili-API-collect) 对哔哩哔哩 API 的长期收集与整理。
- 原项目以 **PolyForm Noncommercial License 1.0.0** 发布，本项目作为其衍生作品沿用同一许可证，并保留原版权声明（见 [`LICENSE`](LICENSE)）。

## ✨ 功能

- **推荐**：音乐（分区 1003）/ 鬼畜（1007）/ 流行（音乐综合榜）三个频道，新歌速递横向卡片，双列封面流，滚动到底自动加载下一页
- **搜索**：输入联想（防抖）、本地搜索历史、综合 / 最多播放 / 最新 / 最多收藏排序、「音乐区」过滤
- **音乐大咖**：热门歌手标签（点击即搜）、由音乐榜 / 分区推荐 / 新歌速递聚合出的音乐 UP 主（自动补全头像与粉丝数）、UP 主主页（资料 + 投稿列表 + 播放全部）、按关键词搜索音乐人
- **历史记录**：扫码登录后同步 B 站观看历史、观看进度与相对时间、单条删除、全部清空
- **播放**：全屏播放器（封面渐变背景、可拖动进度条、列表循环 / 单曲循环 / 随机播放、播放队列）、B 站字幕歌词（逐行高亮居中、点击跳转）、音质标签（无损 FLAC / 杜比 / 192K / 132K / 64K）、音质优先度设置（「我的 → 音质优先度」可选 无损优先 / 高品优先 / 省流优先，只影响音频流选择、不下载视频流）
- **状态栏胶囊（流体云 / 灵动岛）与系统媒体控制**：媒体会话携带标题、歌手与封面位图，播放时状态栏顶部胶囊显示封面与律动——ColorOS 16+ 的流体云已实测，小米超级岛、vivo 原子岛、荣耀灵动胶囊等同样读取系统媒体会话、理论可用但未在真机验证；锁屏 / 通知栏 / 控制中心媒体卡片同步展示；展开面板、锁屏与蓝牙设备支持上一曲 / 下一曲 / 暂停切换；点击胶囊或媒体卡片直达全屏播放器；「我的」页提供「通知与流体云 / 灵动岛」入口一键查看 / 开启通知权限
- **稳定性**：候选音源依次切换 → 强制刷新解析重试 → 自动下一首；队列与播放位置持久化；Media3 后台播放 + 通知栏控制；播放时写入 B 站历史（可在「我的」中关闭）
- **其他**：扫码登录（Cookie 仅保存在本机）、收藏夹、稍后再看、深色主题

## 🛠 技术栈

| 模块 | 选型 |
| --- | --- |
| 语言 / UI | Kotlin 2.2、Jetpack Compose（Material 3） |
| 播放 | AndroidX Media3（ExoPlayer + MediaSessionService） |
| 网络 | OkHttp 4、kotlinx.serialization |
| 图片 | 自研 `ImgLoader`（OkHttp + 内存 LruCache + 磁盘缓存 + 降采样 RGB_565） |
| 图标 | 自绘 `BiuIcons` 矢量图标 + 少量 Material 核心图标 |
| 二维码 | ZXing core（仅用于生成登录二维码） |

设计要点：

- 进程内单例 `PlayerController` 直接操作 `PlaybackService` 中的 ExoPlayer，避免 `MediaController` 异步连接的竞态；
- 每个 `MediaItem` 都附带完整的 `MediaMetadata`（标题 / 歌手 / 专辑 / 封面 JPEG 字节 `artworkData`），由 Media3 的 `MediaSession` 同步给系统：各系统的状态栏胶囊（如 ColorOS 流体云）、锁屏封面与系统媒体卡片只读取媒体会话中的位图封面，不主动加载图片 URL；
- 播放队列由 `PlayerController` 自行维护（ExoPlayer 内始终只有当前一首），通过 `ForwardingPlayer` 包装的会话播放器向 `MediaSession` 显式声明上一曲 / 下一曲能力，并把系统下发的切歌命令转回 `PlayerController.next() / prev()`：单曲时间线且未开启循环时 ExoPlayer 不会声明 `COMMAND_SEEK_TO_NEXT`，媒体会话的 `PlaybackState` 会缺少 `ACTION_SKIP_TO_NEXT`，系统媒体控件（如状态栏胶囊展开面板）就只会显示「上一曲」而缺少「下一曲」；
- `DefaultDataSource` 按 scheme 分流：http/https 走注入 Referer / UA 的 `DefaultHttpDataSource`，本地 file/content 走默认数据源；
- 接口签名（WBI）、设备指纹（buvid3/4、bili_ticket）、Cookie 持久化全部在客户端完成（`core/Net.kt`）；
- Release 开启 R8 代码压缩与资源裁剪，仅保留 `arm64-v8a`，APK 约 2.2 MB。

## 📦 构建

环境要求：JDK 17、Android SDK（compileSdk / targetSdk 36）、Gradle 8.14（或使用 Android Studio 打开工程自动同步）。

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
gradle assembleRelease
```

产物位于 `app/build/outputs/apk/release/app-release.apk`。

> 仓库不包含签名密钥（`keystore/` 已被 `.gitignore` 忽略），直接构建 release 会使用 debug 签名或需要你在 `app/build.gradle.kts` 中配置自己的签名。

## 📱 安装与使用

- 系统要求：Android 8.0+（minSdk 26），仅支持 64 位 ARM 设备
- 安装后打开即可浏览推荐与搜索；点击「我的 → 登录」使用 B 站手机客户端扫码登录，可同步历史记录、收藏夹与稍后再看
- 首次播放若遇到音源失效，应用会自动切换候选音源或重试；未登录时部分高码率 / 无损音源可能无法获取，会自动降级
- **要在状态栏胶囊（流体云 / 灵动岛）显示播放内容，需要允许应用发送通知**：首次启动会请求通知权限，若曾拒绝，可到「我的 → 通知与流体云 / 灵动岛」一键前往开启；ColorOS 在应用处于前台时会隐藏胶囊，回到桌面或其他应用即可看到
- **音质优先度**：「我的 → 音质优先度」可选 无损优先（FLAC > 杜比 > 192K，默认）/ 高品优先（杜比 > 192K，跳过无损）/ 省流优先（优先 64K AAC），只影响从 DASH 清单里选哪条音频流，切换后对新播放的歌曲生效

## ⚠️ 已知限制

- 歌词来源于 B 站视频字幕，部分视频没有歌词
- 「音乐大咖」中的 UP 主列表由榜单与推荐数据聚合而来，并非官方分类
- 未登录状态下无法同步历史记录、收藏夹与稍后再看
- 部分音源清晰度需要登录或大会员权限，以 B 站实际返回为准
- 状态栏胶囊由系统根据系统媒体会话渲染，外观与展开交互由系统决定：ColorOS 16+ 的流体云已实测（封面、律动、上一曲 / 下一曲、点击直达播放器）；小米超级岛、vivo 原子岛、荣耀灵动胶囊等同样基于标准媒体会话，理论可用但未在真机验证；不支持胶囊的系统上表现为标准的媒体通知 / 锁屏播放器，通知栏与锁屏的封面、切歌在所有系统上均可用；华为 HarmonyOS 的实况窗需要厂商 SDK 接入，不在支持范围

## ⚖️ 免责声明

- 本项目仅供学习与研究使用，禁止任何形式的商业用途（详见 [`LICENSE`](LICENSE)）。
- 本项目与哔哩哔哩无任何官方关联或背书，涉及的名称与商标归其权利人所有。
- 数据来源于用户调用的公开接口与个人账户授权；使用时需遵守哔哩哔哩的《用户协议》《社区规则》及相关法律法规。
- 禁止绕过登录 / 会员权限、DRM / 加密措施，或进行批量爬取等违反平台规则的行为。

## 📄 许可证

[PolyForm Noncommercial License 1.0.0](LICENSE)（SPDX：`PolyForm-Noncommercial-1.0.0`），保留原项目版权声明：`Copyright (c) 2022–2025 wood3n`。
