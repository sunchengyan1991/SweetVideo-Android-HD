package cn.yebing.sweetvideo.android

import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.yebing.sweetvideo.android.ui.HomeScreen
import cn.yebing.sweetvideo.android.ui.BaiduCloudPickerDialog
import cn.yebing.sweetvideo.android.ui.PlayerScreen
import cn.yebing.sweetvideo.android.ui.WebDavCloudPickerDialog
import cn.yebing.sweetvideo.android.ui.QuarkCloudPickerDialog
import cn.yebing.sweetvideo.android.ui.theme.SweetVideoTheme
import cn.yebing.sweetvideo.android.model.VideoSourceType

@androidx.media3.common.util.UnstableApi
class MainActivity : ComponentActivity() {
    private val viewModel: SweetVideoViewModel by viewModels()
    private var incomingVideoUri by mutableStateOf<Uri?>(null)
    private var pendingSubtitleVideoUri by mutableStateOf<String?>(null)
    private var playerVisible = false
    private var requestedDarkTheme: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        updateSystemBars()
        incomingVideoUri = extractVideoUri(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            var baiduPickerOpen by remember { mutableStateOf(false) }
            var webDavPickerOpen by remember { mutableStateOf(false) }
            var quarkPickerOpen by remember { mutableStateOf(false) }
            var pendingCacheMoveUris by remember { mutableStateOf<Set<String>>(emptySet()) }

            LaunchedEffect(incomingVideoUri, state.isLoading) {
                val uri = incomingVideoUri ?: return@LaunchedEffect
                if (state.videos.none { it.uri == uri.toString() }) {
                    persistReadPermission(uri)
                    viewModel.addVideos(listOf(uri))
                } else if (!state.isLoading) {
                    state.videos.firstOrNull { it.uri == uri.toString() }?.let(viewModel::play)
                    incomingVideoUri = null
                }
            }

            val pickVideos = androidx.activity.compose.rememberLauncherForActivityResult(
                ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                uris.forEach(::persistReadPermission)
                viewModel.addVideos(uris)
            }
            val pickVideoLibrary = androidx.activity.compose.rememberLauncherForActivityResult(
                ActivityResultContracts.PickMultipleVisualMedia(200)
            ) { uris ->
                uris.forEach(::persistReadPermission)
                viewModel.addVideos(uris)
            }
            val pickDownloads = androidx.activity.compose.rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                val uris = collectResultUris(result.data)
                uris.forEach(::persistReadPermission)
                viewModel.addVideos(uris)
            }
            val pickAudio = androidx.activity.compose.rememberLauncherForActivityResult(
                ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                uris.forEach(::persistReadPermission)
                viewModel.addVideos(uris)
            }
            val pickFolder = androidx.activity.compose.rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocumentTree()
            ) { uri ->
                uri ?: return@rememberLauncherForActivityResult
                persistReadPermission(uri)
                viewModel.addFolder(uri)
            }
            val pickSubtitle = androidx.activity.compose.rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                val videoUri = pendingSubtitleVideoUri
                pendingSubtitleVideoUri = null
                if (uri != null && videoUri != null) {
                    persistReadPermission(uri)
                    viewModel.setSubtitle(videoUri, uri)
                }
            }
            val pickCacheMoveDestination =
                androidx.activity.compose.rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocumentTree()
                ) { uri ->
                    val targets = pendingCacheMoveUris
                    pendingCacheMoveUris = emptySet()
                    if (uri != null && targets.isNotEmpty()) {
                        persistReadPermission(uri)
                        viewModel.moveOfflineCaches(targets, uri)
                    }
                }

            SweetVideoTheme(darkTheme = state.darkTheme) {
                val current = state.currentVideo
                LaunchedEffect(current != null, state.darkTheme) {
                    playerVisible = current != null
                    requestedDarkTheme = state.darkTheme
                    updateSystemBars()
                }
                if (current != null) {
                    PlayerScreen(
                        video = current,
                        playlist = state.visibleVideos.ifEmpty { state.videos },
                        keepScreenOn = state.keepScreenOn,
                        gestureControl = state.gestureControl,
                        onBack = viewModel::closePlayer,
                        onSaveProgress = viewModel::saveProgress,
                        onFlushProgress = viewModel::flushProgress,
                        onPlayVideo = viewModel::play,
                        onRetryCloudPlayback = viewModel::retryCloudPlayback
                    )
                } else {
                    HomeScreen(
                        state = state,
                        onSearchChange = viewModel::updateSearch,
                        onSelectFolder = viewModel::selectFolder,
                        onSelectSection = viewModel::selectSection,
                        onDisplayModeChange = viewModel::setDisplayMode,
                        onSort = viewModel::setSort,
                        onFolderSort = viewModel::setFolderSort,
                        onFolderSortDirection = viewModel::toggleFolderSortDirection,
                        onFolderSortLock = viewModel::setFolderSortLocked,
                        onReorderFolder = viewModel::reorderFolder,
                        onPlay = viewModel::play,
                        onRemove = viewModel::removeVideo,
                        onPickVideos = {
                            pickVideos.launch(
                                arrayOf(
                                    "video/*",
                                    "application/octet-stream"
                                )
                            )
                        },
                        onPickVideoLibrary = {
                            pickVideoLibrary.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        onPickDownloads = {
                            pickDownloads.launch(createDownloadsPickerIntent())
                        },
                        onPickAudio = {
                            pickAudio.launch(arrayOf("audio/*", "application/ogg"))
                        },
                        onPickFolder = { pickFolder.launch(null) },
                        onPickBaiduNetdisk = { baiduPickerOpen = true },
                        onPickAliyunNetdisk = { webDavPickerOpen = true },
                        onPickQuarkNetdisk = { quarkPickerOpen = true },
                        onCreateFolder = viewModel::createFolder,
                        onRenameFolder = viewModel::renameFolder,
                        onMoveFolder = viewModel::moveFolder,
                        onLockedFolderMove = viewModel::showFolderSortLockedNotice,
                        onDeleteFolder = viewModel::deleteFolder,
                        onRenameVideo = viewModel::renameVideo,
                        onMoveVideos = viewModel::moveVideos,
                        onDeleteSourceVideo = viewModel::deleteSourceVideo,
                        onStartMultiSelect = viewModel::startMultiSelect,
                        onToggleVideoSelection = viewModel::toggleVideoSelection,
                        onSelectAllVideos = viewModel::selectAllVisibleVideos,
                        onClearMultiSelect = viewModel::clearMultiSelect,
                        onRemoveSelectedVideos = viewModel::removeSelectedVideos,
                        onCacheSelectedVideos = viewModel::cacheSelectedVideos,
                        onCacheVideo = viewModel::cacheVideo,
                        onCancelOfflineCache = viewModel::cancelOfflineCache,
                        onCancelOfflineCaches = viewModel::cancelOfflineCaches,
                        onRemoveOfflineCache = viewModel::removeOfflineCache,
                        onMoveOfflineCaches = { uris ->
                            pendingCacheMoveUris = uris.toSet()
                            pickCacheMoveDestination.launch(null)
                        },
                        onRemoveOfflineCaches = viewModel::removeOfflineCaches,
                        onPickSubtitle = { videoUri ->
                            pendingSubtitleVideoUri = videoUri
                            pickSubtitle.launch(
                                arrayOf(
                                    "application/x-subrip",
                                    "text/vtt",
                                    "text/plain",
                                    "application/octet-stream"
                                )
                            )
                        },
                        onRemoveSubtitle = { videoUri -> viewModel.setSubtitle(videoUri, null) },
                        onOpenExternalPlayer = ::openWithOtherPlayer,
                        onOpenFileLocation = ::openFileLocation,
                        onNoticeShown = viewModel::clearNotice,
                        onThemeChange = viewModel::setDarkTheme,
                        onKeepScreenOnChange = viewModel::setKeepScreenOn,
                        onGestureControlChange = viewModel::setGestureControl,
                        onShowHomeFolderChange = viewModel::setShowHomeFolder,
                        onCacheConcurrencyChange = viewModel::setCacheConcurrency
                    )
                    if (baiduPickerOpen) {
                        BaiduCloudPickerDialog(
                            onDismiss = { baiduPickerOpen = false },
                            onImport = { request ->
                                baiduPickerOpen = false
                                viewModel.addBaiduImport(request)
                            }
                        )
                    }
                    if (webDavPickerOpen) {
                        WebDavCloudPickerDialog(
                            onDismiss = { webDavPickerOpen = false },
                            onConnected = {
                                viewModel.onEmbeddedCloudReconnected(
                                    VideoSourceType.ALIYUN_WEBDAV
                                )
                            },
                            onImport = { request ->
                                webDavPickerOpen = false
                                viewModel.addWebDavImport(request)
                            }
                        )
                    }
                    if (quarkPickerOpen) {
                        QuarkCloudPickerDialog(
                            onDismiss = { quarkPickerOpen = false },
                            onConnected = {
                                viewModel.onEmbeddedCloudReconnected(VideoSourceType.QUARK_TV)
                            },
                            onImport = { request ->
                                quarkPickerOpen = false
                                viewModel.addWebDavImport(request)
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingVideoUri = extractVideoUri(intent)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateSystemBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) updateSystemBars()
    }

    private fun updateSystemBars() {
        val portraitHome = !playerVisible &&
            resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        WindowInsetsControllerCompat(window, window.decorView).apply {
            if (portraitHome) {
                show(WindowInsetsCompat.Type.systemBars())
                val systemDarkTheme = (
                    resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                    ) == Configuration.UI_MODE_NIGHT_YES
                val darkTheme = requestedDarkTheme ?: systemDarkTheme
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            } else {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    private fun extractVideoUri(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        return intent.data
    }

    private fun collectResultUris(intent: Intent?): List<Uri> = buildList {
        intent?.data?.let(::add)
        val clipData = intent?.clipData
        if (clipData != null) {
            for (index in 0 until clipData.itemCount) {
                add(clipData.getItemAt(index).uri)
            }
        }
    }.distinct()

    private fun createDownloadsPickerIntent(): Intent {
        return Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "video/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf("video/*", "application/octet-stream")
            )
            putExtra(
                DocumentsContract.EXTRA_INITIAL_URI,
                Uri.parse(
                    "content://com.android.externalstorage.documents/document/" +
                        "primary%3ADownload"
                )
            )
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
    }

    private fun openWithOtherPlayer(uriValue: String) {
        val uri = Uri.parse(uriValue)
        val mimeType = contentResolver.getType(uri) ?: "video/*"
        val target = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(target, "使用其他播放器").apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                putExtra(
                    Intent.EXTRA_EXCLUDE_COMPONENTS,
                    arrayOf(ComponentName(this@MainActivity, MainActivity::class.java))
                )
            }
        }
        runCatching { startActivity(chooser) }
    }

    private fun openFileLocation(uriValue: String) {
        val uri = Uri.parse(uriValue)
        val parentUri = runCatching {
            val authority = requireNotNull(uri.authority)
            val documentId = DocumentsContract.getDocumentId(uri)
            val parentId = documentId.substringBeforeLast('/', documentId)
            DocumentsContract.buildDocumentUri(authority, parentId)
        }.getOrNull()
        val folderIntent = parentUri?.let {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(it, DocumentsContract.Document.MIME_TYPE_DIR)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val opened = folderIntent != null && runCatching {
            startActivity(folderIntent)
            true
        }.getOrDefault(false)
        if (!opened) {
            val fallback = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "video/*"
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, parentUri ?: uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching { startActivity(fallback) }
        }
    }

    private fun persistReadPermission(uri: Uri) {
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }.recoverCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }
}
