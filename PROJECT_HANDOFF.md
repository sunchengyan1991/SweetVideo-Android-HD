# 流心播放器 HD（Android）项目交接

> 快照日期：2026-08-06
> 项目目录：/Users/sunchengyan/Documents/Codex/2026-07-27/yebingiscn-sweetvideo-https-github-com-yebingiscn/work/SweetVideo-Android
> GitHub：https://github.com/sunchengyan1991/SweetVideo-Android-HD
> Git：`codex/aliyun-webdav` 已通过 PR #6 合并到 `main`（`a942ecf`）
> App：1.10.0-hd（versionCode 17）
> 发布：GitHub Release [`v1.10.0`](https://github.com/sunchengyan1991/SweetVideo-Android-HD/releases/tag/v1.10.0)，附件 `SweetVideo-HD-v1.10.0.apk`
> 状态：阿里云盘功能、缓存速度优化已由用户真机验收通过；v1.10.0 已完成完整构建、签名校验、源码合并和正式 Release 发布。

## 1. 项目目标

复刻并持续优化鸿蒙版 SweetVideo 的 Android 手机/平板播放器，服务本地课程视频、百度网盘及阿里云盘挂载播放。重点保持鸿蒙版的高密度布局、顺滑动画、横竖屏适配、播放进度续播、可靠离线缓存，并兼容已有用户数据。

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
│       │   │   ├── cloud/webdav/        # OpenList/AList 账号、目录和文件地址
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

阿里云盘功能（2026-08-06，已真机验收，待 v1.10.0 正式发布）：

- 用户只需在 SweetVideo 内点击“授权并连接”，通过阿里云盘官方页面登录/扫码；不需要开发者账号、不需要另装或配置 OpenList/AList、不需要填写 WebDAV 地址/账号/密码。
- 应用内嵌裁剪版 OpenList v4.2.4，仅监听 `127.0.0.1`，只启用阿里云盘开放平台驱动、管理 API 和 WebDAV；S3、FTP、SFTP、MCP、网页管理前端和无关网盘驱动均不启用或不编入。
- 用户已明确同意使用 OpenList 社区公共服务 `api.oplist.org` 完成阿里云盘登录和令牌续期。授权页会再次向每位实际使用者展示该说明；不抓取 Cookie，不在 APK 中内置他人的 Client Secret。
- 内置媒体账号只有 WebDAV 读取权限，没有上传、删除、重命名、移动或复制权限；Android 网络安全策略只允许本机回环地址使用 HTTP，对外网络继续禁止明文传输。
- 本机 WebDAV 随机账号密码使用 Android Keystore + AES-GCM 保存；阿里云盘 refresh token 由 OpenList 存在应用私有、禁止备份的数据库目录，卸载应用会清除。相关授权/凭据偏好不会参与云备份或换机迁移。
- 支持目录浏览、媒体多选、当前文件夹递归导入，以及视频和 MP3/M4A/AAC/FLAC/WAV/OGG/Opus 等音频；接入在线播放、真实拖动、手势拖动、续播记忆、清晰度探测、远程封面取帧、离线缓存和缓存队列重启恢复。
- 已修复授权页直接显示 `{"text":"https://..."}` JSON 的问题：应用先用 OkHttp 读取并解析 `text` 中的真实地址，验证 HTTPS 和阿里云盘域名后才交给 WebView 打开；未知域名或 HTTP 地址会被拒绝。
- 已修复授权回调显示 `{"text":"No Cookies"}`：OkHttp 获取真实授权地址时同时保留 `api.oplist.org` 的 `Set-Cookie`，并在打开阿里云盘页面前同步到 WebView；Cookie 只写入该中转域名的授权会话，授权成功后仍会清除。
- 已修复授权成功后出现 `This parser does not support specification "Unknown" version "0.0"`：Android 的内置 XML 解析器不支持 `setXIncludeAware`，WebDAV 多状态解析现已把该项及实体展开开关改为兼容性降级，不再让已成功的阿里云盘连接在读取根目录时失败。
- 阿里云盘连接说明改为中间内容独立滚动、底部操作栏固定显示，横屏短高度下“取消/授权并连接”不再被说明区挤出或裁断。
- 阿里云盘离线缓存会先通过本机只读 WebDAV 解析官方 HTTPS 下载地址，再把直链和 `Accept-Encoding: identity` 交给 Android 系统下载服务；外部直链不会携带本机 Basic Authorization，手动配置的普通 WebDAV 账号继续沿用原路径。该调整减少本机 WebDAV 启动、重连和中转等待，但不承诺达到阿里云盘官方 App 的多线程峰值，最终速度仍受阿里开放接口、CDN、网络和 Android 下载服务限制。
- 百度网盘令牌失效请求与重新授权增加原子会话保护：旧令牌的并发请求即使稍后返回鉴权错误，也只能清理它自己使用的旧令牌，不能覆盖或清除刚写入的新登录会话；已挂载媒体继续用持久化文件 ID 获取新直链。
- 视频库快照升级至 v3，并为阿里云盘媒体持久化本机账号 ID 和远程路径；不影响本地/百度网盘旧数据。
- 内嵌 AAR 采用 AGPL-3.0，完整许可、修改过的移动绑定源码、最小前端和精确 Go 模块锁文件已放入 `third_party/openlist/`；AAR SHA-256 记录在 `THIRD_PARTY_NOTICES.md`。

本候选版完整自动化验证：

- `clean testDebugUnitTest assembleDebug lintDebug assembleRelease`：成功，102 个任务完成。
- 单元测试：82/82 通过；lint：0 errors、15 warnings。
- v1.10.0 发布 APK：`outputs/SweetVideo-HD-v1.10.0.apk`，约 77 MB，SHA-256 `cef2c1a898f82bdf163ca2b09d2684df694ae8714c92322ac4dec26e772d04ff`。
- 候选 APK 为 v2 签名，证书 SHA-256 `33e30a011d9f80fad340aa6496f2e2acbbfd119569ad9b3111fcdc6be69d5904`，与 `outputs/SweetVideo-HD-v1.9.2.apk` 一致，可覆盖安装。
- 当前内嵌原生库和 APK 仅包含 `arm64-v8a`，适用于当前主流 64 位 ARM 手机/平板，不支持 32 位 ARM 或 x86 模拟器。
- 版本已更新为 `1.10.0-hd` / versionCode 17；发布前必须重新生成同签名 APK 并校验。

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
- OkHttp 4.12 + 标准 WebDAV PROPFIND；应用内嵌裁剪版 OpenList v4.2.4 负责连接阿里云盘，仅在本机回环地址运行。
- OpenList Android AAR：Go 1.26.5 + gomobile + Android NDK r25c，当前仅 `arm64-v8a`；第三方许可和可重建源码见 `THIRD_PARTY_NOTICES.md`、`third_party/openlist/`。

本机已验证命令：

~~~bash
JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ./gradlew clean testDebugUnitTest assembleDebug lintDebug assembleRelease
~~~

构建时会提示 Android SDK Platform-Tools 许可未接受，但不影响当前 APK、单测和 lint 构建。

## 6. 重要文件说明

| 文件 | 作用 |
| --- | --- |
| app/build.gradle.kts | 版本 1.10.0-hd / versionCode 17、依赖和 BuildConfig 注入。 |
| MainActivity.kt | Activity、文件选择器、主页/播放器切换、系统栏。 |
| SweetVideoViewModel.kt | 全局状态、层级文件夹、乐观更新、网盘元数据、缓存业务编排。 |
| data/VideoRepository.kt | 本地/网盘视频、文件夹顺序、进度、快照及旧数据迁移。 |
| data/OfflineCacheManager.kt | 持久缓存状态机、DownloadManager 协调、恢复、重试、超时、索引和文件操作。 |
| data/OfflineCacheQueuePolicy.kt | 缓存并发槽和出队策略；有 80 任务测试。 |
| data/OfflineCacheQueueReceiver.kt | 系统事件后唤醒缓存队列。 |
| cloud/baidu/BaiduNetdiskClient.kt | 网盘分页、递归导入支持、直链与媒体元数据。 |
| cloud/baidu/BaiduSessionStore.kt | Keystore 加密令牌；禁止改成明文。 |
| ui/BaiduCloudPicker.kt | 网盘登录、目录、多选、全选、递归扫描和取消。 |
| cloud/webdav/WebDavClient.kt | WebDAV PROPFIND、递归目录和编码后的播放地址。 |
| cloud/webdav/WebDavSessionStore.kt | 多连接账号的 Keystore 加密存储。 |
| cloud/aliyun/AliyunOAuth.kt | OpenList 社区授权地址、回调解析和登录域名白名单。 |
| cloud/aliyun/EmbeddedOpenListManager.kt | 本机 OpenList 生命周期、回环端口、随机凭据和只读账号。 |
| cloud/aliyun/OpenListApiClient.kt | 内部管理 API 登录、阿里云盘挂载和只读用户配置。 |
| ui/WebDavCloudPicker.kt | 阿里云盘应用内授权、目录、多选和递归导入。 |
| app/libs/openlistlib.aar | 裁剪后的 ARM64 OpenList 原生核心；源码与构建信息位于 `third_party/openlist/`。 |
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
- 阿里云盘功能已通过本轮真机验收；仍应在后续版本持续观察不同网络、文件码率和设备下的缓存速度与稳定性。
- 百度网盘重新登录后的旧挂载播放已增加旧请求令牌竞态保护并通过单测，仍需用真实账号执行“令牌失效 → 重新登录 → 播放原有挂载视频”的回归流程。
- 阿里云盘登录和 refresh token 续期依赖 OpenList 社区公共服务 `api.oplist.org`；该服务不可用、限流或接口变化时，首次授权或后续续期会失败，需重新授权或调整方案。
- 内嵌 OpenList 仅监听本机回环地址，外部设备无法访问；其 refresh token 位于应用私有 no-backup 数据库，但没有额外再使用 Android Keystore 单独加密，不能误写成“refresh token 经过 Keystore 加密”。
- 当前 APK 仅支持 ARM64，且比 v1.9.2 增大到约 77 MB；真机验收后再决定是否正式接受该体积和架构限制。
- 网盘清晰度依赖远程元数据探测；网络或接口不返回宽高时可能延迟或不显示，需要继续真机观察。
- 音频文件没有视频分辨率，因此不会显示 720P/1080P 等清晰度标签；列表使用音符占位图，这是预期行为。
- 大列表已优化，但仍应使用 100/500 个视频继续观察滚动帧率、缩略图解码和内存。
- lint 有 15 个 warning（依赖版本、横竖屏提示和图标资源）；无 error。
- `app-release-unsigned.apk` 未配置正式签名；GitHub Release 使用与 v1.9.0 同一 Debug 签名的可升级 APK。后续若引入正式 keystore，必须先规划签名迁移，不能直接替换导致现有用户无法升级。
- `outputs/` 保持未跟踪并排除在源码提交之外。

## 8. 下一步要做什么

1. 新会话先读取本文件，再检查 git status 和实际 diff，不要只看 README。
2. 在 ARM64 手机或平板直接覆盖安装 `outputs/SweetVideo-HD-Aliyun-cache-direct-speed-fix-arm64.apk`，先验证百度网盘重新登录后原有挂载视频，再进入“导入 → 阿里云盘”验证横屏按钮、官方授权和根目录加载；无需手动配置 OpenList 或 WebDAV。
3. 在同一平板分别以浅色/深色、横屏/竖屏验证文件夹页签、左右底角、侧栏白块、文字对比度和点击区域。
4. 回归多级文件夹导航、未选择子文件夹时隐藏视频、新建/移动速度、网盘蓝色清晰度标签和缓存后变黄色。
5. 用大量视频和 60+ 缓存任务复测滚动、杀进程恢复、并发上限、取消、重试和完整出队。
6. 若平板仍回到 0，采集设备型号、Android 版本、视频格式/大小和拖动目标时间，并增加 Media3 事件日志；不要再只调整 UI 进度条显示。
7. 后续修改再次运行完整构建、82 项单测和 lint；UI 稳定后再考虑拆分 `HomeScreen.kt`，不要在真机收尾期间做无关重构。
8. 安装 v1.9.2 后验证侧栏启动时只显示一级文件夹，依次点击一级/二级文件夹时只展开当前路径；返回首页后应恢复折叠。
9. 在同一网盘目录验证所有视频清晰度标签会逐步补全，并分别挂载 MP3、M4A、FLAC、WAV 测试播放、进度记忆、拖动与离线缓存。
10. 阿里云盘需分别验收未缓存/已缓存视频：首次封面、播放 30 秒后两次拖动、退出重进续播、手势拖动、离线缓存、断网播放；另挂载至少一种音频并验证播放/拖动/续播。验收前不要设置新版本号或发布 GitHub。
11. 缓存速度使用同一台设备、同一 Wi-Fi 和同一个约 200 MB 文件，对比优化前后完成时间；SVIP 不等于第三方开放接口必然获得官方 App 的多线程峰值，若仍慢需记录平均速度和耗时，再依据数据决定是否引入分段并发下载器。

## 9. 不能改动 / 需要注意的约束

- 不恢复文件夹自定义封面。
- 不加入播放器自身账号系统；百度 OAuth 只用于网盘授权。
- 阿里云盘不得采用抓包 Cookie、私自提取网页 Token 或把第三方 Client Secret 打包进 APK。当前方案只允许使用用户已明确同意的 `api.oplist.org` 登录/续期服务；如更换服务或数据处理方式，必须重新取得授权并更新界面说明。
- 不提交 AppSecret、访问令牌、账号、local.properties 或其他本机敏感配置。
- AppKey 继续通过 local.properties → BuildConfig 注入；令牌继续用 Keystore 加密。
- 必须保持本地视频、网盘视频、播放进度、文件夹、旧离线缓存索引和任务数据兼容。
- 已缓存视频在退出/切换百度账号后仍必须可播放；移动缓存文件必须同步更新索引。
- 删除缓存只能删本地缓存文件，不能删播放列表记录或网盘源文件。
- 保持 Android 8.0+（API 26），不要随意提高 minSdk。
- 不要恢复拖动文件夹排序；当前交互是长按文件夹后使用“向上移动/向下移动”。
- 不删除或清空 outputs/、dist/、PROJECT_HANDOFF.md、local.properties 和其他现有用户文件。
- 不执行 git reset --hard、checkout 丢改动、清理未跟踪文件等破坏性操作。
- `outputs/` 仅存放候选或发布 APK，不纳入源码提交；GitHub Release 附件由本地已签名 APK 单独上传。
- 保留 GPL-3.0、NOTICE、原作者“白细胞一般兵”和 QQ 群 973792610 的署名。
- 发布说明和后续交接必须保留“手机已验收、平板新设备待复测”的事实边界。
