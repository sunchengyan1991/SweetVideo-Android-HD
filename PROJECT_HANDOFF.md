# 流心播放器 HD（Android）项目交接

> 快照日期：2026-08-06
> 项目目录：`/Users/sunchengyan/Documents/Codex/2026-07-27/yebingiscn-sweetvideo-https-github-com-yebingiscn/work/SweetVideo-Android`
> GitHub：https://github.com/sunchengyan1991/SweetVideo-Android-HD
> 当前分支：`main`（工作区仅保留未跟踪 `outputs/`；不得清理或提交其中安装包）
> 正式版本：`1.10.0-hd`（versionCode 17）
> 正式发布：[v1.10.0](https://github.com/sunchengyan1991/SweetVideo-Android-HD/releases/tag/v1.10.0)，APK：`SweetVideo-HD-v1.10.0.apk`
> 发布源码：PR [#6](https://github.com/sunchengyan1991/SweetVideo-Android-HD/pull/6) 合并提交 `a942ecf`；发布前交接提交 `66ad292`
> 当前状态：v1.10.0 已由用户完成本轮真机验收并正式发布。目前没有已确认待修复的功能项；后续仅在收到新需求或真实设备复现后再开始改动。

## 1. 项目目标

Android 手机/平板播放器，复刻并持续优化鸿蒙版 SweetVideo 的高密度布局和播放器交互。服务本地课程媒体、百度网盘和阿里云盘挂载播放，重点保证网盘拖动、续播、远程封面、可靠离线缓存与旧数据兼容。

## 2. v1.10.0 已发布内容

- 本地视频/音频、系统媒体库、下载目录和整文件夹递归导入；多级文件夹、排序、搜索、多选、移动、重命名、删除、字幕、详情和外部播放器。
- Media3 播放、倍速、比例、循环、锁定、画中画、双击快进/快退；左侧上下滑亮度、右侧上下滑音量、屏幕下半部分左右滑调节进度。
- 百度网盘：官方授权、目录浏览、当前目录全选、递归导入、远程封面、在线播放、真实拖动、续播、离线缓存、缓存队列恢复及常见音频格式支持。
- 修复百度网盘令牌失效后重新登录的旧挂载媒体：旧令牌的延迟鉴权错误不会清除刚写入的新会话，原有媒体继续按持久化文件 ID 获取新直链。
- 阿里云盘：应用内“授权并连接”，使用官方登录/扫码页；用户无需开发者账号、无需安装或配置 OpenList/AList、无需填写 WebDAV 地址/账号/密码。
- 阿里云盘支持视频和 MP3、M4A、AAC、FLAC、WAV、OGG/OGA、Opus 等音频的目录浏览、单选、全选、递归导入、在线播放、真实拖动、手势拖动、续播、远程取帧、清晰度标签、离线缓存和缓存队列重启恢复。
- 阿里云盘缓存先通过本机只读 WebDAV 解析 HTTPS 下载地址，再由 Android 系统下载服务获取；直链不携带本机 Basic Authorization，并请求 `Accept-Encoding: identity`。这降低本机 WebDAV 的启动/重连等待，但不能承诺达到官方网盘 App 的多线程下载峰值。
- 侧栏子文件夹默认折叠，仅在点击后展开当前路径；清晰度探测公平分批且可从文件名补全；大列表、侧栏树、缓存状态更新和毛玻璃层已做流畅度优化。
- 文件夹卡片为两层玻璃结构，白色方块和底角硬件阴影已针对验收设备处理。文件夹自定义封面未恢复。
- README 已改为当前产品介绍与功能清单；仓库截图只保留 `docs/screenshots/library-home.png` 首页主图。

## 3. 阿里云盘实现与安全边界

- 内嵌裁剪版 OpenList v4.2.4，仅监听 `127.0.0.1`，仅启用阿里云盘开放平台驱动、管理 API 和只读 WebDAV；不包含 S3、FTP、SFTP、MCP、网页管理前端和无关网盘驱动。
- 用户已同意由 OpenList 社区服务 `api.oplist.org` 中转阿里云盘登录和令牌续期。授权页必须继续向每个实际用户展示说明；不得抓取 Cookie、私自提取网页 Token 或打包第三方 Client Secret。
- WebDAV 随机账号密码通过 Android Keystore + AES-GCM 保存；refresh token 由 OpenList 存在应用私有、禁止备份目录，卸载应用会清除。授权/凭据偏好不参与云备份或换机迁移。
- 内置媒体账号只能读取，不得扩展上传、删除、重命名、移动、复制网盘文件。仅允许回环地址 HTTP，对外网络必须保持 HTTPS。
- OpenList AAR 为 AGPL-3.0：许可、修改过的绑定源码、最小前端和 Go 模块锁文件在 `third_party/openlist/`；二进制 SHA-256 在 `THIRD_PARTY_NOTICES.md`。

## 4. 当前版本、构建与发布证据

- `app/build.gradle.kts`：`versionName = "1.10.0-hd"`，`versionCode = 17`，仅 `arm64-v8a`。
- 正式 APK：`outputs/SweetVideo-HD-v1.10.0.apk`（本地 `outputs/` 未跟踪，不提交）。
- APK SHA-256：`cef2c1a898f82bdf163ca2b09d2684df694ae8714c92322ac4dec26e772d04ff`。
- APK 签名：v2 有效；证书 SHA-256：`33e30a011d9f80fad340aa6496f2e2acbbfd119569ad9b3111fcdc6be69d5904`，与 v1.9.2 一致，可覆盖升级。
- 完整验证命令：

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home \
  ./gradlew clean testDebugUnitTest assembleDebug lintDebug assembleRelease
```

- 验证结果：102 个 Gradle 任务完成；82/82 单元测试通过；Lint 0 error、15 warnings。构建环境会提示 Android SDK Platform-Tools 许可未接受，但不影响当前 Debug/Release、单测和 Lint。
- GitHub Release 已核验为非草稿、非预发布；附件为 80,663,067 bytes，服务端 SHA-256 与上述值一致。

## 5. 关键文件地图

| 文件/目录 | 作用 |
| --- | --- |
| `app/build.gradle.kts` | 版本、依赖、ABI 和 BuildConfig 注入。 |
| `MainActivity.kt` | Activity、文件选择器、主页/播放器切换与系统栏。 |
| `SweetVideoViewModel.kt` | 全局状态、网盘元数据、缓存业务编排、阿里云盘直链缓存解析。 |
| `data/VideoRepository.kt` | 本地/网盘视频、文件夹、进度、快照与旧数据迁移。 |
| `data/OfflineCacheManager.kt` | DownloadManager 协调、持久缓存状态机、恢复、重试和索引。 |
| `data/OfflineCacheQueueReceiver.kt` | 系统事件后缓存队列唤醒与阿里云盘直链恢复。 |
| `cloud/baidu/` | 百度 OAuth、会话保护、目录、直链和媒体元数据。 |
| `cloud/webdav/` | WebDAV 账号、PROPFIND、递归目录、播放地址及缓存下载地址解析。 |
| `cloud/aliyun/` | OpenList 授权地址、回调、内嵌服务生命周期与只读账号配置。 |
| `ui/BaiduCloudPicker.kt` / `ui/WebDavCloudPicker.kt` | 百度/阿里网盘的登录、目录、多选与递归导入。 |
| `ui/PlayerScreen.kt` | Media3、手势、续播、网盘直连、拖动回零恢复。 |
| `ui/HomeScreen.kt` | 首页、侧栏、搜索、文件夹层级、列表、缓存页和设置。 |
| `app/libs/openlistlib.aar` | 裁剪后的 ARM64 OpenList 原生核心。 |
| `THIRD_PARTY_NOTICES.md`、`third_party/openlist/` | OpenList 许可、可重建源码和依赖锁定。 |

## 6. 后续新窗口的工作方式

1. 先进入本项目目录，完整阅读本文件，再运行 `git status -sb`、检查实际 diff 和相关源码；不要仅依据 README 或旧截图判断状态。
2. 当前 `main` 已发布。没有新需求时不要自行升级版本、改动 UI、重新发布或清理 `outputs/`。
3. 如新增功能或修复，先在 `codex/<topic>` 分支工作；构建、真机验收通过后才更新版本、合并 `main` 并创建 Release。
4. 发布时显式暂存所需文件，绝不使用 `git add -A`；`outputs/`、`dist/`、`local.properties`、令牌、账号和其他用户文件均不得提交。
5. 新 APK 必须先检查版本、完整构建、测试、Lint 和升级签名，再作为 GitHub Release 附件上传；不要把未签名 `app-release-unsigned.apk` 当作对外安装包。

## 7. 已知观察项（非当前阻塞）

- 手机端和本轮阿里云盘相关功能已验收。历史上旧平板曾出现未缓存网盘视频拖动后回到 0；后续若在新设备复现，必须收集设备型号、Android 版本、文件格式/大小、拖动目标时间和 Media3 事件，不要只修改 UI 进度条。
- 阿里云盘授权/令牌续期依赖 `api.oplist.org`。服务不可用、限流或接口变化时，首次授权或后续续期可能失败，需要重新授权或调整方案。
- 网盘清晰度取决于远程元数据；网络或服务端不返回宽高时，标签可能延迟或缺失。音频不显示 720P/1080P 标签属于预期。
- 缓存/在线播放速度由文件编码、网络、CDN、网盘接口与账号权益共同决定；SVIP 不保证第三方开放接口获得官方 App 的多线程峰值。
- 当前正式包只支持 ARM64，约 77 MB；不支持 32 位 ARM 或 x86 模拟器。大列表和多任务缓存仍建议在 100/500 视频、60+ 任务的真实设备场景持续观察。

## 8. 不可突破的约束

- 保持 Android 8.0+（minSdk 26），不要随意提高 minSdk。
- 必须兼容本地视频、网盘视频、播放进度、文件夹、旧离线缓存索引和缓存任务；删除缓存只能删本地文件，不能删播放记录或网盘源文件。
- 已缓存媒体在退出或切换百度账号后仍应可播放；移动缓存文件时必须同步更新索引。
- 不恢复拖动文件夹排序；当前交互为长按后“向上移动/向下移动”。
- 不删除或清空 `outputs/`、`dist/`、`PROJECT_HANDOFF.md`、`local.properties` 或其他用户文件；不执行 `git reset --hard`、破坏性 checkout 或清理未跟踪文件。
- 保留 GPL-3.0、NOTICE、原作者“白细胞一般兵”和 QQ 群 973792610 的署名。
