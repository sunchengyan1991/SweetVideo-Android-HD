@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)

package cn.yebing.sweetvideo.android.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import cn.yebing.sweetvideo.android.BuildConfig
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduCloudFile
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduImportRequest
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduNetdiskClient
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduSessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun BaiduCloudPickerDialog(
    onDismiss: () -> Unit,
    onImport: (BaiduImportRequest) -> Unit
) {
    val context = LocalContext.current
    val sessionStore = remember { BaiduSessionStore(context.applicationContext) }
    val client = remember { BaiduNetdiskClient(sessionStore) }
    var authorized by remember { mutableStateOf(client.hasUsableSession) }
    var currentPath by remember { mutableStateOf("/") }
    var files by remember { mutableStateOf<List<BaiduCloudFile>>(emptyList()) }
    var selectedItems by remember {
        mutableStateOf<Map<Long, BaiduCloudFile>>(emptyMap())
    }
    var loading by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var importProgress by remember { mutableStateOf("") }
    var importJob by remember { mutableStateOf<Job?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun load(path: String) {
        loading = true
        error = null
        scope.launch {
            runCatching { client.listDirectory(path) }
                .onSuccess { page ->
                    currentPath = path
                    files = page.files.filter { it.isDirectory || it.isPlayableMedia }
                    loading = false
                }
                .onFailure { failure ->
                    loading = false
                    error = failure.message ?: "网盘目录加载失败"
                    if (!client.hasUsableSession) authorized = false
                }
        }
    }

    LaunchedEffect(authorized) {
        if (authorized) load(currentPath)
    }

    if (!authorized) {
        BaiduAuthorizationDialog(
            client = client,
            onDismiss = onDismiss,
            onAuthorized = { authorized = true }
        )
        return
    }

    BackHandler {
        if (importing) {
            importJob?.cancel()
        } else if (currentPath == "/") {
            onDismiss()
        } else {
            load(parentPath(currentPath))
        }
    }
    val currentMedia = files.filter { !it.isDirectory && it.isPlayableMedia }
    val allCurrentMediaSelected = currentMedia.isNotEmpty() &&
        currentMedia.all { it.fsId in selectedItems }

    GlassDialog(
        onDismissRequest = {
            importJob?.cancel()
            onDismiss()
        },
        modifier = Modifier.fillMaxWidth().fillMaxHeight(0.9f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            IconButton(
                onClick = {
                    if (currentPath == "/") onDismiss() else load(parentPath(currentPath))
                }
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text("百度网盘", fontWeight = FontWeight.Bold)
                Text(
                    currentPath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { load(currentPath) }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "刷新")
            }
            TextButton(
                onClick = {
                    client.signOut()
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                    WebStorage.getInstance().deleteAllData()
                    WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
                    WebViewDatabase.getInstance(context).clearFormData()
                    authorized = false
                    files = emptyList()
                    selectedItems = emptyMap()
                }
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Text("切换账号", Modifier.padding(start = 6.dp))
            }
        }
        HorizontalDivider()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)
        ) {
            Text(
                "点击文件夹进入，长按可递归选择整个文件夹",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                enabled = currentMedia.isNotEmpty() && !importing,
                onClick = {
                    selectedItems = if (allCurrentMediaSelected) {
                        selectedItems - currentMedia.map(BaiduCloudFile::fsId).toSet()
                    } else {
                        selectedItems + currentMedia.associateBy(BaiduCloudFile::fsId)
                    }
                }
            ) {
                Text(if (allCurrentMediaSelected) "取消全选" else "全选音视频")
            }
        }
        HorizontalDivider()

        when {
            loading && files.isEmpty() -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().height(300.dp).padding(top = 100.dp)
                ) {
                    CircularProgressIndicator()
                    Text("正在读取网盘目录…", Modifier.padding(top = 16.dp))
                }
            }
            error != null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().height(280.dp).padding(24.dp)
                ) {
                    Icon(
                        Icons.Rounded.Cloud,
                        contentDescription = null,
                        modifier = Modifier.size(52.dp)
                    )
                    Text(
                        error.orEmpty(),
                        modifier = Modifier.padding(top = 16.dp),
                        color = MaterialTheme.colorScheme.error
                    )
                    Button(onClick = { load(currentPath) }, Modifier.padding(top = 16.dp)) {
                        Text("重新加载")
                    }
                }
            }
            files.isEmpty() -> {
                Text(
                    "这个目录中没有可添加的音视频",
                    modifier = Modifier.fillMaxWidth().height(260.dp).padding(28.dp)
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth()
                        .weight(1f)
                        .heightIn(min = 220.dp)
                ) {
                    items(files, key = { "${it.fsId}:${it.path}" }) { file ->
                        val selected = file.fsId in selectedItems
                        Surface(
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            modifier = Modifier.fillMaxWidth().combinedClickable(
                                onClick = {
                                    if (file.isDirectory) {
                                        load(file.path)
                                    } else {
                                        selectedItems = if (selected) {
                                            selectedItems - file.fsId
                                        } else {
                                            selectedItems + (file.fsId to file)
                                        }
                                    }
                                },
                                onLongClick = if (file.isDirectory) {
                                    {
                                        selectedItems = if (selected) {
                                            selectedItems - file.fsId
                                        } else {
                                            selectedItems + (file.fsId to file)
                                        }
                                    }
                                } else {
                                    null
                                }
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 13.dp)
                            ) {
                                Icon(
                                    when {
                                        file.isDirectory -> Icons.Rounded.Folder
                                        file.isAudio -> Icons.Rounded.MusicNote
                                        else -> Icons.Rounded.Movie
                                    },
                                    contentDescription = null,
                                    tint = if (file.isDirectory) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                    Text(
                                        file.name,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (file.isDirectory) {
                                        Text(
                                            if (selected) "已选择整个文件夹" else "长按选择整个文件夹",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    } else {
                                        Text(
                                            cloudFileDescription(file),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (selected) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "已选择",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Text(
                when {
                    importing -> importProgress
                    selectedItems.isEmpty() -> "请选择音视频或长按选择文件夹"
                    else -> "已选 ${selectedItems.size} 项"
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (importing) {
                CircularProgressIndicator(Modifier.size(22.dp))
                TextButton(onClick = { importJob?.cancel() }) { Text("停止") }
            } else {
                TextButton(onClick = onDismiss) { Text("取消") }
            }
            Spacer(Modifier.size(8.dp))
            Button(
                enabled = selectedItems.isNotEmpty() && !importing,
                onClick = {
                    val selection = selectedItems.values.toList()
                    importJob = scope.launch {
                        importing = true
                        error = null
                        try {
                            val selectedDirectories = selection.filter(BaiduCloudFile::isDirectory)
                            val discovered = selection
                                .filter { !it.isDirectory && it.isPlayableMedia }
                                .associateByTo(linkedMapOf(), BaiduCloudFile::fsId)
                            val pending = ArrayDeque(
                                selectedDirectories.map(BaiduCloudFile::path)
                            )
                            val visited = mutableSetOf<String>()
                            while (pending.isNotEmpty()) {
                                val directory = pending.removeFirst()
                                if (!visited.add(directory)) continue
                                if (visited.size > MAX_RECURSIVE_DIRECTORIES) {
                                    error = "所选目录层级过多，请分批导入"
                                    return@launch
                                }
                                importProgress =
                                    "正在扫描 ${visited.size} 个文件夹 · ${discovered.size} 个音视频"
                                val page = client.listDirectory(directory)
                                page.files.forEach { child ->
                                    if (child.isDirectory) {
                                        pending.addLast(child.path)
                                    } else if (child.isPlayableMedia) {
                                        discovered[child.fsId] = child
                                    }
                                }
                            }
                            if (discovered.isEmpty()) {
                                error = "所选项目中没有可导入的音视频"
                            } else {
                                onImport(
                                    BaiduImportRequest(
                                        files = discovered.values.toList(),
                                        directoryRoots = selectedDirectories
                                            .map(BaiduCloudFile::path)
                                    )
                                )
                            }
                        } catch (_: CancellationException) {
                            importProgress = "已停止扫描"
                        } catch (failure: Exception) {
                            error = failure.message ?: "递归读取网盘目录失败"
                            if (!client.hasUsableSession) authorized = false
                        } finally {
                            importing = false
                            importJob = null
                        }
                    }
                }
            ) {
                Text(
                    if (selectedItems.isEmpty()) {
                        "确定添加"
                    } else {
                        "确定添加（${selectedItems.size}）"
                    }
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun BaiduAuthorizationDialog(
    client: BaiduNetdiskClient,
    onDismiss: () -> Unit,
    onAuthorized: () -> Unit
) {
    var error by remember { mutableStateOf<String?>(null) }
    var scanLogin by remember { mutableStateOf(true) }

    GlassDialog(onDismissRequest = onDismiss, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Icon(Icons.Rounded.Cloud, contentDescription = null)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("登录百度网盘", fontWeight = FontWeight.Bold)
                    Text(
                        if (scanLogin) {
                            "请使用百度网盘 App 扫描二维码并确认授权"
                        } else {
                            "这是百度官方授权页面，流心播放器不会读取你的密码"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
            if (!client.isConfigured) {
                Text(
                    "当前安装包未配置百度网盘 AppKey。",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(20.dp)
                )
                return@Column
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                if (scanLogin) {
                    Button(
                        onClick = {},
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("扫码登录")
                    }
                    OutlinedButton(
                        onClick = {
                            error = null
                            scanLogin = false
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("网页登录")
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            error = null
                            scanLogin = true
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("扫码登录")
                    }
                    Button(
                        onClick = {},
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("网页登录")
                    }
                }
            }
            error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
                )
            }
            key(scanLogin) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().height(540.dp),
                    factory = { context ->
                        WebView(context).apply {
                            val authorizationWebView = this
                            CookieManager.getInstance().apply {
                                setAcceptCookie(true)
                                setAcceptThirdPartyCookies(authorizationWebView, true)
                                flush()
                            }
                            settings.javaScriptEnabled = true
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.setSupportMultipleWindows(false)
                            settings.loadsImagesAutomatically = true
                            settings.blockNetworkImage = false
                            settings.mixedContentMode =
                                WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.builtInZoomControls = false
                            settings.displayZoomControls = false
                            if (scanLogin) {
                                settings.userAgentString = DESKTOP_USER_AGENT
                            }
                            clearCache(true)
                            clearHistory()
                            webViewClient = object : WebViewClient() {
                                private fun inspect(url: String): Boolean {
                                    if (client.acceptAuthorizationRedirect(url)) {
                                        onAuthorized()
                                        return true
                                    }
                                    if ("error=" in url) {
                                        error = Uri.parse(url.replace("#", "?"))
                                            .getQueryParameter("error_description")
                                            ?: "百度网盘授权未完成"
                                    }
                                    return false
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean = request?.url?.toString()?.let(::inspect) == true

                                override fun onPageStarted(
                                    view: WebView?,
                                    url: String?,
                                    favicon: Bitmap?
                                ) {
                                    url?.let(::inspect)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    url?.let(::inspect)
                                    view?.evaluateJavascript("window.location.href") { value ->
                                        val actual = value.trim('"')
                                            .replace("\\u003d", "=")
                                            .replace("\\u0026", "&")
                                        inspect(actual)
                                    }
                                }
                            }
                            loadUrl(client.authorizationUrl(scanLogin))
                        }
                    }
                )
            }
        }
    }
}

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/126.0 Safari/537.36"
private const val MAX_RECURSIVE_DIRECTORIES = 5_000

private fun parentPath(path: String): String {
    val clean = path.trimEnd('/')
    val parent = clean.substringBeforeLast('/', "")
    return if (parent.isBlank()) "/" else parent
}

private fun cloudFileDescription(file: BaiduCloudFile): String {
    val size = when {
        file.sizeBytes >= 1024L * 1024L * 1024L ->
            "%.1f GB".format(file.sizeBytes / 1073741824.0)
        file.sizeBytes >= 1024L * 1024L ->
            "%.0f MB".format(file.sizeBytes / 1048576.0)
        else -> "${file.sizeBytes / 1024L} KB"
    }
    val duration = if (file.durationMs > 0) {
        val seconds = file.durationMs / 1000
        "%02d:%02d".format(seconds / 60, seconds % 60)
    } else {
        "未知时长"
    }
    return "$duration · $size"
}
