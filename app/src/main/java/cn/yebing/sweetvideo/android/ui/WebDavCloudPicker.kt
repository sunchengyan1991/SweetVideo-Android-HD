@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)

package cn.yebing.sweetvideo.android.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavClient
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavCloudFile
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavImportRequest
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavSessionStore
import cn.yebing.sweetvideo.android.cloud.webdav.collapseWebDavDirectoryRoots
import cn.yebing.sweetvideo.android.cloud.aliyun.AliyunOAuthClient
import cn.yebing.sweetvideo.android.cloud.aliyun.ALIYUN_OAUTH_COOKIE_ORIGIN
import cn.yebing.sweetvideo.android.cloud.aliyun.EmbeddedOpenListManager
import cn.yebing.sweetvideo.android.cloud.aliyun.QuarkQrSession
import cn.yebing.sweetvideo.android.cloud.aliyun.isAllowedAliyunAuthHost
import cn.yebing.sweetvideo.android.cloud.aliyun.parseAliyunOAuthResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import cn.yebing.sweetvideo.android.model.VideoSourceType

private enum class EmbeddedPickerProvider(
    val label: String,
    val sourceType: VideoSourceType
) {
    ALIYUN("阿里云盘", VideoSourceType.ALIYUN_WEBDAV),
    QUARK("夸克网盘", VideoSourceType.QUARK_TV)
}

@Composable
fun WebDavCloudPickerDialog(
    onDismiss: () -> Unit,
    onConnected: () -> Unit = {},
    onImport: (WebDavImportRequest) -> Unit
) = EmbeddedCloudPickerDialog(EmbeddedPickerProvider.ALIYUN, onDismiss, onConnected, onImport)

@Composable
fun QuarkCloudPickerDialog(
    onDismiss: () -> Unit,
    onConnected: () -> Unit = {},
    onImport: (WebDavImportRequest) -> Unit
) = EmbeddedCloudPickerDialog(EmbeddedPickerProvider.QUARK, onDismiss, onConnected, onImport)

