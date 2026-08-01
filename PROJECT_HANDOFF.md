# 流心播放器 HD（Android）项目交接

> 快照日期：2026-08-01
> 项目目录：/Users/sunchengyan/Documents/Codex/2026-07-27/yebingiscn-sweetvideo-https-github-com-yebingiscn/work/SweetVideo-Android
> GitHub：https://github.com/sunchengyan1991/SweetVideo-Android-HD
> Git：已发布基线为 `main` / `bb3ed41`；当前发布分支为 `codex/cloud-thumbnail-fix`，待提交、推送并合并到 `main`
> App：1.9.2-hd（versionCode 16）
> 发布：已发布 GitHub Release `v1.9.1`；本轮待创建正式 `v1.9.2` Release，并上传 `SweetVideo-HD-v1.9.2.apk`
> 状态：本轮已由用户确认发布。旧网盘数据迁移、播放与流畅度修复、侧栏默认折叠、网盘清晰度补测和网盘音频挂载均已完成；构建通过后发布。

## 1. 项目目标

复刻并持续优化鸿蒙版 SweetVideo 的 Android 手机/平板播放器，服务本地课程视频和百度网盘挂载播放。重点保持鸿蒙版的高密度布局、顺滑动画、横竖屏适配、播放进度续播、可靠离线缓存，并兼容已有用户数据。

## 2. 当前目录结构

~~~text
SweetVideo-Android/
├── app/
│   ├── build.gradle.kts                 # 版本与依赖
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/cn/yebing/sweetvideo/android/
│       │   │   ├── MainActivity.kt
│       │   │   ├── SweetVideoViewModel.kt
│       │   │   ├── cloud/baidu/         # OAuth、目录和直链
│       │   │   ├── data/                # 视频库、缓存队列和进度
│       │   │   ├── model/               # 视频与文件夹模型
│       │   │   └── ui/                  # 首页、播放器、网盘、主题
│       │   └── res/
│       └── test/java/                    # 队列、层级、清晰度测试
├── docs/screenshots/
├── dist/                                 # 历史构建文件
├── outputs/                              # 用户 APK，未跟踪，禁止删除
├── PROJECT_HANDOFF.md                    # 本文件，随源码分支维护
├── README.md
└── local.properties.example
~~~

## 3. 已完成的功能

- 本地视频/音频、系统媒体库、下载目录和整文件夹递归导入；视频搜索、排序、多选、重命名、移动、删除、字幕、详情和外部播放器。
- 多级文件夹创建、重命名、移动、删除；长按修改窗口中“向上移动/向下移动”并持久化顺序，旧数据自动迁移；新建和移动采用乐观更新，响应速度已优化。
- Media3 播放、续播、播放列表、倍速、比例、循环、锁定、画中画入口、手势亮度/音量、双击快进/快退和本地 TS 跳转优化。
- 百度网盘授权、目录浏览、当前目录全选、递归导入文件夹、保留目录结构、取消扫描、在线播放、直链失效重试、缩略图、进度和离线播放。
- 应用级持久缓存队列：并发 1/3/5/10/15/20、排队、重启恢复、断点续传、超时自愈、失败重试、批量取消；缓存页拆分“已缓存/缓存中”。
- 原交接中的 12 项已实现：大列表优化、文件夹顺序、沉浸系统栏、竖屏抽屉、滚动隐藏顶部栏、网盘全选/递归导入、缓存恢复/管理、选中文件夹恢复、可配置并发和队列卡死修复。
- 视频列表使用稳定键、受限缩略图解码、内存缓存和解码并发控制；大量视频滚动较旧版明显改善。
- 文件夹层级已同步到侧栏和主列表：父文件夹显示子文件夹，未选择子文件夹时不显示其视频；支持路径返回。
- 清晰度标签：本地及已缓存网盘视频为黄色，联网网盘视频为蓝色；远程媒体信息探测限制为 3 并发。
- 侧栏子文件夹默认折叠，仅显示一级文件夹；点击文件夹后只展开当前文件夹所在路径，避免多个分支持续占满侧栏。
- 网盘清晰度探测改为公平分批，只记录实际发起探测的文件；文件名中包含 720P/1080P/2K/4K 等信息时可直接补全标签，避免后续文件被永久跳过。
- 百度网盘挂载已支持常用音频格式：MP3、M4A、AAC、FLAC、WAV、OGG/OGA、Opus、AMR/3GA、AC3/EC3；支持单选、全选、递归文件夹导入、在线播放及离线缓存。
- 旧版快速快照会自动失效并从原始播放列表、文件夹和进度数据安全重建，使升级前挂载的网盘视频进入新版播放与拖动逻辑；不会删除源文件、缓存或播放进度。
- 流畅度优化包括侧栏树与子孙视频数量一次性计算、关键筛选结果缓存、抽屉全屏实时模糊移除、操作层模糊减轻，以及缓存状态未改变尺寸时复用原视频列表，减少大列表重组。
- 手机/平板横竖屏布局、竖屏状态栏悬浮、搜索框聚焦扩展、侧栏/弹窗毛玻璃、长按操作卡片进退场动画等已加入。
- 文件夹自定义封面没有恢复；本地视频、网盘视频、播放进度和旧离线缓存索引继续兼容。

