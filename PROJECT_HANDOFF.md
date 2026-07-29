# 流心播放器 HD（Android）项目交接

> 快照日期：2026-07-30
> 项目目录：/Users/sunchengyan/Documents/Codex/2026-07-27/yebingiscn-sweetvideo-https-github-com-yebingiscn/work/SweetVideo-Android
> GitHub：https://github.com/sunchengyan1991/SweetVideo-Android-HD
> Git：agent/hierarchy-ui-polish，基于 main / 3247571；通过草稿 PR 发布，未直接改写 main
> App：1.9.0-hd（versionCode 14）
> 状态：原 12 项需求已在源码中实现并通过自动化验证；当前功能代码可构建，但文件夹视觉真机验收仍有问题，只能发布为待继续修复的源码分支，不能称为正式可发布版本。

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
- 手机/平板横竖屏布局、竖屏状态栏悬浮、搜索框聚焦扩展、侧栏/弹窗毛玻璃、长按操作卡片进退场动画等已加入。
- 文件夹自定义封面没有恢复；本地视频、网盘视频、播放进度和旧离线缓存索引继续兼容。

最近一次自动化验证（2026-07-30）：

- testDebugUnitTest + assembleDebug + lintDebug：成功。
- 单元测试：15/15 通过。
- lint：0 errors，14 warnings（11 项依赖版本提示、1 项横竖屏提示、2 项图标资源提示；本轮 UI 改动没有新增源码 error）。
- APK：app/build/outputs/apk/debug/app-debug.apk
- SHA-256：549ddb2d15ef8497f0e868ed0ad9ee9dced2664cd94118aa38751702b4c6a680

## 4. 正在开发的功能

当前仅做视觉和真机回归收尾，最新状态如下：

1. 子文件夹卡片已从三层改为两层：只保留后层页签背板和前层内容袋，中间薄页已删除；比例为 1.48，背景使用预合成不透明色，内容与背景分层绘制。
2. 两层方案已通过编译，但用户最新真机验收仍认为样式有问题；后层页签轮廓、前后层间距和整体观感需要后续继续修复，不能写成已解决。
3. 文件夹与上方路径已增加少量间距。
4. 浅色侧栏已改为不透明预合成的单层卡片，深色侧栏已显式指定主题前景色；仍需后续真机持续观察白块和文字对比度。
5. 继续检查网盘清晰度标签、大列表滚动和动画在不同手机/平板上的实际效果。

本轮用户已明确同意把当前源码和本交接文档发布到 GitHub；不设置新版本号、不创建 GitHub Release、不发布正式 APK。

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
JAVA_HOME=/private/tmp/sweetvideo-jdk/openjdk@17/17.0.20/libexec/openjdk.jdk/Contents/Home ./gradlew clean testDebugUnitTest assembleDebug lintDebug
~~~

构建时会提示 Android SDK Platform-Tools 许可未接受，但不影响当前 APK、单测和 lint 构建。

## 6. 重要文件说明

| 文件 | 作用 |
| --- | --- |
| app/build.gradle.kts | 版本 1.9.0-hd / versionCode 14、依赖和 BuildConfig 注入。 |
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
| ui/PlayerScreen.kt | Media3 播放、手势、续播、播放设置和直链重试。 |
| model/LibraryFolder.kt | parentId、sortOrder 和旧数据兼容。 |
| model/VideoItem.kt | 本地/网盘统一模型、分辨率与清晰度标签。 |
| app/src/test/java/ | 队列策略 3 项、UI 状态 7 项、清晰度 5 项。 |

## 7. 已知问题

- 最新两层文件夹视觉已真机验收但仍有问题，后续必须继续修复；编译成功不等于视觉验收通过。
- 侧栏白块和深色文字已有源码修复，但尚不能据此断言所有设备均已解决。
- 当前环境没有可用 adb/模拟器；Platform-Tools 许可未接受，无法自动截图或设备回归。
- 网盘清晰度依赖远程元数据探测；网络或接口不返回宽高时可能延迟或不显示，需要继续真机观察。
- 大列表已优化，但仍应使用 100/500 个视频继续观察滚动帧率、缩略图解码和内存。
- lint 有 14 个 warning（依赖版本、横竖屏提示和图标资源）；无 error。
- 本发布分支纳入 10 个 Kotlin 改动、PROJECT_HANDOFF.md 和 2 个测试文件；outputs/ 保持未跟踪并排除在提交之外。
- main / 3247571 已包含 v1.9.0 release 合并；当前 UI、层级、清晰度和交接文档改动通过 agent/hierarchy-ui-polish 发布，不直接改写 main。
- 目前不是正式可发布状态。

## 8. 下一步要做什么

1. 新会话先读取本文件，再检查 git status 和实际 diff，不要只看 README。
2. 下一轮优先修复两层文件夹的真机视觉，不再假设当前页签曲线和层间距正确；修改前先基于最新真机截图确认 demo。
3. 安装最新 app-debug.apk，分别在浅色/深色、竖屏/横屏验证：文件夹、路径间距、侧栏白块和深色文字。
4. 回归多级文件夹导航、未选择子文件夹时隐藏视频、新建/移动速度、网盘蓝色清晰度标签和缓存后变黄色。
5. 用大量视频和 60+ 缓存任务复测滚动、杀进程恢复、并发上限、取消、重试和完整出队。
6. 修复真机反馈后再次运行完整构建、15 项单测和 lint；正式版本号、Release 和 APK 发布仍需用户另行明确同意。
7. UI 稳定后再考虑拆分 HomeScreen.kt；不要在视觉收尾期间进行大范围无关重构。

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
- 本轮仅获准发布当前源码与 PROJECT_HANDOFF.md 到 GitHub；不提交 outputs/，不创建 Release、不修改 README、不发布正式 APK。
- 保留 GPL-3.0、NOTICE、原作者“白细胞一般兵”和 QQ 群 973792610 的署名。
- 不把真机验收仍有问题的文件夹视觉描述为已完成或正式可发布。