@Composable
private fun EmbeddedCloudPickerDialog(
    provider: EmbeddedPickerProvider,
    onDismiss: () -> Unit,
    onConnected: () -> Unit,
    onImport: (WebDavImportRequest) -> Unit
) {
    val context = LocalContext.current
    val store = remember { WebDavSessionStore(context.applicationContext) }
    val client = remember { WebDavClient() }
    val openList = remember { EmbeddedOpenListManager(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var account by remember(provider) {
        mutableStateOf(
            if (provider == EmbeddedPickerProvider.QUARK) {
                openList.quarkAccount()
            } else {
                openList.account()
            }
        )
    }
    var editingAccount by remember { mutableStateOf(account == null) }
    var authorizing by remember { mutableStateOf(false) }
    var currentPath by remember { mutableStateOf("/") }
    var files by remember { mutableStateOf<List<WebDavCloudFile>>(emptyList()) }
    var selected by remember { mutableStateOf<Map<String, WebDavCloudFile>>(emptyMap()) }
    var loading by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var importJob by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var quarkSession by remember { mutableStateOf<QuarkQrSession?>(null) }

    fun load(path: String) {
        val active = account ?: return
        loading = true
        error = null
        scope.launch {
            runCatching { client.listDirectory(active, path) }
                .onSuccess { values ->
                    currentPath = path
                    files = values.filter { it.isDirectory || it.isPlayableMedia }
                    loading = false
                }
                .onFailure { failure ->
                    error = failure.message ?: "${provider.label}目录加载失败"
                    loading = false
                }
        }
    }

    fun startImport(
        explicitFiles: Collection<WebDavCloudFile>,
        directoryRoots: Collection<String>
    ) {
        val active = account ?: return
        if (importing) return
        importing = true
        error = null
        progress = "正在准备导入…"
        importJob = scope.launch {
            try {
                val roots = collapseWebDavDirectoryRoots(directoryRoots)
                val discovered = explicitFiles
                    .filter { !it.isDirectory && it.isPlayableMedia }
                    .associateByTo(linkedMapOf(), WebDavCloudFile::stableUri)
                roots.forEachIndexed { index, root ->
                    progress =
                        "正在扫描 ${index + 1}/${roots.size} 个文件夹 · ${discovered.size} 个音视频"
                    client.collectPlayableMedia(active, root).forEach { file ->
                        discovered[file.stableUri] = file
                    }
                }
                if (discovered.isEmpty()) {
                    error = "所选项目中没有可导入的音视频"
                } else {
                    onImport(
                        WebDavImportRequest(
                            accountId = active.id,
                            files = discovered.values.toList(),
                            directoryRoots = roots,
                            sourceType = provider.sourceType
                        )
                    )
                }
            } catch (_: CancellationException) {
                progress = "已停止扫描"
            } catch (failure: Exception) {
                error = failure.message ?: "文件夹导入失败"
            } finally {
                importing = false
                importJob = null
            }
        }
    }

    LaunchedEffect(account?.id, editingAccount, authorizing) {
        if (account != null && !editingAccount) load(currentPath)
    }

    LaunchedEffect(provider, authorizing, quarkSession?.storageId) {
        val session = quarkSession
        if (provider != EmbeddedPickerProvider.QUARK || !authorizing || session == null) {
            return@LaunchedEffect
        }
        repeat(90) {
            delay(2_000)
            val result = runCatching { openList.pollQuarkQrLogin(session) }
            val connected = result.getOrNull()
            if (connected != null) {
                runCatching { client.test(connected) }
                    .onSuccess {
                        account = store.find(connected.id) ?: connected
                        currentPath = "/"
                        selected = emptyMap()
                        authorizing = false
                        quarkSession = null
                        editingAccount = false
                        loading = false
                        onConnected()
                    }
                    .onFailure { failure ->
                        error = failure.message ?: "夸克网盘连接测试失败"
                        authorizing = false
                        quarkSession = null
                        loading = false
                    }
                return@LaunchedEffect
            }
            result.exceptionOrNull()?.message?.takeIf(String::isNotBlank)?.let { error = it }
        }
        error = "二维码已过期，请重新获取"
        authorizing = false
        quarkSession = null
        loading = false
    }

    BackHandler {
        when {
            importing -> importJob?.cancel()
            authorizing -> {
                authorizing = false
                quarkSession = null
            }
            editingAccount && account != null -> editingAccount = false
            currentPath != "/" -> load(webDavParentPath(currentPath))
            else -> onDismiss()
        }
    }

    Dialog(
        onDismissRequest = {
            importJob?.cancel()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.9f)
        ) {
            if (editingAccount) {
                if (provider == EmbeddedPickerProvider.ALIYUN) AliyunConnectionScreen(
                    connected = account != null,
                    authorizing = authorizing,
                    loading = loading,
                    error = error,
                    onCancel = {
                        if (account == null) onDismiss() else editingAccount = false
                    },
                    onCancelAuthorization = { authorizing = false },
                    onStartAuthorization = {
                        error = null
                        authorizing = true
                    },
                    onAuthorized = { refreshToken ->
                        if (loading) return@AliyunConnectionScreen
                        loading = true
                        error = null
                        scope.launch {
                            runCatching {
                                openList.connect(refreshToken).also { client.test(it) }
                            }.onSuccess { connectedAccount ->
                                account = store.find(connectedAccount.id) ?: connectedAccount
                                currentPath = "/"
                                selected = emptyMap()
                                authorizing = false
                                editingAccount = false
                                loading = false
                                CookieManager.getInstance().removeAllCookies(null)
                                CookieManager.getInstance().flush()
                                onConnected()
                            }.onFailure { failure ->
                                authorizing = false
                                error = failure.message ?: "阿里云盘连接失败"
                                loading = false
                            }
                        }
                    },
                    onDisconnect = {
                        loading = true
                        error = null
                        scope.launch {
                            runCatching { openList.disconnect() }
                                .onSuccess {
                                    account = null
                                    currentPath = "/"
                                    files = emptyList()
                                    selected = emptyMap()
                                    loading = false
                                }
                                .onFailure { failure ->
                                    error = failure.message ?: "解除阿里云盘连接失败"
                                    loading = false
                                }
                        }
                    }
                ) else QuarkConnectionScreen(
                    connected = account != null,
                    authorizing = authorizing,
                    loading = loading,
                    error = error,
                    qrImageBase64 = quarkSession?.qrImageBase64,
                    onCancel = {
                        if (account == null) onDismiss() else editingAccount = false
                    },
                    onCancelAuthorization = {
                        authorizing = false
                        quarkSession = null
                    },
                    onStartAuthorization = {
                        if (loading) return@QuarkConnectionScreen
                        loading = true
                        error = null
                        scope.launch {
                            runCatching { openList.beginQuarkQrLogin() }
                                .onSuccess { session ->
                                    quarkSession = session
                                    authorizing = true
                                    loading = false
                                    error = null
                                }
                                .onFailure { failure ->
                                    error = failure.message ?: "夸克二维码获取失败"
                                    loading = false
                                }
                        }
                    },
                    onDisconnect = {
                        loading = true
                        error = null
                        scope.launch {
                            runCatching { openList.disconnectQuark() }
                                .onSuccess {
                                    account = null
                                    currentPath = "/"
                                    files = emptyList()
                                    selected = emptyMap()
                                    loading = false
                                }
                                .onFailure { failure ->
                                    error = failure.message ?: "解除夸克网盘连接失败"
                                    loading = false
                                }
                        }
                    }
                )
            } else {
                val active = account ?: return@Surface
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (currentPath == "/") onDismiss()
                                else load(webDavParentPath(currentPath))
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回")
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                            Text(provider.label, fontWeight = FontWeight.Bold)
                            Text(
                                if (currentPath == "/") active.name else currentPath,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { load(currentPath) }) {
                            Icon(Icons.Rounded.Refresh, "刷新")
                        }
                        IconButton(onClick = { editingAccount = true }) {
                            Icon(Icons.Rounded.Settings, "连接设置")
                        }
                    }
                    HorizontalDivider()
                    Text(
                        "点击文件夹进入，长按可递归选择整个文件夹",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 8.dp)
                    )
                    HorizontalDivider()
                    error?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                        )
                    }
                    if (loading) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else if (files.isEmpty()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.extraLarge,
                                modifier = Modifier.size(76.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(38.dp)
                                    )
                                }
                            }
                            Text(
                                "这个文件夹是空的",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 16.dp)
                            )
                            Text(
                                "没有发现可导入的视频、音频或子文件夹",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)
                            )
                            TextButton(onClick = { load(currentPath) }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Text("重新加载", modifier = Modifier.padding(start = 6.dp))
                            }
                        }
                    } else {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                            items(files, key = WebDavCloudFile::path) { file ->
                                WebDavFileRow(
                                    file = file,
                                    selected = file.stableUri in selected,
                                    onClick = {
                                        if (file.isDirectory) {
                                            load(file.path)
                                        } else {
                                            val changed = selected.toMutableMap()
                                            if (changed.remove(file.stableUri) == null) {
                                                changed[file.stableUri] = file
                                            }
                                            selected = changed
                                        }
                                    },
                                    onLongClick = if (file.isDirectory) {
                                        {
                                            val changed = selected.toMutableMap()
                                            if (changed.remove(file.stableUri) == null) {
                                                changed[file.stableUri] = file
                                            }
                                            selected = changed
                                        }
                                    } else {
                                        null
                                    }
                                )
                            }
                        }
                    }
                    if (importing) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            Text(progress.ifBlank { "正在读取目录…" })
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { importJob?.cancel() }) { Text("取消") }
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().padding(14.dp)
                    ) {
                        OutlinedButton(
                            enabled = !loading && !importing,
                            onClick = {
                                startImport(emptyList(), listOf(currentPath))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("导入当前文件夹")
                        }
                        Button(
                            enabled = selected.isNotEmpty() && !importing,
                            onClick = {
                                val selection = selected.values.toList()
                                startImport(
                                    explicitFiles = selection.filterNot(WebDavCloudFile::isDirectory),
                                    directoryRoots = selection
                                        .filter(WebDavCloudFile::isDirectory)
                                        .map(WebDavCloudFile::path)
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("添加已选（${selected.size}）")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AliyunConnectionScreen(
    connected: Boolean,
    authorizing: Boolean,
    loading: Boolean,
    error: String?,
    onCancel: () -> Unit,
    onCancelAuthorization: () -> Unit,
    onStartAuthorization: () -> Unit,
    onAuthorized: (String) -> Unit,
    onDisconnect: () -> Unit
) {
    if (authorizing) {
        AliyunAuthorizationWebView(
            loading = loading,
            onCancel = onCancelAuthorization,
            onAuthorized = onAuthorized
        )
        return
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Cloud, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        "连接阿里云盘",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (connected) "阿里云盘已经连接，可重新授权或解除连接。"
                        else "使用阿里云盘官方页面授权，无需开发者账号，也无需手动配置 WebDAV。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("授权后可以", fontWeight = FontWeight.Bold)
                    Text("• 浏览阿里云盘中的视频和音频\n• 在线播放、拖动进度和续播\n• 缓存、封面取帧与清晰度识别")
                    Text(
                        "登录和令牌续期由 OpenList 社区服务 api.oplist.org 中转；SweetVideo 仅开放浏览、播放和缓存功能。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (connected) {
                Spacer(Modifier.height(14.dp))
                OutlinedButton(
                    onClick = onDisconnect,
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("解除阿里云盘连接")
                }
            }
            Text(
                "可随时在阿里云盘 App 的“隐私设置 → 授权管理 → OpenList”中撤销授权。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp)
            )
            error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
        HorizontalDivider()
        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            TextButton(onClick = onCancel, enabled = !loading) { Text("取消") }
            Button(
                enabled = !loading,
                onClick = onStartAuthorization
            ) {
                if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(if (connected) "重新授权" else "授权并连接")
            }
        }
    }
}

@Composable
private fun QuarkConnectionScreen(
    connected: Boolean,
    authorizing: Boolean,
    loading: Boolean,
    error: String?,
    qrImageBase64: String?,
    onCancel: () -> Unit,
    onCancelAuthorization: () -> Unit,
    onStartAuthorization: () -> Unit,
    onDisconnect: () -> Unit
) {
    if (authorizing) {
        val qrBitmap = remember(qrImageBase64) {
            qrImageBase64?.let(::decodeQuarkQrBitmap)
        }
        Column(Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(12.dp)
            ) {
                IconButton(onClick = onCancelAuthorization) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "取消扫码")
                }
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    Text("夸克网盘扫码登录", fontWeight = FontWeight.Bold)
                    Text(
                        "请使用夸克 App 扫描二维码并确认登录",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }
            HorizontalDivider()
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp)
            ) {
                if (qrBitmap != null) {
                    Surface(
                        color = androidx.compose.ui.graphics.Color.White,
                        shape = MaterialTheme.shapes.large
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "夸克登录二维码",
                            modifier = Modifier.size(280.dp).padding(12.dp)
                        )
                    }
                } else {
                    Text("二维码解析失败，请重新获取", color = MaterialTheme.colorScheme.error)
                }
                Text("等待扫码确认…", fontWeight = FontWeight.Bold)
                Text(
                    "实验功能：使用逆向 QuarkTV 接口，可能随时失效或触发账号风控。授权码和刷新令牌会经 api.extscreen.com 的 HTTPS 服务交换，请优先使用测试账号。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
            HorizontalDivider()
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                TextButton(onClick = onCancelAuthorization) { Text("取消") }
                Button(onClick = onStartAuthorization, enabled = !loading) {
                    Text("重新获取二维码")
                }
            }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Cloud, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        "连接夸克网盘（实验）",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (connected) "夸克网盘已经连接，可重新扫码或解除连接。"
                        else "使用夸克 App 扫码，不需要填写 WebDAV、Cookie 或 Token。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("实验功能说明", fontWeight = FontWeight.Bold)
                    Text("• 扫码后可浏览、导入、播放和离线缓存\n• 不支持上传、删除或修改网盘文件\n• 接口可能失效，速度受账号权益限制")
                    Text(
                        "该功能并非夸克官方开放 API。登录令牌交换依赖第三方 api.extscreen.com；本版本已强制使用 HTTPS。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (connected) {
                Spacer(Modifier.height(14.dp))
                OutlinedButton(
                    onClick = onDisconnect,
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("解除夸克网盘连接") }
            }
            error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
        HorizontalDivider()
        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            TextButton(onClick = onCancel, enabled = !loading) { Text("取消") }
            Button(enabled = !loading, onClick = onStartAuthorization) {
                if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(if (connected) "重新扫码" else "扫码并连接")
            }
        }
    }
}