最近一次完整自动化验证（2026-08-01，v1.9.2 发布构建）：

- `clean testDebugUnitTest assembleDebug lintDebug assembleRelease`：成功，102 个任务完成。
- 单元测试：58/58 通过，包括网盘真实拖动/续播、手势、旧快照迁移、侧栏折叠与计数、清晰度补测、音频格式识别、封面和搜索状态测试。
- lint：0 errors，15 warnings（依赖版本、横竖屏和图标资源提示；本轮改动没有新增源码 error）。
- Debug APK：`outputs/SweetVideo-HD-v1.9.2.apk`
- APK SHA-256：`8d9508c4626aa54dc4f7f22ac4e8d093a58d68da2aff1efc34b61d2538feb3bd`
- APK 签名验证：v2 签名有效；SHA-256 指纹为 `33:E3:0A:01:1D:9F:80:FA:D3:40:AA:64:96:F2:E2:AC:BB:FD:11:95:69:AD:9B:31:11:FC:DC:6B:E6:9D:59:04`，与 v1.9.0 正式附件一致，可覆盖升级。
- `app-release-unsigned.apk` 构建成功但没有签名，不能作为对外安装包；正式 Release 使用上述已签名 Debug APK。

## 4. v1.9.2 发布内容与验收边界

1. 文件夹卡片采用两层结构，已移除导致白色方块的覆盖层和设备相关硬件阴影；前层底部全宽贴合，页签、玻璃质感和圆角阴影继续由 Compose 绘制。
2. 侧栏层级、父子文件夹导航、选中态、文件夹计数和清晰度标签已同步优化；`outputs/` 始终保持未跟踪，不进入源码提交。
3. 未缓存网盘视频改为直接 HTTP 数据源，避免复用不完整缓存片段；新增待处理拖动目标、静默回零识别和恢复重试，覆盖拖动后回到 0 的场景。
4. 手机端已由用户验收通过。平板旧设备此前仍出现未缓存网盘视频拖动后回到 0；最新修复已通过自动化测试，但尚待用户更换平板设备后完成真机回归。
5. 本轮已获用户明确授权：更新版本为 1.9.2、合并到 GitHub `main`、创建正式 `v1.9.2` Release 并上传 APK。
6. 发布前必须运行完整构建并校验 APK 签名；`outputs/` 只存放安装包，不进入源码提交。

## 5. 关键技术栈

- Kotlin 2.0.21、Java 17、Gradle 8.x、Android Gradle Plugin 8.7.3。
- Android SDK 35，minSdk 26，targetSdk 35。
- Jetpack Compose + Material 3、Lifecycle、StateFlow、Coroutines。
- AndroidX Media3 ExoPlayer 1.6.1。
- Storage Access Framework、DocumentFile、MediaStore。
- Android DownloadManager + 应用级持久任务队列。
- SharedPreferences + JSON：视频库、文件夹、进度、快照、缓存任务和兼容迁移。
- 百度网盘 OAuth/Open API；令牌由 Android Keystore 加密保存。

本机已验证命令：

~~~bash
JAVA_HOME=/private/tmp/sweetvideo-jdk/openjdk@17/17.0.20/libexec/openjdk.jdk/Contents/Home ./gradlew clean testDebugUnitTest assembleDebug lintDebug assembleRelease
~~~

构建时会提示 Android SDK Platform-Tools 许可未接受，但不影响当前 APK、单测和 lint 构建。

## 6. 重要文件说明

| 文件 | 作用 |
| --- | --- |
| app/build.gradle.kts | 版本 1.9.1-hd / versionCode 15、依赖和 BuildConfig 注入。 |
| MainActivity.kt | Activity、文件选择器、主页/播放器切换、系统栏。 |
| SweetVideoViewModel.kt | 全局状态、层级文件夹、乐观更新、网盘元数据、缓存业务编排。 |
| data/VideoRepository.kt | 本地/网盘视频、文件夹顺序、进度、快照及旧数据迁移。 |
| data/OfflineCacheManager.kt | 持久缓存状态机、DownloadManager 协调、恢复、重试、超时、索引和文件操作。 |
| data/OfflineCacheQueuePolicy.kt | 缓存并发槽和出队策略；有 80 任务测试。 |
| data/OfflineCacheQueueReceiver.kt | 系统事件后唤醒缓存队列。 |
| cloud/baidu/BaiduNetdiskClient.kt | 网盘分页、递归导入支持、直链与媒体元数据。 |
| cloud/baidu/BaiduSessionStore.kt | Keystore 加密令牌；禁止改成明文。 |
| ui/BaiduCloudPicker.kt | 网盘登录、目录、多选、全选、递归扫描和取消。 |
| ui/HomeScreen.kt | 首页、侧栏、搜索、文件夹层级、视频列表、设置和缓存页；当前约 3750 行，是 UI 收尾主入口。 |
| ui/GlassDialog.kt | 普通弹窗、长按预览/操作卡片、玻璃样式和进退场动画。 |
| ui/PlayerScreen.kt | Media3 播放、手势、续播、播放设置、网盘直连数据源和拖动回零恢复。 |
| model/LibraryFolder.kt | parentId、sortOrder 和旧数据兼容。 |
| model/VideoItem.kt | 本地/网盘统一模型、分辨率与清晰度标签。 |
| app/src/test/java/ | 队列策略 3 项、UI 状态 7 项、清晰度 5 项、网盘拖动恢复 6 项。 |

