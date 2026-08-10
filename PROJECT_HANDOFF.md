# 流心播放器 HD（Android）项目交接

> 快照日期：2026-08-10
> 项目目录：`/Users/sunchengyan/Documents/Codex/2026-07-27/yebingiscn-sweetvideo-https-github-com-yebingiscn/work/SweetVideo-Android`
> GitHub：https://github.com/sunchengyan1991/SweetVideo-Android-HD
> 当前分支：`main`（`outputs/` 继续保持未跟踪，不提交或清理）
> 当前版本：`1.11.0-hd`（versionCode 18）
> 正式发布：[v1.11.0](https://github.com/sunchengyan1991/SweetVideo-Android-HD/releases/tag/v1.11.0)，APK：`SweetVideo-HD-v1.11.0.apk`
> 发布源码：PR [#7](https://github.com/sunchengyan1991/SweetVideo-Android-HD/pull/7)，实现提交 `55c6b77`，合并提交 `711b85e`
> 当前状态：v1.11.0 已按用户明确指令发布。源码、101项单测、Debug/Release/Lint、APK v2 签名、版本信息及 GitHub 服务端附件哈希均已验证；夸克转码线路尚未完成第二轮真实账号真机验收，因此继续标记为实验功能并披露第三方令牌、账号风控、接口失效和限速风险。

## 1. 项目目标

Android 手机/平板播放器，复刻并持续优化鸿蒙版 SweetVideo 的高密度布局和播放器交互。服务本地课程媒体、百度网盘和阿里云盘挂载播放，重点保证网盘拖动、续播、远程封面、可靠离线缓存与旧数据兼容。

## 2. v1.11.0 发布内容

- 本地视频/音频、系统媒体库、下载目录和整文件夹递归导入；多级文件夹、排序、搜索、多选、移动、重命名、删除、字幕、详情和外部播放器。
- Media3 播放、倍速、比例、循环、锁定、画中画、双击快进/快退；左侧上下滑亮度、右侧上下滑音量、屏幕下半部分左右滑调节进度。
- 百度网盘：官方授权、目录浏览、当前目录全选、递归导入、远程封面、在线播放、真实拖动、续播、离线缓存、缓存队列恢复及常见音频格式支持。
- 修复百度网盘令牌失效后重新登录的旧挂载媒体：旧令牌的延迟鉴权错误不会清除刚写入的新会话，原有媒体继续按持久化文件 ID 获取新直链。
- 阿里云盘：应用内“授权并连接”，使用官方登录/扫码页；用户无需开发者账号、无需安装或配置 OpenList/AList、无需填写 WebDAV 地址/账号/密码。
- 阿里云盘支持视频和 MP3、M4A、AAC、FLAC、WAV、OGG/OGA、Opus 等音频的目录浏览、单选、全选、递归导入、在线播放、真实拖动、手势拖动、续播、远程取帧、清晰度标签、离线缓存和缓存队列重启恢复。
- 阿里云盘缓存先通过本机只读 WebDAV 解析 HTTPS 下载地址，再由 Android 系统下载服务获取；直链不携带本机 Basic Authorization，并请求 `Accept-Encoding: identity`。这降低本机 WebDAV 的启动/重连等待，但不能承诺达到官方网盘 App 的多线程下载峰值。
- 夸克网盘实验性扫码挂载：使用夸克 App 扫码，不提供 WebDAV、Cookie 或手工 Token；支持目录、整文件夹递归导入、播放、续播、封面、清晰度和离线缓存。
- 夸克媒体改用转码线路，优先 `super`（约 1080P）并逐级回退；旧挂载原地迁移并保留进度与已完成缓存。该线路尚未完成第二轮真机验收，继续按实验功能发布。
- 首页先显示本地快照并后台恢复网盘；阿里和夸克播放、元数据与缓存解析新鲜 HTTPS 直链，封面/清晰度分批回填，卡在 0 秒时自动刷新地址。
- 侧栏子文件夹默认折叠，仅在点击后展开当前路径；清晰度探测公平分批且可从文件名补全；大列表、侧栏树、缓存状态更新和毛玻璃层已做流畅度优化。
- 文件夹卡片为两层玻璃结构，白色方块和底角硬件阴影已针对验收设备处理。文件夹自定义封面未恢复。
- README 已改为当前产品介绍与功能清单；仓库截图只保留 `docs/screenshots/library-home.png` 首页主图。

## 3. 阿里云盘实现与安全边界

- 内嵌裁剪版 OpenList v4.2.4，仅监听 `127.0.0.1`，仅启用阿里云盘开放平台驱动、管理 API 和只读 WebDAV；不包含 S3、FTP、SFTP、MCP、网页管理前端和无关网盘驱动。
- 用户已同意由 OpenList 社区服务 `api.oplist.org` 中转阿里云盘登录和令牌续期。授权页必须继续向每个实际用户展示说明；不得抓取 Cookie、私自提取网页 Token 或打包第三方 Client Secret。
- WebDAV 随机账号密码通过 Android Keystore + AES-GCM 保存；refresh token 由 OpenList 存在应用私有、禁止备份目录，卸载应用会清除。授权/凭据偏好不参与云备份或换机迁移。
- 内置媒体账号只能读取，不得扩展上传、删除、重命名、移动、复制网盘文件。仅允许回环地址 HTTP，对外网络必须保持 HTTPS。
- OpenList AAR 为 AGPL-3.0：许可、修改过的绑定源码、最小前端和 Go 模块锁文件在 `third_party/openlist/`；二进制 SHA-256 在 `THIRD_PARTY_NOTICES.md`。

## 4. 网盘接入最新决策（2026-08-06，仅调研）

本轮用户明确要求只调研确认方案，不进行开发。没有修改应用源码、依赖、版本号、APK、README 或 GitHub Release。

### 阿里云盘

- 用户认为阿里云盘现方案涉及额外 WebDAV/服务成本，决定后续弃用该方向。
- 当前正式版 v1.10.0 已包含阿里云盘功能，且已完成发布；本轮没有删除、隐藏或禁用入口，也没有撤回 Release。
- 新窗口不得自行删除 `cloud/aliyun/`、`cloud/webdav/`、`openlistlib.aar`、OpenList 许可源码或迁移数据。移除正式功能会影响旧挂载媒体、授权数据、缓存和许可证边界，必须先由用户明确授权移除范围并制定兼容迁移方案。

### 夸克网盘调研结论

- 严格目标是：像百度网盘一样由用户直接授权/扫码即可只读挂载，支持目录、在线播放、Range 拖动、续播、封面、清晰度和离线缓存；用户不配置服务器、WebDAV、OpenList/AList，也不额外付费。
- 目前没有找到夸克面向普通第三方播放器公开的完整网盘 OAuth/API 文档和可自行申请的稳定开发者接入流程。夸克官网的网盘 Skill 面向指定 Agent/官方场景，未公开满足播放器文件列表、下载直链和 HTTP Range 的通用接口。
- OpenList 官方将夸克相关驱动标记为“基于历史产物的逆向接口”，并声明项目组不会主动维护：<https://github.com/OpenListTeam/OpenList-Docs/blob/main/snippets/reverse-tip.md>。
- `QuarkOpen` 并非真正公开的开放接口：需要自行获得 AppID、SignKey，令牌刷新还依赖在线服务；OpenList 文档不提供进一步教程：<https://doc.oplist.org/zh/guide/drivers/quark>。
- Cookie 驱动要求用户在桌面 Chrome 开发者工具提取 Cookie，操作复杂、凭据易失效，并可能需要本机代理和会员才能获得可用速度；不符合手机/平板用户的产品要求，不采用。
- `QuarkTV` 是当前最接近目标的技术路线：可用夸克 App 扫码，支持只读访问、原文件/转码视频链接和 302。但它仍是逆向 TV 接口，使用硬编码客户端身份，当前 OpenList 令牌交换会经过第三方 `api.extscreen.com`，源码中还是 HTTP；存在令牌隐私、账号风控、接口随时失效和无法保证免费速度的问题，因此不进入正式开发。
- 夸克服务协议明确区分免费与收费服务，并允许对在线浏览、播放、上传/下载速率等权益进行限制；不能承诺免费账号在第三方播放器中获得稳定速度：<https://terms.alicdn.com/legal-agreement/terms/b_end_product_protocol/20230516173016165/20230516173016165.html>。

### 当前决策

- 暂不开发夸克网盘，不采用 Cookie、逆向 TV 接口、第三方令牌中转或非官方解析 API。
- 只有夸克官方提供或书面确认以下能力后，才重新评估开发：可申请的 AppID/密钥、标准 OAuth/扫码授权、目录分页、稳定下载地址、HTTP Range、令牌本地安全续期、缩略图/媒体元数据，以及允许第三方播放器使用的服务条款。
- 若用户未来明确接受“实验功能、可能失效、必须安装夸克 App 扫码、令牌经第三方中转”的风险，可单独评估 `QuarkTV` 原型；在再次确认前不得实现或发布。

### 2026-08-08 后续指令与本地候选

- 用户已明确要求修复阿里云盘部分目录导入 HTTP 404，并增加长按选择整个文件夹。
- 本地候选对目录 PROPFIND 优先使用标准结尾斜杠、仅在 404 时兼容回退无斜杠；同时修复 URL 路径中原始 `+` 被错误解码为空格的问题。
- 阿里目录选择器已支持长按切换整个文件夹、多文件夹递归扫描、父子目录去重、扫描进度和取消；点击文件夹仍用于进入目录。
- 用户明确否决夸克 WebDAV 登录，要求扫码或手机验证码。相关 WebDAV 入口、来源类型和表单已从源码撤回；原生 QuarkTV 扫码驱动仍未加入，也没有接受第三方 HTTP 令牌交换进入 APK。当前未找到可公开申请并满足播放器权限的官方短信验证码接口。
- 以上均为本地候选，尚未完成报错账号/目录的真机复测，因此不得升级版本、合并 `main` 或发布。

## 5. 当前版本、构建与发布证据

- `app/build.gradle.kts`：`versionName = "1.11.0-hd"`，`versionCode = 18`，仅 `arm64-v8a`。
- 发布 APK：`outputs/SweetVideo-HD-v1.11.0.apk`（本地 `outputs/` 未跟踪，不提交），80,790,451 bytes。
- APK SHA-256：`e0f074091996e88a4ec6027665c6c676b9811f550026d972acffd9ba9b95857a`。
- APK 签名：apksig 独立校验通过，v2 有效；证书 SHA-256：`33e30a011d9f80fad340aa6496f2e2acbbfd119569ad9b3111fcdc6be69d5904`，与 v1.10.0 一致，可覆盖升级。
- 完整验证命令：

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home \
  ./gradlew clean testDebugUnitTest assembleDebug lintDebug assembleRelease
```

- v1.11.0 验证结果：BUILD SUCCESSFUL，102 个 Gradle 任务完成；101/101 单元测试通过；Debug、未签名 Release 和 Lint 通过。日志仅有既有百度 WebView 弃用警告及 Platform-Tools 未安装/许可提示。
- GitHub Release 已核验为非草稿、非预发布，标签指向发布合并提交 `711b85e`；`main` 在其后追加交接文档提交。附件为 80,790,451 bytes，服务端 SHA-256 与本地一致。

### 2026-08-08 本地候选验证

- 完整执行 `clean testDebugUnitTest assembleDebug lintDebug assembleRelease`：BUILD SUCCESSFUL，102 个 Gradle 任务完成。
- 单元测试 86/86 通过；新增目录结尾斜杠 404 回退、`+` 路径解码、重叠目录选择去重测试。
- Debug、未签名 Release 和 Lint 均通过；日志只有既有百度 WebView 弃用警告。
- 复测包：`outputs/SweetVideo-HD-Aliyun-folder-fix-debug-20260808.apk`，SHA-256 `4f0a26f759417ae4ce5eeaf383a8e716ce69d64199242e0bc3ea6b1c178fda8d`。
- Debug keystore 证书 SHA-256 与正式 v1.10.0 记录的证书一致；包名、versionCode 和 versionName 仍为 `cn.yebing.sweetvideo.android`、17、`1.10.0-hd`。仍须在原报错设备覆盖安装并验证用户数据、目标目录和长按导入。

### 2026-08-08 阿里封面、清晰度和缓存候选验证

- 远程封面改为按视频时长多时间点取帧，跳过近乎全黑画面；缩略图磁盘缓存键升级为 v2，旧黑图不会继续命中。
- 清晰度探测在进入文件夹时补扫缺失数据，并优先使用解析后的 HTTPS 直链读取宽高。
- 缓存直链解析在 HEAD 未暴露跳转时追加 `Range: bytes=0-0` 的 GET 探测；进度不足 1% 时显示 `<1%` 和已下载字节，不再长时间只显示 `0%`。
- 完整执行 `clean testDebugUnitTest assembleDebug lintDebug assembleRelease`：BUILD SUCCESSFUL，102 个 Gradle 任务完成；89/89 单元测试通过，Debug、未签名 Release 和 Lint 均通过。
- 新复测包：`outputs/SweetVideo-HD-Aliyun-thumbnail-resolution-cache-fix-debug-20260808.apk`，SHA-256 `bfc4e88ff9cae3c4f0cc74f93fbe817f0cea14f077533c19cc57152d671d6940`。
- 已删除被用户否决的 `SweetVideo-HD-Quark-WebDAV-experimental-debug-20260808.apk`；当前 APK 不包含夸克入口。以上三项仍须在真实阿里账号和原问题视频上复测，尤其是直链下载速度与清晰度回填。

### 2026-08-09 夸克 QuarkTV 扫码实验候选

- 用户已明确接受“实验性扫码”边界；产品入口只显示夸克 App 扫码，不提供 WebDAV 地址、账号密码、Cookie 或手工 Token。
- 裁剪 OpenList AAR 新增 `quark_uc_tv`，保持 ARM64；上游第三方令牌交换地址已通过可复现补丁从 HTTP 强制改为 HTTPS。第三方接触令牌、账号风控和接口失效风险仍然存在，只建议隔离测试账号。
- 阿里与夸克使用独立只读账号、挂载路径、稳定 account ID 和来源类型 `QUARK_TV`；目录选择器支持点击进入、长按整文件夹、多目录递归导入和取消。
- 已接通夸克媒体的播放、续播、封面取帧、清晰度探测、离线缓存直链解析、队列重启恢复和正确来源文案；不支持上传、删除、重命名或移动网盘源文件。
- AAR SHA-256：`4516f74699a7111ba074403f2ff83f55969801fde3ba323703249d9a93b12abe`；构建来源、NDK 和 HTTPS 补丁记录见 `third_party/openlist/README.md`、`THIRD_PARTY_NOTICES.md`。
- 已用同一份固定源码和 HTTPS 补丁启动本机原生 OpenList 探针，实际创建 QuarkTV 存储得到二维码 PNG（API `code=500` 是上游以 `need verify` 返回扫码挑战的现状；`has_qr=true`，Base64 长度 4824）。本次未扫码，也未取得任何真实账号令牌。
- 完整执行 `clean testDebugUnitTest assembleDebug lintDebug assembleRelease`：BUILD SUCCESSFUL，102 个 Gradle 任务完成；92/92 单元测试通过，Debug、未签名 Release 和 Lint 均通过。
- 实验包：`outputs/SweetVideo-HD-QuarkTV-QR-experimental-debug-20260809.apk`，SHA-256 `95ea775493f7545e89ffa5d4998dd98cdc2a68a55355d27ae3abf5da534b839e`。包名、versionCode、versionName 仍为 `cn.yebing.sweetvideo.android`、17、`1.10.0-hd`。
- 当前只完成源码、构建和静态测试，未用真实夸克账号完成扫码。必须在真机验证二维码、确认登录、重启续期、目录分页、Range 拖动和缓存后，才能讨论版本升级、合并或发布。

### 2026-08-10 阿里/夸克加载、封面、播放、缓存和重登恢复候选

- 首屏加载不再等待内嵌 OpenList 启动：先从本地快照展示文件夹和视频，再在后台启动已配置网盘；阿里与夸克同时配置时会分别恢复只读账号。
- 内嵌阿里/夸克的播放、元数据和缓存改为通过本机管理 API 一次获取新鲜 HTTPS 直链，不再让大文件数据经过本机 WebDAV；管理令牌仍只在应用进程内访问 `127.0.0.1`。
- 远程元数据按当前文件夹取消旧任务、分批公平探测；直链一返回即先用于卡片封面，清晰度和时长随后回填。QuarkTV 驱动额外暴露服务端缩略图，取帧仅作兜底；非百度缩略图不再错误携带百度 Referer。
- 云播放首帧门槛从 8 秒降至 1.5 秒；若远程视频连续 12 秒卡在 0 秒，会自动重新解析直链并保留原续播目标。
- 阿里或夸克重新授权/扫码后，稳定 account ID、远程路径和媒体 URI 不变，因此原播放进度、最近播放、封面缓存、清晰度和已完成离线文件不删除；失败缓存任务会自动重新排队，正在播放的同来源视频会刷新直链。
- 新 AAR SHA-256：`a956169c51095c144ac60a47eb8656698bf81e25a52d8b155502b10cfb8ca513`；补丁同时保持 QuarkTV 令牌交换 HTTPS 并增加标准缩略图接口。
- 完整执行 `clean testDebugUnitTest assembleDebug lintDebug assembleRelease`：BUILD SUCCESSFUL，102 个 Gradle 任务完成；99/99 单元测试通过，Debug、未签名 Release 和 Lint 均通过。
- 新复测包：`outputs/SweetVideo-HD-cloud-playback-thumbnail-cache-fix-debug-20260810.apk`，SHA-256 `b0db16180f01490c45a3dd095429c680f1992fdfd8996867656ffae86b1963c5`。包名、versionCode、versionName 仍为 `cn.yebing.sweetvideo.android`、17、`1.10.0-hd`。
- 本地构建不能证明真实 CDN 速度、账号权益或具体视频容器兼容性；必须在截图对应设备和账号复测阿里缺封面/清晰度、夸克 0 秒播放、缓存速度及掉线重登后旧媒体续播，再决定是否发布。

### 2026-08-10 夸克转码播放与缓存线路候选

- 用户真机确认上一候选仍使用 QuarkTV 原文件下载线路：起播超过 30 秒、播放几秒后缓冲几十秒，离线缓存同样很慢。根因是 `quarkStoragePayload` 明确配置了 `link_method=download`，播放与缓存共用受限原文件直链。
- 新候选把新旧夸克挂载迁移到 `link_method=streaming`；旧存储只更新线路字段，保留 refresh token、device id、稳定挂载路径、媒体 URI、播放进度和已完成缓存。
- QuarkTV 驱动不再依赖接口返回顺序选第一条转码地址：优先 `super`（约 1080P），随后 `high`、`normal`、`low`，最后才回退 2K/4K 或未知可用流，避免随机命中高码率线路持续缓冲。
- 播放、元数据和缓存请求沿用 QuarkTV 设备 User-Agent。升级后旧的未完成夸克缓存会自动删除不兼容的原文件片段并用新线路重开；已完成缓存不动。
- 新 AAR SHA-256：`14c3ab8b7ae2ec0100cbff8ed6029647918c0fb30763bb0f76f51e6d3778b132`；构建元数据 `v4.2.4-sweetvideo-quark-streaming-experimental`。
- 完整执行 `clean testDebugUnitTest assembleDebug lintDebug assembleRelease`：BUILD SUCCESSFUL，102 个 Gradle 任务完成；101/101 单元测试通过，Debug、未签名 Release 和 Lint 均通过。
- 复测包：`outputs/SweetVideo-HD-Quark-streaming-playback-cache-fix-debug-20260810.apk`，SHA-256 `36f0f5974150ccdb97eb1a7b59e60295321dd2eaf4e407c8f5b5c9d7e2c669bd`。包名、versionCode、versionName 仍为 `cn.yebing.sweetvideo.android`、17、`1.10.0-hd`；尚未真实账号复测转码端点的起播、连续播放和 CDN 吞吐，不能发布。

#### 下一步真机复测准备

- 设备要求：Android 8.0+、ARM64，开启开发者选项和 USB 调试；USB 模式选择“文件传输”，在设备端确认该电脑的调试授权。部分小米、OPPO、vivo 设备还需打开“USB 安装”或对应安全调试开关；不需要 Root。
- 覆盖安装，不卸载旧 APP、不清除数据，以验证稳定媒体 URI、播放进度、封面、清晰度、账号会话和离线缓存迁移。夸克扫码由用户本人在设备上完成，不收集账号密码、Cookie、Token 或二维码内容；实验接口优先使用隔离测试账号。
- 网络条件：使用日常稳定 Wi-Fi，测试期间关闭省电模式、VPN、代理和其他下载任务，允许 APP 后台网络；缓存并发先设为 `1`，用同一问题视频测单任务吞吐。
- 当前主机环境没有可用的 `adb`，项目本地 SDK 构建时也提示 Platform-Tools 未安装/许可未接受。开始直连真机前必须先安装或提供 Android Platform-Tools，并以 `adb devices` 显示 `device` 作为开测条件。

#### 真机验收步骤和通过标准

1. 覆盖安装新 APK，确认旧文件夹、挂载视频和播放进度仍在；记录设备型号、Android 版本、网络类型及问题视频的名称、大小、时长和编码。
2. 冷启动后打开夸克问题视频，记录点击到首帧时间；目标是不再出现此前超过 30 秒的等待，建议验收线为稳定 Wi-Fi 下多数测试不超过 8 秒。
3. 连续播放至少 10 分钟，记录缓冲次数和单次时长；目标是不再出现“播放几秒、卡几十秒”，普通网络波动不能形成持续性循环缓冲。
4. 分别拖动到视频中段和接近结尾，确认 Range/转码线路可以继续播放，不回到 0 秒、不丢失续播位置。
5. 对同一视频执行离线缓存，记录 1、3、5 分钟的已下载字节和平均速度。未完成的旧夸克缓存首次升级会从 0 重开新线路，这是预期；已完成缓存不得被删除。
6. 强制结束并重新打开 APP，确认缓存任务恢复；再模拟夸克掉线并重新扫码，确认旧挂载媒体可以继续播放，播放记忆、封面和清晰度仍保留。
7. 同步采集 `adb logcat` 中 `SweetVideoPlayer`、Media3、DownloadManager 和 OpenList 相关事件。若新转码线路仍慢，先区分账号/CDN限速、转码地址不可用、请求头/Range异常和播放器缓冲策略，不要仅继续缩短 UI 缓冲时间。

用户已明确要求把当前候选作为 v1.11.0 发布；发布后仍保持夸克“实验”标识并继续真机验收。真实 CDN 和账号权益造成的限速不能仅凭构建、单元测试或 GitHub Release 判定已解决。

## 6. 关键文件地图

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

## 7. 后续新窗口的工作方式

1. 先进入本项目目录，完整阅读本文件，再运行 `git status -sb`、检查实际 diff 和相关源码；不要仅依据 README 或旧截图判断状态。
2. 当前 `main` 已发布。没有新需求时不要自行升级版本、改动 UI、重新发布或清理 `outputs/`。
3. 阿里云盘方向已决定后续弃用，但当前正式版仍包含该功能；没有明确移除任务时不要自行删代码、入口、依赖或用户数据。
4. 夸克网盘按用户明确授权作为实验功能发布。新窗口必须先阅读 `docs/QUARK_MOUNT_PLAN.md`；不得恢复第三方 HTTP 令牌交换，不得把未通过的真机验收项目描述为已验证。
5. 如新增功能或修复，先在 `codex/<topic>` 分支工作；构建、真机验收通过后才更新版本、合并 `main` 并创建 Release。
6. 发布时显式暂存所需文件，绝不使用 `git add -A`；`outputs/`、`dist/`、`local.properties`、令牌、账号和其他用户文件均不得提交。
7. 新 APK 必须先检查版本、完整构建、测试、Lint 和升级签名，再作为 GitHub Release 附件上传；不要把未签名 `app-release-unsigned.apk` 当作对外安装包。

## 8. 已知观察项（非当前阻塞）

- 手机端和本轮阿里云盘相关功能已验收。历史上旧平板曾出现未缓存网盘视频拖动后回到 0；后续若在新设备复现，必须收集设备型号、Android 版本、文件格式/大小、拖动目标时间和 Media3 事件，不要只修改 UI 进度条。
- 阿里云盘授权/令牌续期依赖 `api.oplist.org`。服务不可用、限流或接口变化时，首次授权或后续续期可能失败，需要重新授权或调整方案。
- 网盘清晰度取决于远程元数据；网络或服务端不返回宽高时，标签可能延迟或缺失。音频不显示 720P/1080P 标签属于预期。
- 缓存/在线播放速度由文件编码、网络、CDN、网盘接口与账号权益共同决定；SVIP 不保证第三方开放接口获得官方 App 的多线程峰值。
- 当前正式包只支持 ARM64，约 77 MB；不支持 32 位 ARM 或 x86 模拟器。大列表和多任务缓存仍建议在 100/500 视频、60+ 任务的真实设备场景持续观察。

## 9. 不可突破的约束

- 保持 Android 8.0+（minSdk 26），不要随意提高 minSdk。
- 必须兼容本地视频、网盘视频、播放进度、文件夹、旧离线缓存索引和缓存任务；删除缓存只能删本地文件，不能删播放记录或网盘源文件。
- 已缓存媒体在退出或切换百度账号后仍应可播放；移动缓存文件时必须同步更新索引。
- 不恢复拖动文件夹排序；当前交互为长按后“向上移动/向下移动”。
- 不删除或清空 `outputs/`、`dist/`、`PROJECT_HANDOFF.md`、`local.properties` 或其他用户文件；不执行 `git reset --hard`、破坏性 checkout 或清理未跟踪文件。
- 保留 GPL-3.0、NOTICE、原作者“白细胞一般兵”和 QQ 群 973792610 的署名。