private fun decodeQuarkQrBitmap(base64: String): Bitmap? = runCatching {
    val bytes = Base64.decode(base64, Base64.DEFAULT)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}.getOrNull()

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AliyunAuthorizationWebView(
    loading: Boolean,
    onCancel: () -> Unit,
    onAuthorized: (String) -> Unit
) {
    val context = LocalContext.current
    val oauthClient = remember { AliyunOAuthClient() }
    var authorizationUrl by remember { mutableStateOf<String?>(null) }
    var pageLoading by remember { mutableStateOf(true) }
    var handled by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun handleUrl(url: String): Boolean {
        val result = parseAliyunOAuthResult(url)
        if (result != null && !handled) {
            handled = true
            onAuthorized(result.refreshToken)
            return true
        }
        return false
    }

    LaunchedEffect(Unit) {
        runCatching { oauthClient.authorizationSession() }
            .onSuccess { session ->
                CookieManager.getInstance().apply {
                    setAcceptCookie(true)
                    session.cookies.forEach { cookie ->
                        setCookie(ALIYUN_OAUTH_COOKIE_ORIGIN, cookie)
                    }
                    flush()
                }
                authorizationUrl = session.url
            }
            .onFailure { failure ->
                pageLoading = false
                error = failure.message ?: "阿里云盘授权地址加载失败"
            }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        ) {
            IconButton(onClick = onCancel, enabled = !loading) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "取消授权")
            }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text("阿里云盘授权", fontWeight = FontWeight.Bold)
                Text(
                    "请确认登录页面域名属于阿里云盘或 api.oplist.org",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (pageLoading || loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        }
        HorizontalDivider()
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
        }
        val targetUrl = authorizationUrl
        if (targetUrl == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (error == null) CircularProgressIndicator()
            }
        } else {
            AndroidView(
                factory = { androidContext ->
                    WebView(androidContext).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.setSupportMultipleWindows(false)
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(
                                view: WebView?,
                                url: String?,
                                favicon: Bitmap?
                            ) {
                                pageLoading = true
                                url?.let(::handleUrl)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                pageLoading = false
                                url?.let(::handleUrl)
                            }

                            override fun doUpdateVisitedHistory(
                                view: WebView?,
                                url: String?,
                                isReload: Boolean
                            ) {
                                url?.let(::handleUrl)
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView,
                                request: WebResourceRequest
                            ): Boolean {
                                val uri = request.url
                                if (handleUrl(uri.toString())) return true
                                if (uri.scheme !in listOf("http", "https")) {
                                    return runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                        true
                                    }.getOrDefault(true)
                                }
                                if (!isAllowedAliyunAuthHost(uri.host)) {
                                    error = "已阻止未知登录域名：${uri.host.orEmpty()}"
                                    return true
                                }
                                return false
                            }
                        }
                        loadUrl(targetUrl)
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    }
}

@Composable
private fun WebDavFileRow(
    file: WebDavCloudFile,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick
        )
            .padding(horizontal = 18.dp, vertical = 13.dp)
    ) {
        Icon(
            when {
                file.isDirectory -> Icons.Rounded.Folder
                file.isAudio -> Icons.Rounded.MusicNote
                else -> Icons.Rounded.Movie
            },
            null,
            tint = if (file.isDirectory) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (file.isDirectory) {
                Text(
                    if (selected) "已选择整个文件夹" else "长按选择整个文件夹",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    webDavSizeText(file.sizeBytes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (selected) {
            Icon(Icons.Rounded.CheckCircle, "已选择", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

private fun webDavParentPath(path: String): String {
    val parent = path.trimEnd('/').substringBeforeLast('/', "")
    return if (parent.isBlank()) "/" else parent
}

private fun webDavSizeText(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> "%.1f GB".format(bytes / 1073741824.0)
    bytes >= 1024L * 1024L -> "%.0f MB".format(bytes / 1048576.0)
    bytes > 0 -> "${bytes / 1024L} KB"
    else -> "未知大小"
}
