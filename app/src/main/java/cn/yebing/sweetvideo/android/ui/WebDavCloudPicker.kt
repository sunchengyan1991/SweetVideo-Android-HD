@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package cn.yebing.sweetvideo.android.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavAccount
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavClient
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavCloudFile
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavImportRequest
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavSessionStore
import cn.yebing.sweetvideo.android.cloud.aliyun.AliyunOAuthClient
import cn.yebing.sweetvideo.android.cloud.aliyun.ALIYUN_OAUTH_COOKIE_ORIGIN
import cn.yebing.sweetvideo.android.cloud.aliyun.EmbeddedOpenListManager
import cn.yebing.sweetvideo.android.cloud.aliyun.isAllowedAliyunAuthHost
import cn.yebing.sweetvideo.android.cloud.aliyun.parseAliyunOAuthResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun WebDavCloudPickerDialog(
    onDismiss: () -> Unit,
    onImport: (WebDavImportRequest) -> Unit
) {
    val context = LocalContext.current
    val store = remember { WebDavSessionStore(context.applicationContext) }
    val client = remember { WebDavClient() }
    val openList = remember { EmbeddedOpenListManager(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var account by remember { mutableStateOf(openList.account()) }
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
                    error = failure.message ?: "阿里云盘目录加载失败"
                    loading = false
                }
        }
    }

    LaunchedEffect(account?.id, editingAccount, authorizing) {
        if (account != null && !editingAccount) load(currentPath)
    }

    BackHandler {
        when {
            importing -> importJob?.cancel()
            authorizing -> authorizing = false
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
                AliyunConnectionScreen(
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
                            Text("阿里云盘", fontWeight = FontWeight.Bold)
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
                                importing = true
                                progress = "正在递归读取当前文件夹…"
                                error = null
                                importJob = scope.launch {
                                    runCatching {
                                        client.collectPlayableMedia(active, currentPath)
                                    }.onSuccess { media ->
                                        importing = false
                                        onImport(
                                            WebDavImportRequest(
                                                accountId = active.id,
                                                files = media,
                                                directoryRoots = listOf(currentPath)
                                            )
                                        )
                                    }.onFailure { failure ->
                                        importing = false
                                        error = failure.message ?: "文件夹导入失败"
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("导入当前文件夹")
                        }
                        Button(
                            enabled = selected.isNotEmpty() && !importing,
                            onClick = {
                                onImport(
                                    WebDavImportRequest(
                                        accountId = active.id,
                                        files = selected.values.toList()
                                    )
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
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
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
            if (!file.isDirectory) {
                Text(
                    webDavSizeText(file.sizeBytes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!file.isDirectory && selected) {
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