## 7. 已知问题

- 手机端文件夹样式和整体功能已验收通过；平板文件夹视觉需要在用户的新设备上继续观察，不能仅凭自动化构建断言所有厂商设备一致。
- 平板旧设备上，未缓存网盘视频拖动进度后仍曾回到 0。v1.9.1 已加入直连 HTTP、静默回零识别和恢复重试，但最新代码尚待新平板真机复测。
- 当前环境没有可用 adb/模拟器；Platform-Tools 许可未接受，无法自动截图或设备回归。
- 网盘清晰度依赖远程元数据探测；网络或接口不返回宽高时可能延迟或不显示，需要继续真机观察。
- 音频文件没有视频分辨率，因此不会显示 720P/1080P 等清晰度标签；列表使用音符占位图，这是预期行为。
- 大列表已优化，但仍应使用 100/500 个视频继续观察滚动帧率、缩略图解码和内存。
- lint 有 14 个 warning（依赖版本、横竖屏提示和图标资源）；无 error。
- `app-release-unsigned.apk` 未配置正式签名；GitHub Release 使用与 v1.9.0 同一 Debug 签名的可升级 APK。后续若引入正式 keystore，必须先规划签名迁移，不能直接替换导致现有用户无法升级。
- `outputs/` 保持未跟踪并排除在源码提交之外。

## 8. 下一步要做什么

1. 新会话先读取本文件，再检查 git status 和实际 diff，不要只看 README。
2. 用户更换平板后，优先安装 `SweetVideo-HD-v1.9.1.apk`，测试未缓存网盘视频：播放 30 秒后拖到中后段，连续拖动两次，确认不会回到 0，并观察直链刷新后的恢复位置。
3. 在同一平板分别以浅色/深色、横屏/竖屏验证文件夹页签、左右底角、侧栏白块、文字对比度和点击区域。
4. 回归多级文件夹导航、未选择子文件夹时隐藏视频、新建/移动速度、网盘蓝色清晰度标签和缓存后变黄色。
5. 用大量视频和 60+ 缓存任务复测滚动、杀进程恢复、并发上限、取消、重试和完整出队。
6. 若平板仍回到 0，采集设备型号、Android 版本、视频格式/大小和拖动目标时间，并增加 Media3 事件日志；不要再只调整 UI 进度条显示。
7. 后续修改再次运行完整构建、58 项单测和 lint；UI 稳定后再考虑拆分 `HomeScreen.kt`，不要在真机收尾期间做无关重构。
8. 安装 v5 候选后验证侧栏启动时只显示一级文件夹，依次点击一级/二级文件夹时只展开当前路径；返回首页后应恢复折叠。
9. 在同一网盘目录验证所有视频清晰度标签会逐步补全，并分别挂载 MP3、M4A、FLAC、WAV 测试播放、进度记忆、拖动与离线缓存。

## 9. 不能改动 / 需要注意的约束

- 不恢复文件夹自定义封面。
- 不加入播放器自身账号系统；百度 OAuth 只用于网盘授权。
- 不提交 AppSecret、访问令牌、账号、local.properties 或其他本机敏感配置。
- AppKey 继续通过 local.properties → BuildConfig 注入；令牌继续用 Keystore 加密。
- 必须保持本地视频、网盘视频、播放进度、文件夹、旧离线缓存索引和任务数据兼容。
- 已缓存视频在退出/切换百度账号后仍必须可播放；移动缓存文件必须同步更新索引。
- 删除缓存只能删本地缓存文件，不能删播放列表记录或网盘源文件。
- 保持 Android 8.0+（API 26），不要随意提高 minSdk。
- 不要恢复拖动文件夹排序；当前交互是长按文件夹后使用“向上移动/向下移动”。
- 不删除或清空 outputs/、dist/、PROJECT_HANDOFF.md、local.properties 和其他现有用户文件。
- 不执行 git reset --hard、checkout 丢改动、清理未跟踪文件等破坏性操作。
- v1.9.1 已获准正式发布；仍不提交 `outputs/`、不修改 README。Release 附件从本地 `outputs/SweetVideo-HD-v1.9.1.apk` 单独上传。
- 保留 GPL-3.0、NOTICE、原作者“白细胞一般兵”和 QQ 群 973792610 的署名。
- 发布说明和后续交接必须保留“手机已验收、平板新设备待复测”的事实边界。
