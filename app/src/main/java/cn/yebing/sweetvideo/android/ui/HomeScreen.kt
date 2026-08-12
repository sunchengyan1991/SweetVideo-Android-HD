@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package cn.yebing.sweetvideo.android.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import cn.yebing.sweetvideo.android.DisplayMode
import cn.yebing.sweetvideo.android.FolderSortMode
import cn.yebing.sweetvideo.android.HomeSection
import cn.yebing.sweetvideo.android.BuildConfig
import cn.yebing.sweetvideo.android.R
import cn.yebing.sweetvideo.android.SortMode
import cn.yebing.sweetvideo.android.SweetVideoUiState
import cn.yebing.sweetvideo.android.buildFolderSidebarData
import cn.yebing.sweetvideo.android.calculateFolderVideoCounts
import cn.yebing.sweetvideo.android.expandedFolderPathIds
import cn.yebing.sweetvideo.android.shouldShowLibraryLoadingSkeleton
import cn.yebing.sweetvideo.android.data.OfflineCacheManager
import cn.yebing.sweetvideo.android.data.OfflineCacheState
import cn.yebing.sweetvideo.android.data.OfflineCacheStatus
import cn.yebing.sweetvideo.android.model.HOME_FOLDER_ID
import cn.yebing.sweetvideo.android.model.LibraryFolder
import cn.yebing.sweetvideo.android.model.VideoItem
import cn.yebing.sweetvideo.android.model.VideoSourceType
import cn.yebing.sweetvideo.android.model.cloudLabel
import cn.yebing.sweetvideo.android.ui.theme.SweetTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    state: SweetVideoUiState,
    onSearchChange: (String) -> Unit,
    onSelectFolder: (String) -> Unit,
    onSelectSection: (HomeSection) -> Unit,
    onDisplayModeChange: (DisplayMode) -> Unit,
    onSort: (SortMode) -> Unit,
    onFolderSort: (FolderSortMode) -> Unit,
    onFolderSortDirection: () -> Unit,
    onFolderSortLock: (Boolean) -> Unit,
    onReorderFolder: (String, Int) -> Unit,
    onPlay: (VideoItem) -> Unit,
    onRemove: (String) -> Unit,
    onPickVideos: () -> Unit,
    onPickVideoLibrary: () -> Unit,
    onPickDownloads: () -> Unit,
    onPickAudio: () -> Unit,
    onPickFolder: () -> Unit,
    onPickBaiduNetdisk: () -> Unit,
    onPickAliyunNetdisk: () -> Unit,
    onPickQuarkNetdisk: () -> Unit,
    onCreateFolder: (String, String?) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onMoveFolder: (String, String?) -> Unit,
    onLockedFolderMove: () -> Unit,
    onDeleteFolder: (String) -> Unit,
    onRenameVideo: (String, String) -> Unit,
    onMoveVideos: (Collection<String>, String) -> Unit,
    onDeleteSourceVideo: (String) -> Unit,
    onStartMultiSelect: (String) -> Unit,
    onToggleVideoSelection: (String) -> Unit,
    onSelectAllVideos: () -> Unit,
    onClearMultiSelect: () -> Unit,
    onRemoveSelectedVideos: () -> Unit,
    onCacheSelectedVideos: () -> Unit,
    onCacheVideo: (String) -> Unit,
    onCancelOfflineCache: (String) -> Unit,
    onCancelOfflineCaches: (Collection<String>) -> Unit,
    onRemoveOfflineCache: (String) -> Unit,
    onMoveOfflineCaches: (Collection<String>) -> Unit,
    onRemoveOfflineCaches: (Collection<String>) -> Unit,
    onPickSubtitle: (String) -> Unit,
    onRemoveSubtitle: (String) -> Unit,
    onOpenExternalPlayer: (String) -> Unit,
    onOpenFileLocation: (String) -> Unit,
    onNoticeShown: () -> Unit,
    onThemeChange: (Boolean?) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onGestureControlChange: (Boolean) -> Unit,
    onShowHomeFolderChange: (Boolean) -> Unit,
    onCacheConcurrencyChange: (Int) -> Unit
) {
    val focusManager = LocalFocusManager.current
    var searchFocused by remember { mutableStateOf(false) }
    var searchBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .pointerInput(searchFocused, searchBoundsInRoot) {
                if (!searchFocused) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial
                    )
                    if (
                        shouldDismissSearchFocus(
                            searchFocused = searchFocused,
                            searchBounds = searchBoundsInRoot,
                            tapPosition = down.position
                        )
                    ) {
                        focusManager.clearFocus(force = true)
                    }
                }
            }
    ) {
        val permanentSidebar = maxWidth >= 720.dp && maxWidth > maxHeight
        val compactLandscape = permanentSidebar
        val portraitMode = maxHeight >= maxWidth
        val darkSurface = state.darkTheme ?: isSystemInDarkTheme()
        var drawerOpen by remember { mutableStateOf(false) }
        var createFolderOpen by remember { mutableStateOf(false) }
        var importOptionsOpen by remember { mutableStateOf(false) }
        var folderForActions by remember { mutableStateOf<LibraryFolder?>(null) }
        var renameFolderTarget by remember { mutableStateOf<LibraryFolder?>(null) }
        var moveFolderTarget by remember { mutableStateOf<LibraryFolder?>(null) }
        var deleteFolderTarget by remember { mutableStateOf<LibraryFolder?>(null) }
        var videoForActions by remember { mutableStateOf<VideoItem?>(null) }
        var renameVideoTarget by remember { mutableStateOf<VideoItem?>(null) }
        var moveVideoUris by remember { mutableStateOf<Set<String>?>(null) }
        var removeVideoTarget by remember { mutableStateOf<VideoItem?>(null) }
        var deleteSourceTarget by remember { mutableStateOf<VideoItem?>(null) }
        var detailsVideo by remember { mutableStateOf<VideoItem?>(null) }
        var confirmBatchRemove by remember { mutableStateOf(false) }
        val closeDrawer = { drawerOpen = false }
        val openImportOptions = { importOptionsOpen = true }
        val returnFolderId = remember(
            state.folders,
            state.videos,
            state.showHomeFolder,
            state.folderSortMode,
            state.folderAscending
        ) {
            state.folderTabs.firstOrNull()?.id ?: HOME_FOLDER_ID
        }
        val selectedParentFolderId = remember(
            state.section,
            state.folders,
            state.selectedFolderId
        ) {
            if (state.section == HomeSection.LIBRARY) {
                state.selectedParentFolderId
            } else {
                null
            }
        }
        val backgroundBlur by animateDpAsState(
            targetValue = when {
                videoForActions != null -> 8.dp
                else -> 0.dp
            },
            animationSpec = tween(240, easing = FastOutSlowInEasing),
            label = "长按菜单背景模糊"
        )
        val contentScale by animateFloatAsState(
            targetValue = if (drawerOpen && !permanentSidebar) 0.96f else 1f,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 430f),
            label = "抽屉打开内容缩放"
        )

        BackHandler(
            enabled = drawerOpen ||
                state.section == HomeSection.SETTINGS ||
                state.section == HomeSection.CACHE_FILES ||
                state.section == HomeSection.ABOUT ||
                selectedParentFolderId != null
        ) {
            if (drawerOpen) {
                closeDrawer()
            } else if (state.section == HomeSection.CACHE_FILES) {
                onSelectSection(HomeSection.SETTINGS)
            } else if (selectedParentFolderId != null) {
                onSelectFolder(selectedParentFolderId)
            } else {
                onSelectFolder(returnFolderId)
            }
        }

        Row(
            Modifier.fillMaxSize()
                .blur(backgroundBlur)
                .graphicsLayer {
                    scaleX = contentScale
                    scaleY = contentScale
                }
        ) {
            if (permanentSidebar) {
                SweetSideBar(
                    state = state,
                    modifier = Modifier.width(280.dp).fillMaxHeight(),
                    compactTop = compactLandscape,
                    onSelectFolder = onSelectFolder,
                    onSelectSection = onSelectSection,
                    onOpenImport = openImportOptions,
                    onPickFolder = onPickFolder,
                    onNewFolder = { createFolderOpen = true },
                    onFolderLongPress = { folderForActions = it },
                    onFolderSort = onFolderSort,
                    onFolderSortDirection = onFolderSortDirection,
                    onFolderSortLock = onFolderSortLock,
                    onReorderFolder = onReorderFolder
                )
            }
            MainPane(
                state = state,
                showMenu = !permanentSidebar,
                onOpenMenu = { drawerOpen = true },
                onSearchChange = onSearchChange,
                onSelectFolder = onSelectFolder,
                onSelectSection = onSelectSection,
                onDisplayModeChange = onDisplayModeChange,
                onSort = onSort,
                onPlay = onPlay,
                onOpenImport = openImportOptions,
                onPickFolder = onPickFolder,
                onNewFolder = { createFolderOpen = true },
                onFolderLongPress = { folderForActions = it },
                onVideoLongPress = { videoForActions = it },
                onToggleVideoSelection = onToggleVideoSelection,
                onSelectAllVideos = onSelectAllVideos,
                onClearMultiSelect = onClearMultiSelect,
                onMoveSelectedVideos = { moveVideoUris = state.selectedVideoUris },
                onRemoveSelectedVideos = { confirmBatchRemove = true },
                onCacheSelectedVideos = onCacheSelectedVideos,
                onNoticeShown = onNoticeShown,
                onThemeChange = onThemeChange,
                onKeepScreenOnChange = onKeepScreenOnChange,
                onGestureControlChange = onGestureControlChange,
                onShowHomeFolderChange = onShowHomeFolderChange,
                onCacheConcurrencyChange = onCacheConcurrencyChange,
                onCancelOfflineCaches = onCancelOfflineCaches,
                onMoveOfflineCaches = onMoveOfflineCaches,
                onRemoveOfflineCaches = onRemoveOfflineCaches,
                compactLandscape = compactLandscape,
                portraitMode = portraitMode,
                searchFocused = searchFocused,
                onSearchFocusChange = { searchFocused = it },
                onSearchBoundsChange = { searchBoundsInRoot = it },
                modifier = Modifier.weight(1f)
            )
        }

        if (!permanentSidebar) {
            AnimatedVisibility(
                visible = drawerOpen,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(140))
            ) {
                Box(
                    Modifier.fillMaxSize()
                        .background(
                            Color.Black.copy(alpha = if (darkSurface) 0.28f else 0.16f)
                        )
                        .combinedClickable(onClick = closeDrawer)
                )
            }
            AnimatedVisibility(
                visible = drawerOpen,
                enter = slideInHorizontally(
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 430f)
                ) { -it },
                exit = slideOutHorizontally(tween(210)) { -it }
            ) {
                SweetSideBar(
                    state = state,
                    modifier = Modifier.width(310.dp).fillMaxHeight(),
                    compactTop = false,
                    onSelectFolder = {
                        onSelectFolder(it)
                        closeDrawer()
                    },
                    onSelectSection = {
                        onSelectSection(it)
                        closeDrawer()
                    },
                    onOpenImport = {
                        closeDrawer()
                        importOptionsOpen = true
                    },
                    onPickFolder = {
                        onPickFolder()
                        closeDrawer()
                    },
                    onNewFolder = {
                        closeDrawer()
                        createFolderOpen = true
                    },
                    onFolderLongPress = {
                        closeDrawer()
                        folderForActions = it
                    },
                    onFolderSort = onFolderSort,
                    onFolderSortDirection = onFolderSortDirection,
                    onFolderSortLock = onFolderSortLock,
                    onReorderFolder = onReorderFolder
                )
            }
        }

        if (importOptionsOpen) {
            ImportOptionsSheet(
                onDismiss = { importOptionsOpen = false },
                onPickVideos = {
                    importOptionsOpen = false
                    onPickVideos()
                },
                onPickDownloads = {
                    importOptionsOpen = false
                    onPickDownloads()
                },
                onPickVideoLibrary = {
                    importOptionsOpen = false
                    onPickVideoLibrary()
                },
                onPickAudio = {
                    importOptionsOpen = false
                    onPickAudio()
                },
                onPickFolder = {
                    importOptionsOpen = false
                    onPickFolder()
                },
                onPickBaiduNetdisk = {
                    importOptionsOpen = false
                    onPickBaiduNetdisk()
                },
                onPickAliyunNetdisk = {
                    importOptionsOpen = false
                    onPickAliyunNetdisk()
                },
                onPickQuarkNetdisk = {
                    importOptionsOpen = false
                    onPickQuarkNetdisk()
                }
            )
        }

        if (createFolderOpen) {
            NewFolderDialog(
                folders = state.folders,
                initialParentId = state.selectedFolderId,
                onDismiss = { createFolderOpen = false },
                onConfirm = { name, parentId ->
                    createFolderOpen = false
                    onCreateFolder(name, parentId)
                }
            )
        }

        folderForActions?.let { folder ->
            val normalizedParent = folder.parentId?.takeUnless { it == HOME_FOLDER_ID }
            val siblings = state.folders
                .filter {
                    it.parentId?.takeUnless { parentId -> parentId == HOME_FOLDER_ID } ==
                        normalizedParent
                }
                .sortedWith(
                    compareBy<LibraryFolder> { it.sortOrder }.thenBy { it.createdAt }
                )
            val folderIndex = siblings.indexOfFirst { it.id == folder.id }
            FolderActionSheet(
                folder = folder,
                canMoveUp = folderIndex > 0,
                canMoveDown = folderIndex in 0 until siblings.lastIndex,
                onDismiss = { folderForActions = null },
                onMoveUp = {
                    folderForActions = null
                    onReorderFolder(folder.id, -1)
                },
                onMoveDown = {
                    folderForActions = null
                    onReorderFolder(folder.id, 1)
                },
                onRename = {
                    folderForActions = null
                    renameFolderTarget = folder
                },
                onMove = {
                    folderForActions = null
                    if (state.folderSortLocked) {
                        onLockedFolderMove()
                    } else {
                        moveFolderTarget = folder
                    }
                },
                onDelete = {
                    folderForActions = null
                    deleteFolderTarget = folder
                }
            )
        }

        renameFolderTarget?.let { folder ->
            RenameDialog(
                title = "重命名文件夹",
                initialValue = folder.name,
                onDismiss = { renameFolderTarget = null },
                onConfirm = {
                    renameFolderTarget = null
                    onRenameFolder(folder.id, it)
                }
            )
        }

        moveFolderTarget?.let { folder ->
            MoveFolderDialog(
                folder = folder,
                folders = state.folders,
                onDismiss = { moveFolderTarget = null },
                onConfirm = {
                    moveFolderTarget = null
                    onMoveFolder(folder.id, it)
                }
            )
        }

        deleteFolderTarget?.let { folder ->
            GlassAlertDialog(
                onDismissRequest = { deleteFolderTarget = null },
                title = { Text("删除“${folder.name}”？") },
                text = {
                    Text("会删除该虚拟文件夹、子文件夹及其播放列表记录；设备中的视频源文件不会被删除。")
                },
                confirmButton = {
                    TextButton(onClick = {
                        deleteFolderTarget = null
                        onDeleteFolder(folder.id)
                    }) { Text("删除") }
                },
                dismissButton = {
                    TextButton(onClick = { deleteFolderTarget = null }) { Text("取消") }
                }
            )
        }

        videoForActions?.let { video ->
            VideoActionSheet(
                video = video,
                cacheStatus = state.offlineCacheStatuses[video.uri],
                onDismiss = { videoForActions = null },
                onRename = {
                    videoForActions = null
                    renameVideoTarget = video
                },
                onMove = {
                    videoForActions = null
                    moveVideoUris = setOf(video.uri)
                },
                onRemove = {
                    videoForActions = null
                    removeVideoTarget = video
                },
                onMultiSelect = {
                    videoForActions = null
                    onStartMultiSelect(video.uri)
                },
                onExternalPlayer = {
                    videoForActions = null
                    onOpenExternalPlayer(video.uri)
                },
                onDetails = {
                    videoForActions = null
                    detailsVideo = video
                },
                onSubtitle = {
                    videoForActions = null
                    onPickSubtitle(video.uri)
                },
                onRemoveSubtitle = {
                    videoForActions = null
                    onRemoveSubtitle(video.uri)
                },
                onOpenLocation = {
                    videoForActions = null
                    onOpenFileLocation(video.uri)
                },
                onCache = {
                    videoForActions = null
                    onCacheVideo(video.uri)
                },
                onCancelCache = {
                    videoForActions = null
                    onCancelOfflineCache(video.uri)
                },
                onRemoveCache = {
                    videoForActions = null
                    onRemoveOfflineCache(video.uri)
                }
            )
        }

        renameVideoTarget?.let { video ->
            RenameDialog(
                title = "重命名视频",
                initialValue = video.title,
                onDismiss = { renameVideoTarget = null },
                onConfirm = {
                    renameVideoTarget = null
                    onRenameVideo(video.uri, it)
                }
            )
        }

        moveVideoUris?.let { uris ->
            MoveVideosDialog(
                count = uris.size,
                folders = state.folders,
                onDismiss = { moveVideoUris = null },
                onConfirm = {
                    moveVideoUris = null
                    onMoveVideos(uris, it)
                }
            )
        }

        removeVideoTarget?.let { video ->
            GlassAlertDialog(
                onDismissRequest = { removeVideoTarget = null },
                title = { Text("删除视频") },
                text = {
                    Text(
                        if (video.sourceType != VideoSourceType.LOCAL) {
                            "将从流心播放器列表移除，不会删除网盘中的源文件。"
                        } else {
                            "可仅从播放器列表移除，也可尝试删除设备源文件。删除源文件需要系统授权，且无法撤销。"
                        }
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        removeVideoTarget = null
                        if (video.sourceType != VideoSourceType.LOCAL) {
                            onRemove(video.uri)
                        } else {
                            deleteSourceTarget = video
                        }
                    }) {
                        Text(
                            if (video.sourceType != VideoSourceType.LOCAL) {
                                "从列表移除"
                            } else {
                                "删除源文件"
                            }
                        )
                    }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { removeVideoTarget = null }) { Text("取消") }
                        if (video.sourceType == VideoSourceType.LOCAL) {
                            TextButton(onClick = {
                                removeVideoTarget = null
                                onRemove(video.uri)
                            }) { Text("仅从列表移除") }
                        }
                    }
                }
            )
        }

        deleteSourceTarget?.let { video ->
            GlassAlertDialog(
                onDismissRequest = { deleteSourceTarget = null },
                title = { Text("确认删除设备源文件？") },
                text = { Text("“${video.title}”将从设备存储中删除。此操作无法撤销。") },
                confirmButton = {
                    TextButton(onClick = {
                        deleteSourceTarget = null
                        onDeleteSourceVideo(video.uri)
                    }) { Text("确认删除") }
                },
                dismissButton = {
                    TextButton(onClick = { deleteSourceTarget = null }) { Text("取消") }
                }
            )
        }

        if (confirmBatchRemove) {
            GlassAlertDialog(
                onDismissRequest = { confirmBatchRemove = false },
                title = { Text("移除所选视频？") },
                text = { Text("将从播放列表移除 ${state.selectedVideoUris.size} 个视频，不会删除设备源文件。") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmBatchRemove = false
                        onRemoveSelectedVideos()
                    }) { Text("移除") }
                },
                dismissButton = {
                    TextButton(onClick = { confirmBatchRemove = false }) { Text("取消") }
                }
            )
        }

        detailsVideo?.let { video ->
            VideoDetailsDialog(video = video, onDismiss = { detailsVideo = null })
        }
    }
}

@Composable
private fun GlassAlertDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null
) {
    GlassDialog(onDismissRequest = onDismissRequest) {
        Box(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 22.dp)) {
            title()
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
            text()
        }
        Row(
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
        ) {
            dismissButton?.invoke()
            confirmButton()
        }
    }
}

@Composable
private fun ImportOptionsSheet(
    onDismiss: () -> Unit,
    onPickVideos: () -> Unit,
    onPickDownloads: () -> Unit,
    onPickVideoLibrary: () -> Unit,
    onPickAudio: () -> Unit,
    onPickFolder: () -> Unit,
    onPickBaiduNetdisk: () -> Unit,
    onPickAliyunNetdisk: () -> Unit,
    onPickQuarkNetdisk: () -> Unit
) {
    GlassDialog(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetTitle("导入媒体")
            SheetAction(
                Icons.Rounded.VideoLibrary,
                "批量选择视频",
                "系统文件选择器支持一次选择多个视频",
                onClick = onPickVideos
            )
            SheetAction(
                Icons.Rounded.Download,
                "从下载目录批量选择",
                "直接定位到 Download 下载目录",
                onClick = onPickDownloads
            )
            SheetAction(
                Icons.Rounded.PhotoLibrary,
                "从系统视频库导入",
                "按相册与日期快速查找，可多选",
                onClick = onPickVideoLibrary
            )
            SheetAction(
                Icons.Rounded.MusicNote,
                "导入音频",
                "选择本地音频加入播放列表",
                onClick = onPickAudio
            )
            SheetAction(
                Icons.Rounded.FolderOpen,
                "导入整个文件夹",
                "递归扫描文件夹并保留目录结构",
                onClick = onPickFolder
            )
            SheetAction(
                Icons.Rounded.Cloud,
                "从百度网盘添加",
                "无需下载，添加后可在播放器内直接观看并续播",
                onClick = onPickBaiduNetdisk
            )
            SheetAction(
                Icons.Rounded.Cloud,
                "从阿里云盘添加",
                "使用阿里云盘授权页连接，无需手动配置 WebDAV",
                onClick = onPickAliyunNetdisk
            )
            SheetAction(
                Icons.Rounded.Cloud,
                "从夸克网盘添加（实验）",
                "使用夸克 App 扫码登录，不需要 WebDAV、Cookie 或 Token",
                onClick = onPickQuarkNetdisk
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun FolderActionSheet(
    folder: LibraryFolder,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onDismiss: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    GlassDialog(onDismissRequest = onDismiss, compact = true) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetTitle(folder.name)
            SheetAction(
                Icons.Rounded.ArrowUpward,
                "向上移动",
                "调整当前层级中的文件夹顺序",
                enabled = canMoveUp,
                onClick = onMoveUp
            )
            SheetAction(
                Icons.Rounded.ArrowDownward,
                "向下移动",
                "调整当前层级中的文件夹顺序",
                enabled = canMoveDown,
                onClick = onMoveDown
            )
            SheetAction(Icons.Rounded.Edit, "重命名", null, onClick = onRename)
            SheetAction(
                Icons.AutoMirrored.Rounded.DriveFileMove,
                "移动文件夹",
                null,
                onClick = onMove
            )
            SheetAction(
                Icons.Rounded.Delete,
                "删除",
                "设备中的源视频不会被删除",
                onClick = onDelete
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun VideoActionSheet(
    video: VideoItem,
    cacheStatus: OfflineCacheStatus?,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onRemove: () -> Unit,
    onMultiSelect: () -> Unit,
    onExternalPlayer: () -> Unit,
    onDetails: () -> Unit,
    onSubtitle: () -> Unit,
    onRemoveSubtitle: () -> Unit,
    onOpenLocation: () -> Unit,
    onCache: () -> Unit,
    onCancelCache: () -> Unit,
    onRemoveCache: () -> Unit
) {
    PreviewMenuDialog(
        onDismissRequest = onDismiss,
        preview = { VideoActionPreview(video, cacheStatus) }
    ) { dismissThen ->
        SheetAction(Icons.Rounded.Edit, "重命名", null) { dismissThen(onRename) }
        SheetAction(Icons.AutoMirrored.Rounded.DriveFileMove, "移动到文件夹", null) {
            dismissThen(onMove)
        }
        SheetAction(Icons.Rounded.Delete, "删除", null) { dismissThen(onRemove) }
        SheetAction(Icons.Rounded.SelectAll, "多选", null) { dismissThen(onMultiSelect) }
        if (video.sourceType == VideoSourceType.LOCAL) {
            SheetAction(
                Icons.AutoMirrored.Rounded.OpenInNew,
                "使用其他播放器",
                null,
                onClick = { dismissThen(onExternalPlayer) }
            )
        }
        SheetAction(Icons.Rounded.Info, "详情", null) { dismissThen(onDetails) }
        if (video.sourceType != VideoSourceType.LOCAL) {
            when (cacheStatus?.state) {
                OfflineCacheState.CACHED -> SheetAction(
                    Icons.Rounded.CheckCircle,
                    "已离线缓存",
                    "点击删除本地缓存，网盘源文件不会受影响"
                ) { dismissThen(onRemoveCache) }
                OfflineCacheState.QUEUED, OfflineCacheState.DOWNLOADING -> {
                    SheetAction(
                        Icons.Rounded.Download,
                        "正在离线缓存",
                        "${cacheProgressText(cacheStatus)} · 点击取消"
                    ) { dismissThen(onCancelCache) }
                }
                OfflineCacheState.FAILED -> SheetAction(
                    Icons.Rounded.Download,
                    "重新离线缓存",
                    cacheStatus.message
                ) { dismissThen(onCache) }
                null -> SheetAction(
                    Icons.Rounded.Download,
                    "离线缓存",
                    "缓存完成后无需联网即可播放"
                ) { dismissThen(onCache) }
            }
        }
        SheetAction(
            Icons.Rounded.Subtitles,
            if (video.subtitleUri == null) "导入字幕" else "更换字幕",
            null,
            onClick = { dismissThen(onSubtitle) }
        )
        if (video.subtitleUri != null) {
            SheetAction(Icons.Rounded.Close, "移除字幕", null) {
                dismissThen(onRemoveSubtitle)
            }
        }
        if (video.sourceType == VideoSourceType.LOCAL) {
            SheetAction(Icons.Rounded.FolderOpen, "打开文件所在位置", null) {
                dismissThen(onOpenLocation)
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun VideoActionPreview(
    video: VideoItem,
    cacheStatus: OfflineCacheStatus?
) {
    Column {
        VideoThumbnail(
            video,
            Modifier.fillMaxWidth().height(180.dp),
            cachedPlaybackUri = cacheStatus?.localPlaybackUri
        )
        Text(
            video.title,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 12.dp)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(14.dp)
        ) {
            (video.resolutionTag ?: cacheStatus?.resolutionTag)?.let { tag ->
                ResolutionTag(
                    tag = tag,
                    remoteStreaming = video.sourceType != VideoSourceType.LOCAL &&
                        cacheStatus?.state != OfflineCacheState.CACHED
                )
                Spacer(Modifier.width(10.dp))
            }
            Text(
                videoExtension(video),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp
            )
            Spacer(Modifier.width(10.dp))
            Text(
                video.durationText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp
            )
            Spacer(Modifier.width(10.dp))
            if (video.progress > 0f) VideoPlaybackProgress(video.progress)
        }
    }
}

@Composable
private fun SheetTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp)
    )
}

@Composable
private fun SheetAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String?,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
            .combinedClickable(enabled = enabled, onClick = onClick)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(25.dp))
        Column(Modifier.padding(start = 16.dp).weight(1f)) {
            Text(
                title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun RenameDialog(
    title: String,
    initialValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                label = { Text("名称") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(enabled = value.isNotBlank(), onClick = { onConfirm(value.trim()) }) {
                Text("确定")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun MoveFolderDialog(
    folder: LibraryFolder,
    folders: List<LibraryFolder>,
    onDismiss: () -> Unit,
    onConfirm: (String?) -> Unit
) {
    var target by remember(folder.id) { mutableStateOf(folder.parentId) }
    val blocked = remember(folder.id, folders) {
        folders.filter { it.id == folder.id || isDescendantOf(it.id, folder.id, folders) }
            .mapTo(mutableSetOf()) { it.id }
    }
    val choices = buildList {
        add(null to "根目录")
        add(HOME_FOLDER_ID to "首页")
        folders.filterNot { it.id in blocked }.sortedBy { it.name }
            .forEach { add(it.id to it.name) }
    }
    LocationChoiceDialog(
        title = "移动文件夹",
        choices = choices,
        selected = target,
        onSelected = { target = it },
        onDismiss = onDismiss,
        onConfirm = { onConfirm(target) }
    )
}

@Composable
private fun MoveVideosDialog(
    count: Int,
    folders: List<LibraryFolder>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var target by remember { mutableStateOf(HOME_FOLDER_ID) }
    val choices = buildList {
        add(HOME_FOLDER_ID to "首页")
        folders.sortedBy { it.name }.forEach { add(it.id to it.name) }
    }
    LocationChoiceDialog(
        title = "移动 $count 个视频",
        choices = choices,
        selected = target,
        onSelected = { target = it ?: HOME_FOLDER_ID },
        onDismiss = onDismiss,
        onConfirm = { onConfirm(target) }
    )
}

@Composable
private fun LocationChoiceDialog(
    title: String,
    choices: List<Pair<String?, String>>,
    selected: String?,
    onSelected: (String?) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
                items(choices) { choice ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                            .combinedClickable { onSelected(choice.first) }
                            .padding(vertical = 3.dp)
                    ) {
                        RadioButton(
                            selected = selected == choice.first,
                            onClick = { onSelected(choice.first) }
                        )
                        Text(choice.second, Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("确定") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

private fun isDescendantOf(
    candidateId: String,
    ancestorId: String,
    folders: List<LibraryFolder>
): Boolean {
    var current = folders.firstOrNull { it.id == candidateId }
    val visited = mutableSetOf<String>()
    while (current != null && visited.add(current.id)) {
        if (current.parentId == ancestorId) return true
        val parentId = current.parentId
        current = folders.firstOrNull { it.id == parentId }
    }
    return false
}

@Composable
private fun VideoDetailsDialog(video: VideoItem, onDismiss: () -> Unit) {
    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("视频详情") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                DetailRow("名称", video.title)
                DetailRow("时长", video.durationText)
                DetailRow(
                    "分辨率",
                    if (video.width > 0) "${video.width} × ${video.height}" else "未知"
                )
                DetailRow("大小", video.sizeText)
                DetailRow("文件夹", video.folder)
                DetailRow("字幕", if (video.subtitleUri == null) "未绑定" else "已绑定外挂字幕")
                DetailRow(
                    "源位置",
                    if (video.sourceType != VideoSourceType.LOCAL) {
                        val source = video.sourceType.cloudLabel
                        "$source ${video.remotePath.orEmpty()}"
                    } else {
                        Uri.parse(video.uri).lastPathSegment ?: video.uri
                    }
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun NewFolderDialog(
    folders: List<LibraryFolder>,
    initialParentId: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var parentId by remember(initialParentId, folders) {
        mutableStateOf<String?>(
            initialParentId.takeIf { candidate ->
                candidate == HOME_FOLDER_ID || folders.any { it.id == candidate }
            } ?: HOME_FOLDER_ID
        )
    }
    val choices = buildList {
        add(null to "根目录")
        add(HOME_FOLDER_ID to "首页")
        folders.sortedBy { it.name }.forEach { add(it.id to it.name) }
    }

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "新建文件夹",
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("文件夹名称") },
                    placeholder = { Text("请输入文件夹名称") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "创建位置",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 18.dp, bottom = 4.dp)
                )
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                    items(choices) { choice ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                                .combinedClickable { parentId = choice.first }
                                .padding(vertical = 3.dp)
                        ) {
                            RadioButton(
                                selected = parentId == choice.first,
                                onClick = { parentId = choice.first }
                            )
                            Text(choice.second, Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = { onConfirm(name.trim(), parentId) }
            ) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun SweetSideBar(
    state: SweetVideoUiState,
    modifier: Modifier,
    compactTop: Boolean,
    onSelectFolder: (String) -> Unit,
    onSelectSection: (HomeSection) -> Unit,
    onOpenImport: () -> Unit,
    onPickFolder: () -> Unit,
    onNewFolder: () -> Unit,
    onFolderLongPress: (LibraryFolder) -> Unit,
    onFolderSort: (FolderSortMode) -> Unit,
    onFolderSortDirection: () -> Unit,
    onFolderSortLock: (Boolean) -> Unit,
    onReorderFolder: (String, Int) -> Unit
) {
    var folderSortMenu by remember { mutableStateOf(false) }
    var folderReorderMode by remember { mutableStateOf(false) }
    LaunchedEffect(state.folderSortLocked, state.folderSortMode) {
        if (state.folderSortLocked || state.folderSortMode != FolderSortMode.ADDED) {
            folderReorderMode = false
        }
    }
    var expandedFolderIds by remember { mutableStateOf(emptySet<String>()) }
    var previousSelectedFolderId by remember { mutableStateOf(state.selectedFolderId) }
    LaunchedEffect(state.selectedFolderId) {
        if (state.selectedFolderId != previousSelectedFolderId) {
            expandedFolderIds = if (state.selectedFolderId == HOME_FOLDER_ID) {
                emptySet()
            } else {
                expandedFolderPathIds(
                    folders = state.folders,
                    selectedFolderId = state.selectedFolderId
                )
            }
            previousSelectedFolderId = state.selectedFolderId
        }
    }
    val folderData = remember(
        state.folders,
        state.videos,
        state.folderSortMode,
        state.folderAscending,
        expandedFolderIds
    ) {
        buildFolderSidebarData(
            folders = state.folders,
            videos = state.videos,
            sortMode = state.folderSortMode,
            ascending = state.folderAscending,
            expandedFolderIds = expandedFolderIds
        )
    }
    val darkSurface = state.darkTheme ?: isSystemInDarkTheme()
    val overlaySidebar = !compactTop
    val sidebarBackground = if (darkSurface) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
            .compositeOver(MaterialTheme.colorScheme.background)
    } else {
        MaterialTheme.colorScheme.background
    }
    // Keep the card fill fully opaque. Several Android GPU drivers rasterize nested
    // translucent Compose layers into their rectangular bounds, which produced the
    // long-standing white blocks visible inside the light sidebar on real devices.
    val glassCardColor = if (darkSurface) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
            .compositeOver(sidebarBackground)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val glassBorder = if (darkSurface) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.White.copy(alpha = 0.72f)
    }
    Surface(
        modifier = modifier,
        color = sidebarBackground,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = if (overlaySidebar) {
            RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)
        } else {
            RectangleShape
        },
        border = if (overlaySidebar) BorderStroke(1.dp, glassBorder) else null,
        shadowElevation = if (overlaySidebar) 18.dp else 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState())
                .padding(
                    top = if (compactTop) {
                        6.dp
                    } else {
                        WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 14.dp
                    },
                    start = 16.dp,
                    end = 16.dp,
                    bottom = 16.dp
                )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.sweet_video),
                    contentDescription = null,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(13.dp))
                )
                Column(Modifier.padding(start = 12.dp)) {
                    Text(
                        "流心播放器",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        greetingText(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            GlassSidebarCard(
                color = glassCardColor,
                borderColor = glassBorder,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            ) {
                SidebarItem(
                    icon = Icons.Rounded.Add,
                    label = "导入视频",
                    onClick = onOpenImport
                )
                SidebarItem(
                    icon = Icons.Rounded.FolderOpen,
                    label = "导入整个文件夹",
                    onClick = onPickFolder
                )
                SidebarItem(
                    icon = Icons.Rounded.Folder,
                    label = "新建文件夹",
                    onClick = onNewFolder
                )
            }

            GlassSidebarCard(
                color = glassCardColor,
                borderColor = glassBorder,
                modifier = Modifier.fillMaxWidth()
                    .padding(top = 12.dp, bottom = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp)
                ) {
                    Text(
                        "文件夹",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Box {
                        IconButton(onClick = { folderSortMenu = true }) {
                            Icon(
                                if (state.folderSortLocked) Icons.Rounded.Lock
                                else Icons.AutoMirrored.Rounded.Sort,
                                if (state.folderSortLocked) "文件夹排序已锁定" else "文件夹排序"
                            )
                        }
                        DropdownMenu(
                            expanded = folderSortMenu,
                            onDismissRequest = { folderSortMenu = false },
                            containerColor = MaterialTheme.colorScheme.surface
                                .copy(alpha = if (darkSurface) 0.92f else 0.88f)
                        ) {
                            FolderSortMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            when (mode) {
                                                FolderSortMode.ADDED -> "手动排序"
                                                FolderSortMode.NAME -> "按名称"
                                                FolderSortMode.COUNT -> "按视频数量"
                                            }
                                        )
                                    },
                                    leadingIcon = {
                                        if (state.folderSortMode == mode) {
                                            Icon(Icons.Rounded.CheckCircle, null)
                                        }
                                    },
                                    enabled = !state.folderSortLocked,
                                    onClick = {
                                        onFolderSort(mode)
                                        if (mode != FolderSortMode.ADDED) {
                                            folderReorderMode = false
                                        }
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(if (state.folderAscending) "当前：升序" else "当前：降序")
                                },
                                leadingIcon = {
                                    Icon(
                                        if (state.folderAscending) Icons.Rounded.ArrowUpward
                                        else Icons.Rounded.ArrowDownward,
                                        null
                                    )
                                },
                                enabled = !state.folderSortLocked,
                                onClick = onFolderSortDirection
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(if (folderReorderMode) "退出拖动排序" else "拖动调整顺序")
                                },
                                leadingIcon = { Icon(Icons.Rounded.DragHandle, null) },
                                enabled = !state.folderSortLocked,
                                onClick = {
                                    if (state.folderSortMode != FolderSortMode.ADDED) {
                                        onFolderSort(FolderSortMode.ADDED)
                                        folderReorderMode = true
                                    } else {
                                        folderReorderMode = !folderReorderMode
                                    }
                                    folderSortMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (state.folderSortLocked) "解除排序锁定"
                                        else "锁定当前排序"
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (state.folderSortLocked) Icons.Rounded.LockOpen
                                        else Icons.Rounded.Lock,
                                        null
                                    )
                                },
                                onClick = {
                                    folderSortMenu = false
                                    onFolderSortLock(!state.folderSortLocked)
                                }
                            )
                        }
                    }
                }
                if (state.showHomeFolder) {
                    SidebarItem(
                        icon = Icons.Rounded.VideoLibrary,
                        label = "首页",
                        trailing = "${folderData.videoCounts[HOME_FOLDER_ID] ?: 0}",
                        selected = state.section == HomeSection.LIBRARY &&
                            state.selectedFolderId == HOME_FOLDER_ID,
                        onClick = {
                            expandedFolderIds = emptySet()
                            onSelectFolder(HOME_FOLDER_ID)
                        }
                    )
                }
                folderData.tree.forEach { entry ->
                    SidebarItem(
                        icon = Icons.Rounded.Folder,
                        label = entry.folder.name,
                        trailing = "${folderData.videoCounts[entry.folder.id] ?: 0}",
                        hierarchyDepth = entry.depth,
                        selected = state.section == HomeSection.LIBRARY &&
                            state.selectedFolderId == entry.folder.id,
                        onClick = {
                            expandedFolderIds = expandedFolderPathIds(
                                folders = state.folders,
                                selectedFolderId = entry.folder.id
                            )
                            onSelectFolder(entry.folder.id)
                        },
                        onLongClick = { onFolderLongPress(entry.folder) },
                        dragEnabled = folderReorderMode &&
                            !state.folderSortLocked &&
                            state.folderSortMode == FolderSortMode.ADDED,
                        onDragReorder = { step -> onReorderFolder(entry.folder.id, step) }
                    )
                }
                if (state.folders.isEmpty()) {
                    Text(
                        "可新建分类，或直接导入设备中的整个文件夹",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                    )
                }
            }

            GlassSidebarCard(
                color = glassCardColor,
                borderColor = glassBorder,
                modifier = Modifier.fillMaxWidth()
            ) {
                SidebarItem(
                    icon = Icons.Rounded.History,
                    label = "最近播放",
                    selected = state.section == HomeSection.RECENT,
                    onClick = { onSelectSection(HomeSection.RECENT) }
                )
                SidebarItem(
                    icon = Icons.Rounded.Settings,
                    label = "设置",
                    selected = state.section == HomeSection.SETTINGS ||
                        state.section == HomeSection.CACHE_FILES,
                    onClick = { onSelectSection(HomeSection.SETTINGS) }
                )
                SidebarItem(
                    icon = Icons.Rounded.Info,
                    label = "关于流心",
                    selected = state.section == HomeSection.ABOUT,
                    onClick = { onSelectSection(HomeSection.ABOUT) }
                )
            }
        }
    }
}

@Composable
private fun GlassSidebarCard(
    color: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = modifier.shadow(2.dp, shape, clip = false),
        shape = shape,
        color = color,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            content = content
        )
    }
}

@Composable
private fun SidebarItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    trailing: String? = null,
    hierarchyDepth: Int = 0,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    dragEnabled: Boolean = false,
    onDragReorder: ((Int) -> Unit)? = null
) {
    val depth = hierarchyDepth.coerceIn(0, 6)
    val dragStepPx = with(LocalDensity.current) { 44.dp.toPx() }
    var accumulatedDrag by remember(label) { mutableFloatStateOf(0f) }
    val itemShape = RoundedCornerShape(12.dp)
    val foregroundColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val itemBaseModifier = Modifier.fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 2.dp)
        .clip(itemShape)
    val itemModifier = if (selected) {
        itemBaseModifier.background(MaterialTheme.colorScheme.primaryContainer)
    } else {
        itemBaseModifier
    }
    Box(
        modifier = itemModifier
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                start = (12 + depth * 20).dp,
                end = 12.dp,
                top = 11.dp,
                bottom = 11.dp
            )
        ) {
            if (depth > 0) {
                Box(
                    Modifier.padding(end = 8.dp)
                        .size(width = 10.dp, height = 2.dp)
                        .background(
                            if (selected) {
                                foregroundColor.copy(alpha = 0.72f)
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                            RoundedCornerShape(1.dp)
                        )
                )
            }
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = foregroundColor
            )
            Text(
                label,
                modifier = Modifier.padding(start = 12.dp).weight(1f),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = foregroundColor
            )
            if (trailing != null) {
                Text(
                    trailing,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) {
                        foregroundColor.copy(alpha = 0.82f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            if (dragEnabled && onDragReorder != null) {
                Icon(
                    Icons.Rounded.DragHandle,
                    contentDescription = "拖动调整文件夹顺序",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(28.dp)
                        .pointerInput(label, dragStepPx) {
                            detectVerticalDragGestures(
                                onDragStart = { accumulatedDrag = 0f },
                                onDragCancel = { accumulatedDrag = 0f },
                                onDragEnd = { accumulatedDrag = 0f }
                            ) { change, dragAmount ->
                                change.consume()
                                accumulatedDrag += dragAmount
                                val steps = (accumulatedDrag / dragStepPx).toInt()
                                if (steps != 0) {
                                    onDragReorder(steps)
                                    accumulatedDrag -= steps * dragStepPx
                                }
                            }
                        }
                )
            }
        }
    }
}

@Composable
private fun MainPane(
    state: SweetVideoUiState,
    showMenu: Boolean,
    onOpenMenu: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectFolder: (String) -> Unit,
    onSelectSection: (HomeSection) -> Unit,
    onDisplayModeChange: (DisplayMode) -> Unit,
    onSort: (SortMode) -> Unit,
    onPlay: (VideoItem) -> Unit,
    onOpenImport: () -> Unit,
    onPickFolder: () -> Unit,
    onNewFolder: () -> Unit,
    onFolderLongPress: (LibraryFolder) -> Unit,
    onVideoLongPress: (VideoItem) -> Unit,
    onToggleVideoSelection: (String) -> Unit,
    onSelectAllVideos: () -> Unit,
    onClearMultiSelect: () -> Unit,
    onMoveSelectedVideos: () -> Unit,
    onRemoveSelectedVideos: () -> Unit,
    onCacheSelectedVideos: () -> Unit,
    onNoticeShown: () -> Unit,
    onThemeChange: (Boolean?) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onGestureControlChange: (Boolean) -> Unit,
    onShowHomeFolderChange: (Boolean) -> Unit,
    onCacheConcurrencyChange: (Int) -> Unit,
    onCancelOfflineCaches: (Collection<String>) -> Unit,
    onMoveOfflineCaches: (Collection<String>) -> Unit,
    onRemoveOfflineCaches: (Collection<String>) -> Unit,
    compactLandscape: Boolean,
    portraitMode: Boolean,
    searchFocused: Boolean,
    onSearchFocusChange: (Boolean) -> Unit,
    onSearchBoundsChange: (Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val floatingStatusBarHeight = if (portraitMode) {
        WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    } else {
        0.dp
    }
    val returnFolderId = remember(
        state.folders,
        state.videos,
        state.showHomeFolder,
        state.folderSortMode,
        state.folderAscending
    ) {
        state.folderTabs.firstOrNull()?.id ?: HOME_FOLDER_ID
    }
    val visibleVideos = remember(
        state.videos,
        state.folders,
        state.section,
        state.selectedFolderId,
        state.search,
        state.sortMode,
        state.ascending
    ) {
        state.visibleVideos
    }
    val contentIsEmpty = visibleVideos.isEmpty() &&
        !(
            state.section == HomeSection.LIBRARY &&
                state.search.isBlank() &&
                state.currentSubfolders.isNotEmpty()
            )
    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        onNoticeShown()
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = when {
            compactLandscape -> WindowInsets(0, 0, 0, 0)
            state.section == HomeSection.LIBRARY ||
                state.section == HomeSection.RECENT -> WindowInsets.navigationBars
            else -> ScaffoldDefaults.contentWindowInsets
        },
        modifier = modifier
    ) { padding ->
        AnimatedContent(
            targetState = state.section,
            transitionSpec = {
                (
                    fadeIn(tween(200)) +
                        slideInHorizontally(
                            animationSpec = spring(
                                dampingRatio = 0.78f,
                                stiffness = 390f
                            )
                        ) { it / 7 }
                    ).togetherWith(
                    fadeOut(tween(160)) +
                        slideOutHorizontally(tween(190)) { -it / 10 }
                )
            },
            label = "主页切换",
            modifier = Modifier.fillMaxSize().padding(padding)
        ) { section ->
            when (section) {
                HomeSection.LIBRARY, HomeSection.RECENT -> {
                    val headerHeight = (
                        if (section == HomeSection.LIBRARY) 96.dp else 56.dp
                        ) + floatingStatusBarHeight
                    val selectionHeight = if (state.multiSelectMode) 68.dp else 0.dp
                    var headerVisible by remember(section) { mutableStateOf(true) }
                    Box(Modifier.fillMaxSize()) {
                        val folderDepth = if (section == HomeSection.LIBRARY) {
                            state.selectedFolderPath.size
                        } else {
                            0
                        }
                        AnimatedContent(
                            targetState = state.selectedFolderId to folderDepth,
                            transitionSpec = {
                                val movingDeeper = targetState.second >= initialState.second
                                (
                                    fadeIn(tween(200)) +
                                        slideInHorizontally(
                                            animationSpec = spring(
                                                dampingRatio = 0.78f,
                                                stiffness = 390f
                                            )
                                        ) {
                                            if (movingDeeper) it / 8 else -it / 8
                                        }
                                    ).togetherWith(
                                    fadeOut(tween(140)) +
                                        slideOutHorizontally(tween(180)) {
                                            if (movingDeeper) -it / 12 else it / 12
                                        }
                                )
                            },
                            label = "文件夹层级切换",
                            modifier = Modifier.fillMaxSize()
                        ) { folderDestination ->
                            key(folderDestination) {
                                LibraryContent(
                                    state = state,
                                    videos = visibleVideos,
                                    contentTopPadding = headerHeight + selectionHeight,
                                    onPlay = onPlay,
                                    onVideoLongPress = onVideoLongPress,
                                    onToggleVideoSelection = onToggleVideoSelection,
                                    onPickVideos = onOpenImport,
                                    onPickFolder = onPickFolder,
                                    onNewFolder = onNewFolder,
                                    onSelectFolder = onSelectFolder,
                                    onFolderLongPress = onFolderLongPress,
                                    onScrollDirection = { scrollingDown ->
                                        headerVisible = !scrollingDown
                                    }
                                )
                            }
                        }
                        Column(
                            Modifier.fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .padding(top = floatingStatusBarHeight)
                                .zIndex(2f)
                        ) {
                            AnimatedVisibility(
                                visible = headerVisible ||
                                    state.multiSelectMode ||
                                    contentIsEmpty,
                                enter = fadeIn(tween(170)) +
                                    slideInVertically(
                                        animationSpec = spring(
                                            dampingRatio = 0.80f,
                                            stiffness = 420f
                                        )
                                    ) { -it },
                                exit = fadeOut(tween(120)) +
                                    slideOutVertically(tween(170)) { -it }
                            ) {
                                Column {
                                    SweetToolbar(
                                        state = state,
                                        showMenu = showMenu,
                                        portraitMode = portraitMode,
                                        onOpenMenu = onOpenMenu,
                                        onSearchChange = onSearchChange,
                                        searchFocused = searchFocused,
                                        onSearchFocusChange = onSearchFocusChange,
                                        onSearchBoundsChange = onSearchBoundsChange,
                                        onSort = onSort
                                    )
                                    if (section == HomeSection.LIBRARY) {
                                        FolderTabs(
                                            state = state,
                                            onSelectFolder = onSelectFolder,
                                            onFolderLongPress = onFolderLongPress
                                        )
                                    }
                                }
                            }
                            AnimatedVisibility(
                                visible = state.multiSelectMode,
                                enter = fadeIn(tween(180)) +
                                    slideInVertically(tween(240)) { -it / 2 },
                                exit = fadeOut(tween(130)) +
                                    slideOutVertically(tween(180)) { -it / 2 }
                            ) {
                                SelectionBar(
                                    selectedCount = state.selectedVideoUris.size,
                                    onSelectAll = onSelectAllVideos,
                                    onMove = onMoveSelectedVideos,
                                    onCache = onCacheSelectedVideos,
                                    onRemove = onRemoveSelectedVideos,
                                    onCancel = onClearMultiSelect
                                )
                            }
                        }
                        val backgroundOperationMessage = state.openingMessage
                            ?: state.importingMessage
                        AnimatedVisibility(
                            visible = backgroundOperationMessage != null,
                            enter = fadeIn(tween(180)) +
                                slideInVertically(tween(220)) { it / 2 },
                            exit = fadeOut(tween(130)) +
                                slideOutVertically(tween(170)) { it / 2 },
                            modifier = Modifier.align(Alignment.BottomCenter)
                                .padding(bottom = 24.dp)
                                .zIndex(4f)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.inverseSurface,
                                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                                shape = RoundedCornerShape(18.dp),
                                shadowElevation = 8.dp
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 13.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.inverseOnSurface,
                                        trackColor = MaterialTheme.colorScheme.inverseOnSurface
                                            .copy(alpha = 0.2f),
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Text(
                                        backgroundOperationMessage.orEmpty(),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        if (portraitMode) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(floatingStatusBarHeight)
                                    .align(Alignment.TopCenter)
                                    .zIndex(3f)
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.background
                                                    .copy(alpha = 0.78f),
                                                MaterialTheme.colorScheme.background
                                                    .copy(alpha = 0.18f)
                                            )
                                        )
                                    )
                            )
                        }
                    }
                }
                HomeSection.SETTINGS -> SettingsContent(
                    showBack = showMenu,
                    onBack = { onSelectFolder(returnFolderId) },
                    onOpenCacheFiles = { onSelectSection(HomeSection.CACHE_FILES) },
                    darkTheme = state.darkTheme,
                    onThemeChange = onThemeChange,
                    displayMode = state.displayMode,
                    onDisplayModeChange = onDisplayModeChange,
                    keepScreenOn = state.keepScreenOn,
                    onKeepScreenOnChange = onKeepScreenOnChange,
                    gestureControl = state.gestureControl,
                    onGestureControlChange = onGestureControlChange,
                    showHomeFolder = state.showHomeFolder,
                    onShowHomeFolderChange = onShowHomeFolderChange,
                    cacheConcurrency = state.cacheConcurrency,
                    onCacheConcurrencyChange = onCacheConcurrencyChange
                )
                HomeSection.CACHE_FILES -> CacheFilesContent(
                    state = state,
                    onBack = { onSelectSection(HomeSection.SETTINGS) },
                    onPlay = onPlay,
                    onMove = onMoveOfflineCaches,
                    onRemove = onRemoveOfflineCaches,
                    onCancel = onCancelOfflineCaches,
                    onCacheConcurrencyChange = onCacheConcurrencyChange
                )
                HomeSection.ABOUT -> AboutContent(
                    showBack = showMenu,
                    onBack = { onSelectFolder(returnFolderId) }
                )
            }
        }
    }
}

@Composable
private fun FolderTabs(
    state: SweetVideoUiState,
    onSelectFolder: (String) -> Unit,
    onFolderLongPress: (LibraryFolder) -> Unit
) {
    val tabs = remember(
        state.folders,
        state.videos,
        state.showHomeFolder,
        state.folderSortMode,
        state.folderAscending
    ) {
        state.folderTabs
    }
    val listState = rememberLazyListState()
    val selectedIndex = remember(tabs, state.selectedRootFolderId) {
        tabs.indexOfFirst { it.id == state.selectedRootFolderId }
    }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex >= 0) listState.animateScrollToItem(selectedIndex)
    }
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
    ) {
        items(tabs, key = { it.id }) { folder ->
            val selected = state.selectedRootFolderId == folder.id
            val backgroundColor by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
                },
                animationSpec = tween(220),
                label = "文件夹标签背景"
            )
            val foregroundColor by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                animationSpec = tween(220),
                label = "文件夹标签文字"
            )
            Surface(
                color = backgroundColor,
                contentColor = foregroundColor,
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .combinedClickable(
                        onClick = { onSelectFolder(folder.id) },
                        onLongClick = if (folder.id == HOME_FOLDER_ID) {
                            null
                        } else {
                            { onFolderLongPress(folder) }
                        }
                    )
            ) {
                Text(
                    folder.name,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun SelectionBar(
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onMove: () -> Unit,
    onCache: () -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text(
                "已选 $selectedCount 项",
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onSelectAll) {
                Icon(Icons.Rounded.SelectAll, "全选")
            }
            IconButton(enabled = selectedCount > 0, onClick = onMove) {
                Icon(Icons.AutoMirrored.Rounded.DriveFileMove, "移动")
            }
            IconButton(enabled = selectedCount > 0, onClick = onCache) {
                Icon(Icons.Rounded.Download, "批量离线缓存")
            }
            IconButton(enabled = selectedCount > 0, onClick = onRemove) {
                Icon(Icons.Rounded.Delete, "移除")
            }
            IconButton(onClick = onCancel) {
                Icon(Icons.Rounded.Close, "取消多选")
            }
        }
    }
}

@Composable
private fun SweetToolbar(
    state: SweetVideoUiState,
    showMenu: Boolean,
    portraitMode: Boolean,
    onOpenMenu: () -> Unit,
    onSearchChange: (String) -> Unit,
    searchFocused: Boolean,
    onSearchFocusChange: (Boolean) -> Unit,
    onSearchBoundsChange: (Rect) -> Unit,
    onSort: (SortMode) -> Unit
) {
    var sortMenu by remember { mutableStateOf(false) }
    val showSideButtons = !portraitMode || !searchFocused
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
        modifier = Modifier.fillMaxWidth()
            .padding(
                top = 4.dp,
                start = 14.dp,
                end = 14.dp,
                bottom = 10.dp
            )
    ) {
        if (showMenu) {
            ToolbarControlSlot(
                visible = showMenu && showSideButtons,
                alignStart = true
            ) {
                RoundToolbarButton(Icons.Rounded.Menu, "菜单", onOpenMenu)
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            shadowElevation = 3.dp,
            modifier = Modifier.weight(1f).height(40.dp)
        ) {
            androidx.compose.foundation.text.BasicTextField(
                value = state.search,
                onValueChange = onSearchChange,
                singleLine = true,
                modifier = Modifier.fillMaxSize()
                    .onGloballyPositioned { coordinates ->
                        onSearchBoundsChange(coordinates.boundsInRoot())
                    }
                    .onFocusChanged { focusState ->
                        if (searchFocused != focusState.isFocused) {
                            onSearchFocusChange(focusState.isFocused)
                            if (focusState.isFocused) sortMenu = false
                        }
                    },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                decorationBox = { inner ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 15.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                        Box(Modifier.padding(start = 10.dp).weight(1f)) {
                            if (state.search.isEmpty()) {
                                Text(
                                    if (showMenu) "搜索…" else "搜索标题…",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            inner()
                        }
                        AnimatedVisibility(
                            visible = state.search.isNotEmpty(),
                            enter = fadeIn(tween(140)) + scaleIn(tween(160), initialScale = 0.8f),
                            exit = fadeOut(tween(100)) + scaleOut(tween(120), targetScale = 0.8f)
                        ) {
                            IconButton(
                                onClick = { onSearchChange("") },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "清空搜索",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            )
        }
        ToolbarControlSlot(
            visible = showSideButtons,
            alignStart = false
        ) {
            Box {
                RoundToolbarButton(Icons.AutoMirrored.Rounded.Sort, "排序") {
                    sortMenu = true
                }
                DropdownMenu(
                    expanded = sortMenu,
                    onDismissRequest = { sortMenu = false },
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f)
                ) {
                    SortMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    when (mode) {
                                        SortMode.ADDED -> "按添加顺序"
                                        SortMode.NAME -> "按名称"
                                        SortMode.DURATION -> "按视频时长"
                                        SortMode.RECENT -> "按最近播放"
                                    } + if (state.sortMode == mode) {
                                        if (state.ascending) " · 升序" else " · 降序"
                                    } else ""
                                )
                            },
                            leadingIcon = {
                                if (state.sortMode == mode) {
                                    Icon(
                                        if (state.ascending) Icons.Rounded.ArrowUpward
                                        else Icons.Rounded.ArrowDownward,
                                        contentDescription = if (state.ascending) "升序" else "降序"
                                    )
                                }
                            },
                            onClick = {
                                onSort(mode)
                                sortMenu = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolbarControlSlot(
    visible: Boolean,
    alignStart: Boolean,
    content: @Composable () -> Unit
) {
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = if (alignStart) "搜索左侧按钮" else "搜索右侧按钮"
    )
    Box(
        contentAlignment = if (alignStart) Alignment.CenterStart else Alignment.CenterEnd,
        modifier = Modifier
            .width(56.dp * progress)
            .height(44.dp)
            .clipToBounds()
    ) {
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(44.dp)
                .graphicsLayer {
                    alpha = progress
                    scaleX = 0.94f + progress * 0.06f
                    scaleY = 0.94f + progress * 0.06f
                    translationX = (
                        if (alignStart) -8.dp.toPx() else 8.dp.toPx()
                        ) * (1f - progress)
                }
        ) {
            content()
        }
    }
}

@Composable
private fun RoundToolbarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 3.dp,
        modifier = Modifier.size(44.dp)
    ) {
        IconButton(onClick = onClick) {
            Icon(icon, contentDescription = description, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun LibraryContent(
    state: SweetVideoUiState,
    videos: List<VideoItem>,
    contentTopPadding: Dp,
    onPlay: (VideoItem) -> Unit,
    onVideoLongPress: (VideoItem) -> Unit,
    onToggleVideoSelection: (String) -> Unit,
    onPickVideos: () -> Unit,
    onPickFolder: () -> Unit,
    onNewFolder: () -> Unit,
    onSelectFolder: (String) -> Unit,
    onFolderLongPress: (LibraryFolder) -> Unit,
    onScrollDirection: (Boolean) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val twoColumnLandscape = maxWidth >= 480.dp && maxWidth > maxHeight
        val gridState = rememberLazyGridState()
        val listState = rememberLazyListState()
        val showFolderContext = state.section == HomeSection.LIBRARY &&
            state.selectedFolderId != HOME_FOLDER_ID &&
            state.search.isBlank()
        val folderPath = remember(state.folders, state.selectedFolderId) {
            state.selectedFolderPath
        }
        val subfolders = remember(
            state.folders,
            state.videos,
            state.selectedFolderId,
            state.folderSortMode,
            state.folderAscending
        ) {
            state.currentSubfolders
        }
        val subfolderVideoCounts = remember(state.folders, state.videos, subfolders) {
            val counts = calculateFolderVideoCounts(state.folders, state.videos)
            subfolders.associate { it.id to (counts[it.id] ?: 0) }
        }
        val displayedVideos = if (showFolderContext && subfolders.isNotEmpty()) {
            emptyList()
        } else {
            videos
        }
        LaunchedEffect(state.displayMode) {
            var previousIndex = if (state.displayMode == DisplayMode.GRID) {
                gridState.firstVisibleItemIndex
            } else {
                listState.firstVisibleItemIndex
            }
            var previousOffset = if (state.displayMode == DisplayMode.GRID) {
                gridState.firstVisibleItemScrollOffset
            } else {
                listState.firstVisibleItemScrollOffset
            }
            snapshotFlow {
                if (state.displayMode == DisplayMode.GRID) {
                    gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
                } else {
                    listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                }
            }.collect { (index, offset) ->
                if (index == 0 && offset < 24) {
                    onScrollDirection(false)
                } else {
                    val scrollingDown = index > previousIndex ||
                        (index == previousIndex && offset > previousOffset + 8)
                    val scrollingUp = index < previousIndex ||
                        (index == previousIndex && offset < previousOffset - 8)
                    if (scrollingDown) onScrollDirection(true)
                    if (scrollingUp) onScrollDirection(false)
                }
                previousIndex = index
                previousOffset = offset
            }
        }
        when {
            shouldShowLibraryLoadingSkeleton(state) ->
                LibraryLoadingSkeleton(contentTopPadding)
            displayedVideos.isEmpty() && !showFolderContext -> EmptyLibrary(
                isSearch = state.search.isNotBlank(),
                selectedFolderName = state.selectedFolderName,
                onPickVideos = onPickVideos,
                onPickFolder = onPickFolder,
                onNewFolder = onNewFolder
            )
            state.displayMode == DisplayMode.GRID -> LazyVerticalGrid(
                state = gridState,
                columns = if (twoColumnLandscape) GridCells.Fixed(2) else GridCells.Fixed(1),
                contentPadding = PaddingValues(
                    start = 10.dp,
                    top = contentTopPadding,
                    end = 10.dp,
                    bottom = 20.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (showFolderContext) {
                    item(
                        key = "folder-context-${state.selectedFolderId}",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "folder-context"
                    ) {
                        FolderHierarchyHeader(
                            folderPath = folderPath,
                            subfolders = subfolders,
                            subfolderVideoCounts = subfolderVideoCounts,
                            onSelectFolder = onSelectFolder,
                            onFolderLongPress = onFolderLongPress
                        )
                    }
                    if (displayedVideos.isEmpty() && subfolders.isEmpty()) {
                        item(
                            key = "folder-empty-${state.selectedFolderId}",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "folder-empty"
                        ) {
                            FolderEmptyState(
                                selectedFolderName = state.selectedFolderName,
                                onPickVideos = onPickVideos,
                                onPickFolder = onPickFolder,
                                onNewFolder = onNewFolder
                            )
                        }
                    }
                }
                items(
                    items = displayedVideos,
                    key = { it.uri },
                    contentType = { "video" }
                ) { video ->
                    VideoCard(
                        video = video,
                        cacheStatus = state.offlineCacheStatuses[video.uri],
                        onPlay = onPlay,
                        onLongPress = onVideoLongPress,
                        multiSelectMode = state.multiSelectMode,
                        selected = video.uri in state.selectedVideoUris,
                        onToggleSelection = onToggleVideoSelection,
                        wideGrid = twoColumnLandscape
                    )
                }
            }
            else -> LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = 10.dp,
                    top = contentTopPadding,
                    end = 10.dp,
                    bottom = 20.dp
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (showFolderContext) {
                    item(
                        key = "folder-context-${state.selectedFolderId}",
                        contentType = "folder-context"
                    ) {
                        FolderHierarchyHeader(
                            folderPath = folderPath,
                            subfolders = subfolders,
                            subfolderVideoCounts = subfolderVideoCounts,
                            onSelectFolder = onSelectFolder,
                            onFolderLongPress = onFolderLongPress
                        )
                    }
                    if (displayedVideos.isEmpty() && subfolders.isEmpty()) {
                        item(
                            key = "folder-empty-${state.selectedFolderId}",
                            contentType = "folder-empty"
                        ) {
                            FolderEmptyState(
                                selectedFolderName = state.selectedFolderName,
                                onPickVideos = onPickVideos,
                                onPickFolder = onPickFolder,
                                onNewFolder = onNewFolder
                            )
                        }
                    }
                }
                items(
                    items = displayedVideos,
                    key = { it.uri },
                    contentType = { "video" }
                ) { video ->
                    VideoListRow(
                        video = video,
                        cacheStatus = state.offlineCacheStatuses[video.uri],
                        onPlay = onPlay,
                        onLongPress = onVideoLongPress,
                        multiSelectMode = state.multiSelectMode,
                        selected = video.uri in state.selectedVideoUris,
                        onToggleSelection = onToggleVideoSelection
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryLoadingSkeleton(contentTopPadding: Dp) {
    val shimmer = rememberInfiniteTransition(label = "列表骨架屏")
    val alpha by shimmer.animateFloat(
        initialValue = 0.42f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "列表骨架透明度"
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
            .padding(start = 18.dp, top = contentTopPadding + 18.dp, end = 18.dp)
    ) {
        repeat(6) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    Modifier.size(width = 132.dp, height = 82.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha))
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    listOf(0.72f to 15.dp, 0.34f to 11.dp, 0.46f to 11.dp)
                        .forEachIndexed { index, (width, height) ->
                            Box(
                                Modifier.fillMaxWidth(width).height(height)
                                    .clip(CircleShape)
                                    .background(
                                        MaterialTheme.colorScheme.surfaceVariant.copy(
                                            alpha = alpha * (1f - index * 0.1f)
                                        )
                                    )
                            )
                        }
                }
            }
        }
    }
}

@Composable
private fun FolderHierarchyHeader(
    folderPath: List<LibraryFolder>,
    subfolders: List<LibraryFolder>,
    subfolderVideoCounts: Map<String, Int>,
    onSelectFolder: (String) -> Unit,
    onFolderLongPress: (LibraryFolder) -> Unit
) {
    if (folderPath.isEmpty()) return
    val parentFolder = folderPath.dropLast(1).lastOrNull()
    if (parentFolder == null && subfolders.isEmpty()) return
    Column(
        modifier = Modifier.fillMaxWidth()
            .padding(
                start = 6.dp,
                top = if (parentFolder == null) 2.dp else 6.dp,
                end = 6.dp,
                bottom = 8.dp
            )
    ) {
        if (parentFolder != null) {
            Surface(
                color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.combinedClickable(
                    onClick = { onSelectFolder(parentFolder.id) },
                    onLongClick = null
                )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回上一级文件夹",
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        folderPath.joinToString(" / ") { it.name },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }
        if (subfolders.isNotEmpty()) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth()
                    .padding(top = if (parentFolder == null) 4.dp else 6.dp)
            ) {
                val columnCount = when {
                    maxWidth >= 1040.dp -> 4
                    maxWidth >= 720.dp -> 3
                    maxWidth >= 350.dp -> 2
                    else -> 1
                }
                val cardWidthFraction = when (columnCount) {
                    4 -> 0.225f
                    3 -> 0.30f
                    2 -> 0.47f
                    else -> 1f
                }
                val horizontalGap = when (columnCount) {
                    4 -> 22.dp
                    3 -> 20.dp
                    else -> 18.dp
                }
                FlowRow(
                    maxItemsInEachRow = columnCount,
                    horizontalArrangement = Arrangement.spacedBy(horizontalGap),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                    modifier = Modifier.fillMaxWidth()
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = 0.80f,
                                stiffness = 380f
                            )
                        )
                ) {
                    subfolders.forEach { folder ->
                        SubfolderCard(
                            folder = folder,
                            videoCount = subfolderVideoCounts[folder.id] ?: 0,
                            onClick = { onSelectFolder(folder.id) },
                            onLongClick = { onFolderLongPress(folder) },
                            modifier = Modifier.fillMaxWidth(cardWidthFraction)
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        } else {
            Spacer(Modifier.height(10.dp))
        }
    }
}

private val FrostedFolderBackShape = GenericShape { size, _ ->
    val radius = size.height * 0.075f
    val shoulderY = size.height * 0.11f
    val tabCurveStartX = size.width * 0.27f
    val tabShoulderX = size.width * 0.41f

    moveTo(radius, 0f)
    lineTo(tabCurveStartX, 0f)
    cubicTo(
        size.width * 0.31f,
        0f,
        size.width * 0.34f,
        shoulderY,
        tabShoulderX,
        shoulderY
    )
    lineTo(size.width - radius, shoulderY)
    quadraticTo(size.width, shoulderY, size.width, shoulderY + radius)
    lineTo(size.width, size.height - radius)
    quadraticTo(size.width, size.height, size.width - radius, size.height)
    lineTo(radius, size.height)
    quadraticTo(0f, size.height, 0f, size.height - radius)
    lineTo(0f, radius)
    quadraticTo(0f, 0f, radius, 0f)
    close()
}

@Composable
private fun SubfolderCard(
    folder: LibraryFolder,
    videoCount: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val background = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val lightSurface = surface.red * 0.299f +
        surface.green * 0.587f +
        surface.blue * 0.114f > 0.5f
    val rearBrush = Brush.linearGradient(
        colors = if (lightSurface) {
            listOf(
                Color.White.copy(alpha = 0.92f).compositeOver(background),
                Color(0xFFDCEBFF).copy(alpha = 0.72f).compositeOver(background),
                surfaceVariant.copy(alpha = 0.58f).compositeOver(background),
                Color.White.copy(alpha = 0.82f).compositeOver(background)
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.12f).compositeOver(background),
                surface.copy(alpha = 0.48f).compositeOver(background),
                surfaceVariant.copy(alpha = 0.36f).compositeOver(background)
            )
        }
    )
    val pocketBrush = Brush.linearGradient(
        colors = if (lightSurface) {
            listOf(
                Color.White.copy(alpha = 0.96f).compositeOver(background),
                Color(0xFFF4F8FF).copy(alpha = 0.88f).compositeOver(background),
                Color(0xFFDDEBFC).copy(alpha = 0.68f).compositeOver(background),
                surfaceVariant.copy(alpha = 0.54f).compositeOver(background),
                Color.White.copy(alpha = 0.86f).compositeOver(background)
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.14f).compositeOver(background),
                surface.copy(alpha = 0.52f).compositeOver(background),
                surfaceVariant.copy(alpha = 0.40f).compositeOver(background),
                Color.White.copy(alpha = 0.08f).compositeOver(background)
            )
        }
    )
    val glassEdgeBrush = Brush.linearGradient(
        colors = if (lightSurface) {
            listOf(
                Color.White.compositeOver(background),
                Color.White.copy(alpha = 0.78f).compositeOver(background),
                MaterialTheme.colorScheme.outline.copy(alpha = 0.34f)
                    .compositeOver(background),
                Color.White.copy(alpha = 0.94f).compositeOver(background)
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.28f).compositeOver(background),
                MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                    .compositeOver(background),
                Color.White.copy(alpha = 0.12f).compositeOver(background)
            )
        }
    )
    val playBrush = Brush.radialGradient(
        colors = if (lightSurface) {
            listOf(
                Color.White.copy(alpha = 0.86f).compositeOver(background),
                Color(0xFFEAF3FF).copy(alpha = 0.52f).compositeOver(background)
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.18f).compositeOver(background),
                surfaceVariant.copy(alpha = 0.46f).compositeOver(background)
            )
        }
    )
    val pocketShape = RoundedCornerShape(18.dp)
    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1.48f)
            .shadow(4.dp, RoundedCornerShape(18.dp), clip = false)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        val pocketTop = maxHeight * 0.18f
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .align(Alignment.TopStart)
                .clip(FrostedFolderBackShape)
                .background(rearBrush)
                .border(1.dp, glassEdgeBrush, FrostedFolderBackShape)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .align(Alignment.BottomCenter)
                .clip(pocketShape)
                .background(pocketBrush)
                .border(1.dp, glassEdgeBrush, pocketShape)
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(
                    top = pocketTop + 10.dp,
                    end = 11.dp
                )
                .size(34.dp)
                .align(Alignment.TopEnd)
                .shadow(1.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(playBrush, CircleShape)
                .border(1.dp, glassEdgeBrush, CircleShape)
        ) {
            Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
                    .copy(alpha = 0.72f),
                modifier = Modifier.size(19.dp)
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(
                    start = 15.dp,
                    end = 15.dp,
                    bottom = 24.dp
                )
        ) {
            Text(
                folder.name,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "共 $videoCount 个视频",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
    }
}

@Composable
private fun FolderEmptyState(
    selectedFolderName: String,
    onPickVideos: () -> Unit,
    onPickFolder: () -> Unit,
    onNewFolder: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 28.dp)
    ) {
        Icon(
            Icons.Rounded.FolderOpen,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(46.dp)
        )
        Text(
            "“$selectedFolderName”还是空的",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 12.dp)
        )
        Text(
            "可以添加视频、导入整个文件夹，或继续新建子文件夹",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 6.dp, bottom = 16.dp)
        )
        FilledTonalButton(
            onClick = onPickVideos,
            modifier = Modifier.fillMaxWidth(0.82f)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Text("导入视频", Modifier.padding(start = 8.dp))
        }
        FilledTonalButton(
            onClick = onPickFolder,
            modifier = Modifier.fillMaxWidth(0.82f)
        ) {
            Icon(Icons.Rounded.FolderOpen, contentDescription = null)
            Text("导入整个文件夹", Modifier.padding(start = 8.dp))
        }
        FilledTonalButton(
            onClick = onNewFolder,
            modifier = Modifier.fillMaxWidth(0.82f)
        ) {
            Icon(Icons.Rounded.Folder, contentDescription = null)
            Text("新建子文件夹", Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun EmptyLibrary(
    isSearch: Boolean,
    selectedFolderName: String,
    onPickVideos: () -> Unit,
    onPickFolder: () -> Unit,
    onNewFolder: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().padding(28.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = CircleShape,
            shadowElevation = 5.dp,
            modifier = Modifier.size(92.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
            }
        }
        Text(
            if (isSearch) "没有匹配结果" else "还没有视频捏 (～￣▽￣)～",
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 24.dp)
        )
        Text(
            if (isSearch) {
                "换个关键词试试"
            } else {
                "“$selectedFolderName”还没有视频，可导入视频或整个设备文件夹"
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp)
        )
        if (!isSearch) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 24.dp)
            ) {
                FilledTonalButton(
                    onClick = onPickVideos,
                    modifier = Modifier.fillMaxWidth(0.82f)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text("导入视频", Modifier.padding(start = 8.dp))
                }
                FilledTonalButton(
                    onClick = onPickFolder,
                    modifier = Modifier.fillMaxWidth(0.82f)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                    Text("导入整个文件夹", Modifier.padding(start = 8.dp))
                }
                FilledTonalButton(
                    onClick = onNewFolder,
                    modifier = Modifier.fillMaxWidth(0.82f)
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null)
                    Text("新建文件夹", Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun VideoCard(
    video: VideoItem,
    cacheStatus: OfflineCacheStatus?,
    onPlay: (VideoItem) -> Unit,
    onLongPress: (VideoItem) -> Unit,
    multiSelectMode: Boolean,
    selected: Boolean,
    onToggleSelection: (String) -> Unit,
    wideGrid: Boolean
) {
    DenseVideoItem(
        video = video,
        cacheStatus = cacheStatus,
        onPlay = onPlay,
        onLongPress = onLongPress,
        multiSelectMode = multiSelectMode,
        selected = selected,
        onToggleSelection = onToggleSelection,
        wideGrid = wideGrid
    )
}

@Composable
private fun VideoListRow(
    video: VideoItem,
    cacheStatus: OfflineCacheStatus?,
    onPlay: (VideoItem) -> Unit,
    onLongPress: (VideoItem) -> Unit,
    multiSelectMode: Boolean,
    selected: Boolean,
    onToggleSelection: (String) -> Unit
) {
    DenseVideoItem(
        video = video,
        cacheStatus = cacheStatus,
        onPlay = onPlay,
        onLongPress = onLongPress,
        multiSelectMode = multiSelectMode,
        selected = selected,
        onToggleSelection = onToggleSelection,
        wideGrid = false
    )
}

@Composable
private fun DenseVideoItem(
    video: VideoItem,
    cacheStatus: OfflineCacheStatus?,
    onPlay: (VideoItem) -> Unit,
    onLongPress: (VideoItem) -> Unit,
    multiSelectMode: Boolean,
    selected: Boolean,
    onToggleSelection: (String) -> Unit,
    wideGrid: Boolean
) {
    val thumbnailWidth = if (wideGrid) 148.dp else 124.dp
    val thumbnailHeight = 92.dp
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        },
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
            .combinedClickable(
                onClick = {
                    if (multiSelectMode) onToggleSelection(video.uri) else onPlay(video)
                },
                onLongClick = {
                    if (multiSelectMode) onToggleSelection(video.uri) else onLongPress(video)
                }
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
                .padding(vertical = if (wideGrid) 1.dp else 3.dp)
        ) {
            Box {
                VideoThumbnail(
                    video,
                    Modifier.size(width = thumbnailWidth, height = thumbnailHeight),
                    cachedPlaybackUri = cacheStatus?.localPlaybackUri
                )
                if (selected) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = "已选择",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.TopStart)
                            .padding(6.dp)
                            .background(MaterialTheme.colorScheme.surface, CircleShape)
                    )
                }
            }
            Column(
                Modifier.weight(1f)
                    .padding(start = 12.dp, end = 8.dp)
            ) {
                Text(
                    video.title,
                    fontSize = if (wideGrid) 14.sp else 15.sp,
                    fontWeight = if (wideGrid) FontWeight.Medium else FontWeight.SemiBold,
                    maxLines = if (wideGrid) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
                (video.resolutionTag ?: cacheStatus?.resolutionTag)?.let { tag ->
                    ResolutionTag(
                        tag = tag,
                        remoteStreaming = video.sourceType != VideoSourceType.LOCAL &&
                            cacheStatus?.state != OfflineCacheState.CACHED,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Text(
                        videoExtension(video),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        video.durationText,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    if (video.progress > 0f) {
                        Spacer(Modifier.width(10.dp))
                        VideoPlaybackProgress(video.progress)
                    }
                }
                if (video.sourceType != VideoSourceType.LOCAL &&
                    cacheStatus != null
                ) {
                    Text(
                        text = when (cacheStatus.state) {
                            OfflineCacheState.CACHED ->
                                "已离线缓存 · ${formatFileSize(cacheStatus.downloadedBytes)}"
                            OfflineCacheState.DOWNLOADING ->
                                "${cacheStatus.sourceLabel.orEmpty()}缓存中 " +
                                    cacheProgressText(cacheStatus)
                            OfflineCacheState.QUEUED ->
                                "${cacheStatus.sourceLabel.orEmpty()}等待缓存"
                            OfflineCacheState.FAILED -> "缓存失败"
                        },
                        color = if (cacheStatus.state == OfflineCacheState.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ResolutionTag(
    tag: String,
    modifier: Modifier = Modifier,
    remoteStreaming: Boolean = false
) {
    Surface(
        color = if (remoteStreaming) MaterialTheme.colorScheme.primary else SweetTag,
        shape = RoundedCornerShape(7.dp),
        modifier = modifier
    ) {
        Text(
            tag,
            color = if (remoteStreaming) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                Color(0xFF392400)
            },
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun VideoPlaybackProgress(progress: Float) {
    val safeProgress = progress.coerceIn(0f, 1f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            Modifier.width(44.dp).height(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth(safeProgress)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
        Text(
            if (safeProgress in 0f..0.009999f) "<1%" else "${(safeProgress * 100).toInt()}%",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp
        )
    }
}

private fun videoExtension(video: VideoItem): String {
    val fromTitle = video.title.substringAfterLast('.', "").lowercase(Locale.getDefault())
    val fromUri = Uri.parse(video.uri).lastPathSegment
        ?.substringAfterLast('.', "")
        ?.lowercase(Locale.getDefault())
        .orEmpty()
    return (fromTitle.ifBlank { fromUri }).ifBlank { "视频" }
}

@Composable
private fun VideoThumbnail(
    video: VideoItem,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(12.dp),
    placeholderColor: Color = Color(0xFF111111),
    showPlayIcon: Boolean = true,
    cachedPlaybackUri: String? = null
) {
    val context = LocalContext.current
    val isAudio = video.isAudioItem
    val videoSources = remember(
        video.uri,
        video.sourceType,
        video.thumbnailSourceUri,
        video.playbackUri,
        video.requestHeaders,
        cachedPlaybackUri,
        isAudio
    ) {
        if (isAudio) emptyList() else thumbnailVideoSources(video, cachedPlaybackUri)
    }
    val cacheKey = remember(video.uri, video.thumbnailUrl, videoSources) {
        buildString {
            append(video.uri)
            append('|')
            append(video.thumbnailUrl.orEmpty())
            videoSources.forEach {
                append('|')
                append(it)
            }
        }
    }
    var thumbnail by remember(cacheKey) {
        mutableStateOf(ThumbnailMemoryCache.get(cacheKey))
    }
    LaunchedEffect(cacheKey) {
        ThumbnailMemoryCache.get(cacheKey)?.let {
            thumbnail = it
            return@LaunchedEffect
        }
        thumbnail = withContext(Dispatchers.IO) {
            ThumbnailDecodeSemaphore.withPermit decode@{
                val diskFile = thumbnailDiskCacheFile(context.cacheDir, video.uri)
                decodeSampledBitmapFile(
                    diskFile,
                    THUMBNAIL_WIDTH,
                    THUMBNAIL_HEIGHT
                )?.let { return@decode it }
                video.thumbnailUrl?.let { value ->
                    downloadThumbnail(value, video.requestHeaders)?.let { bytes ->
                        decodeSampledBitmap(
                            bytes,
                            THUMBNAIL_WIDTH,
                            THUMBNAIL_HEIGHT
                        )
                    }?.let { bitmap ->
                        writeThumbnailDiskCache(diskFile, bitmap)
                        return@decode bitmap
                    }
                }
                videoSources.forEach { source ->
                    decodeVideoFrame(context, source, video.requestHeaders)?.let { bitmap ->
                        writeThumbnailDiskCache(diskFile, bitmap)
                        return@decode bitmap
                    }
                }
                null
            }
        }
        thumbnail?.let { ThumbnailMemoryCache.put(cacheKey, it) }
    }
    Box(
        modifier = modifier.clip(shape)
            .background(placeholderColor),
        contentAlignment = Alignment.Center
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (isAudio) {
            Icon(
                Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.82f),
                modifier = Modifier.size(38.dp)
            )
        } else if (showPlayIcon) {
            Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.82f),
                modifier = Modifier.size(42.dp)
            )
        }
    }
}

private object ThumbnailMemoryCache : LruCache<String, Bitmap>(24 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int =
        (value.allocationByteCount / 1024).coerceAtLeast(1)
}

private val ThumbnailDecodeSemaphore = Semaphore(2)
private const val THUMBNAIL_WIDTH = 384
private const val THUMBNAIL_HEIGHT = 216
private const val MAX_THUMBNAIL_DOWNLOAD_BYTES = 5 * 1024 * 1024
private const val THUMBNAIL_CACHE_DIRECTORY = "video_thumbnails"
private const val THUMBNAIL_CACHE_VERSION = 2
private const val THUMBNAIL_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"

internal fun shouldDismissSearchFocus(
    searchFocused: Boolean,
    searchBounds: Rect?,
    tapPosition: Offset
): Boolean = searchFocused &&
    searchBounds != null &&
    !searchBounds.contains(tapPosition)

internal fun thumbnailVideoSources(
    video: VideoItem,
    cachedPlaybackUri: String?
): List<String> = buildList {
    fun addIfUsable(value: String?) {
        val source = value?.takeIf(String::isNotBlank) ?: return
        if (!source.startsWith("baidupan://") && source !in this) add(source)
    }
    addIfUsable(cachedPlaybackUri)
    addIfUsable(video.thumbnailSourceUri)
    addIfUsable(video.playbackUri)
    if (video.sourceType == VideoSourceType.LOCAL) addIfUsable(video.uri)
}

private fun downloadThumbnail(
    value: String,
    requestHeaders: Map<String, String> = emptyMap()
): ByteArray? = runCatching {
    val connection = URL(value).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.instanceFollowRedirects = true
        thumbnailNetworkHeaders(value, requestHeaders).forEach(connection::setRequestProperty)
        if (connection.responseCode !in 200..299) return@runCatching null
        connection.inputStream.use {
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var remaining = MAX_THUMBNAIL_DOWNLOAD_BYTES
            while (remaining > 0) {
                val count = it.read(buffer, 0, minOf(buffer.size, remaining))
                if (count < 0) break
                output.write(buffer, 0, count)
                remaining -= count
            }
            output.toByteArray().takeIf(ByteArray::isNotEmpty)
        }
    } finally {
        connection.disconnect()
    }
}.getOrNull()

internal fun thumbnailNetworkHeaders(
    source: String,
    requestHeaders: Map<String, String>
): Map<String, String> = buildMap {
    put("User-Agent", THUMBNAIL_USER_AGENT)
    if (source.contains("baidu", ignoreCase = true)) {
        put("Referer", "https://pan.baidu.com/")
    }
    putAll(requestHeaders)
}

private fun decodeVideoFrame(
    context: android.content.Context,
    source: String,
    requestHeaders: Map<String, String> = emptyMap()
): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        val uri = Uri.parse(source)
        when (uri.scheme?.lowercase(Locale.ROOT)) {
            "http", "https" -> retriever.setDataSource(
                source,
                thumbnailNetworkHeaders(source, requestHeaders)
            )
            "file" -> retriever.setDataSource(uri.path ?: source)
            null, "" -> retriever.setDataSource(source)
            else -> retriever.setDataSource(context, uri)
        }
        val durationMs = retriever.extractMetadata(
            MediaMetadataRetriever.METADATA_KEY_DURATION
        )?.toLongOrNull() ?: 0L
        for (timeUs in thumbnailFrameTimesUs(durationMs)) {
            val frame = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        THUMBNAIL_WIDTH,
                        THUMBNAIL_HEIGHT
                    )
                } else {
                    retriever.getFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                    )?.scaledToFit(THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT)
                }
            }.getOrNull()
            if (frame != null && !isMostlyBlackThumbnail(frame)) return frame
            frame?.recycle()
        }
        null
    } catch (_: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

internal fun thumbnailFrameTimesUs(durationMs: Long): List<Long> {
    val durationUs = durationMs.coerceAtLeast(0L) * 1_000L
    return buildList {
        if (durationUs > 0) {
            add((durationUs * 8 / 100).coerceAtMost(30_000_000L))
            add(durationUs * 3 / 100)
        }
        addAll(listOf(10_000_000L, 5_000_000L, 2_000_000L, 1_000_000L, 500_000L, 0L))
    }.filter { durationUs <= 0 || it < durationUs }.distinct()
}

private fun isMostlyBlackThumbnail(bitmap: Bitmap): Boolean {
    var dark = 0
    var sampled = 0
    val stepX = (bitmap.width / 12).coerceAtLeast(1)
    val stepY = (bitmap.height / 8).coerceAtLeast(1)
    for (y in 0 until bitmap.height step stepY) {
        for (x in 0 until bitmap.width step stepX) {
            val pixel = bitmap.getPixel(x, y)
            val red = pixel shr 16 and 0xFF
            val green = pixel shr 8 and 0xFF
            val blue = pixel and 0xFF
            if ((red * 3 + green * 6 + blue) / 10 < 18) dark++
            sampled++
        }
    }
    return sampled > 0 && dark * 100 / sampled >= 92
}

private fun thumbnailDiskCacheFile(cacheDir: File, videoUri: String): File {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest("$THUMBNAIL_CACHE_VERSION:$videoUri".toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
    return File(File(cacheDir, THUMBNAIL_CACHE_DIRECTORY), "$digest.jpg")
}

private fun writeThumbnailDiskCache(destination: File, bitmap: Bitmap) {
    runCatching {
        destination.parentFile?.mkdirs()
        val temporary = File(destination.parentFile, "${destination.name}.tmp")
        FileOutputStream(temporary).use { output ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)
        }
        if (!temporary.renameTo(destination)) {
            temporary.copyTo(destination, overwrite = true)
            temporary.delete()
        }
    }
}

private fun decodeSampledBitmapFile(
    file: File,
    targetWidth: Int,
    targetHeight: Int
): Bitmap? {
    if (!file.isFile || file.length() <= 0) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        file.delete()
        return null
    }
    val sample = bitmapSampleSize(bounds.outWidth, bounds.outHeight, targetWidth, targetHeight)
    return BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
    )?.scaledToFit(targetWidth, targetHeight)
}

private fun decodeSampledBitmap(bytes: ByteArray, targetWidth: Int, targetHeight: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val sample = bitmapSampleSize(bounds.outWidth, bounds.outHeight, targetWidth, targetHeight)
    return BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
    )?.scaledToFit(targetWidth, targetHeight)
}

private fun bitmapSampleSize(
    width: Int,
    height: Int,
    targetWidth: Int,
    targetHeight: Int
): Int {
    var sample = 1
    while (
        width / (sample * 2) >= targetWidth &&
        height / (sample * 2) >= targetHeight
    ) {
        sample *= 2
    }
    return sample
}

private fun Bitmap.scaledToFit(targetWidth: Int, targetHeight: Int): Bitmap {
    if (width <= targetWidth && height <= targetHeight) return this
    val scale = minOf(
        targetWidth.toFloat() / width.toFloat(),
        targetHeight.toFloat() / height.toFloat()
    )
    val scaled = Bitmap.createScaledBitmap(
        this,
        (width * scale).toInt().coerceAtLeast(1),
        (height * scale).toInt().coerceAtLeast(1),
        true
    )
    if (scaled !== this) recycle()
    return scaled
}

@Composable
private fun SettingsContent(
    showBack: Boolean,
    onBack: () -> Unit,
    onOpenCacheFiles: () -> Unit,
    darkTheme: Boolean?,
    onThemeChange: (Boolean?) -> Unit,
    displayMode: DisplayMode,
    onDisplayModeChange: (DisplayMode) -> Unit,
    keepScreenOn: Boolean,
    onKeepScreenOnChange: (Boolean) -> Unit,
    gestureControl: Boolean,
    onGestureControlChange: (Boolean) -> Unit,
    showHomeFolder: Boolean,
    onShowHomeFolderChange: (Boolean) -> Unit,
    cacheConcurrency: Int,
    onCacheConcurrencyChange: (Int) -> Unit
) {
    var concurrencyMenuOpen by remember { mutableStateOf(false) }
    LazyColumn(
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showBack) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回首页")
                    }
                }
                Text("设置", style = MaterialTheme.typography.titleLarge)
            }
        }
        item {
            SettingsCard("外观") {
                Text("主题", fontWeight = FontWeight.SemiBold)
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (maxWidth < 500.dp) {
                        Column {
                            ThemeChoice(
                                "跟随系统",
                                darkTheme == null,
                                { onThemeChange(null) },
                                Modifier.fillMaxWidth()
                            )
                            ThemeChoice(
                                "浅色",
                                darkTheme == false,
                                { onThemeChange(false) },
                                Modifier.fillMaxWidth()
                            )
                            ThemeChoice(
                                "深色",
                                darkTheme == true,
                                { onThemeChange(true) },
                                Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ThemeChoice(
                                "跟随系统",
                                darkTheme == null,
                                { onThemeChange(null) },
                                Modifier.weight(1f)
                            )
                            ThemeChoice(
                                "浅色",
                                darkTheme == false,
                                { onThemeChange(false) },
                                Modifier.weight(1f)
                            )
                            ThemeChoice(
                                "深色",
                                darkTheme == true,
                                { onThemeChange(true) },
                                Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
        item {
            SettingsCard("列表布局") {
                Text(
                    "视频列表显示方式",
                    fontWeight = FontWeight.SemiBold
                )
                LayoutModeSelector(
                    displayMode = displayMode,
                    onDisplayModeChange = onDisplayModeChange,
                    modifier = Modifier.padding(top = 10.dp)
                )
                Text(
                    "双列模式会在横屏中同时显示 4–6 个视频，竖屏自动保持单列。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
        item {
            SettingsCard("文件夹") {
                SettingsToggle(
                    title = "显示“首页”文件夹",
                    subtitle = "关闭后，顶部标签和侧边栏仅显示自己创建的文件夹",
                    checked = showHomeFolder,
                    onCheckedChange = onShowHomeFolderChange
                )
            }
        }
        item {
            SettingsCard("存储") {
                SettingsAction(
                    icon = Icons.Rounded.Download,
                    title = "缓存文件",
                    subtitle = "查看已完成和缓存中任务，支持批量管理",
                    onClick = onOpenCacheFiles
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("同时缓存任务数", fontWeight = FontWeight.SemiBold)
                        Text(
                            "其余任务保留在应用队列中，按顺序开始",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Box {
                        TextButton(onClick = { concurrencyMenuOpen = true }) {
                            Text("$cacheConcurrency 个")
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = concurrencyMenuOpen,
                            onDismissRequest = { concurrencyMenuOpen = false }
                        ) {
                            OfflineCacheManager.ALLOWED_CONCURRENCY.forEach { value ->
                                DropdownMenuItem(
                                    text = { Text("$value 个") },
                                    onClick = {
                                        concurrencyMenuOpen = false
                                        onCacheConcurrencyChange(value)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            SettingsCard("播放器") {
                SettingsToggle(
                    title = "播放时保持屏幕常亮",
                    subtitle = "避免长视频播放过程中自动锁屏",
                    checked = keepScreenOn,
                    onCheckedChange = onKeepScreenOnChange
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                SettingsToggle(
                    title = "手势控制",
                    subtitle = "左侧调节亮度，右侧调节音量，双击快进/快退",
                    checked = gestureControl,
                    onCheckedChange = onGestureControlChange
                )
            }
        }
        item {
            SettingsCard("本地播放") {
                Text("视频访问使用 Android 系统文件选择器，不会上传或复制视频。")
                Text(
                    "导入整个文件夹会递归扫描子目录并保留目录结构，重启后仍可使用。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

private enum class CacheFilesTab { COMPLETED, ACTIVE }

@Composable
private fun CacheFilesContent(
    state: SweetVideoUiState,
    onBack: () -> Unit,
    onPlay: (VideoItem) -> Unit,
    onMove: (Collection<String>) -> Unit,
    onRemove: (Collection<String>) -> Unit,
    onCancel: (Collection<String>) -> Unit,
    onCacheConcurrencyChange: (Int) -> Unit
) {
    val cachedVideos = remember(state.videos, state.offlineCacheStatuses) {
        state.videos.filter { video ->
            state.offlineCacheStatuses[video.uri]?.state == OfflineCacheState.CACHED
        }
    }
    val activeVideos = remember(state.videos, state.offlineCacheStatuses) {
        state.videos.filter { video ->
            state.offlineCacheStatuses[video.uri]?.state?.let {
                it != OfflineCacheState.CACHED
            } == true
        }
    }
    var tab by remember { mutableStateOf(CacheFilesTab.COMPLETED) }
    val visibleVideos = if (tab == CacheFilesTab.COMPLETED) cachedVideos else activeVideos
    val visibleUris = visibleVideos.mapTo(mutableSetOf()) { it.uri }
    var selectedUris by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var concurrencyMenuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(visibleUris, tab) {
        selectedUris = selectedUris.intersect(visibleUris)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回设置")
            }
            Column(Modifier.weight(1f)) {
                Text("缓存文件", style = MaterialTheme.typography.titleLarge)
                Text(
                    "${cachedVideos.size} 个已缓存 · ${activeVideos.size} 个任务",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Box {
                TextButton(onClick = { concurrencyMenuOpen = true }) {
                    Text("并发 ${state.cacheConcurrency}")
                }
                DropdownMenu(
                    expanded = concurrencyMenuOpen,
                    onDismissRequest = { concurrencyMenuOpen = false }
                ) {
                    OfflineCacheManager.ALLOWED_CONCURRENCY.forEach { value ->
                        DropdownMenuItem(
                            text = { Text("$value 个同时缓存") },
                            onClick = {
                                concurrencyMenuOpen = false
                                onCacheConcurrencyChange(value)
                            }
                        )
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)
        ) {
            if (tab == CacheFilesTab.COMPLETED) {
                FilledTonalButton(onClick = {}, modifier = Modifier.weight(1f)) {
                    Text("已缓存 ${cachedVideos.size}")
                }
            } else {
                TextButton(
                    onClick = {
                        tab = CacheFilesTab.COMPLETED
                        selectedUris = emptySet()
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("已缓存 ${cachedVideos.size}") }
            }
            if (tab == CacheFilesTab.ACTIVE) {
                FilledTonalButton(onClick = {}, modifier = Modifier.weight(1f)) {
                    Text("缓存中 ${activeVideos.size}")
                }
            } else {
                TextButton(
                    onClick = {
                        tab = CacheFilesTab.ACTIVE
                        selectedUris = emptySet()
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("缓存中 ${activeVideos.size}") }
            }
        }

        if (tab == CacheFilesTab.COMPLETED && cachedVideos.isNotEmpty()) {
            Text(
                "${formatFileSize(
                    cachedVideos.sumOf {
                        state.offlineCacheStatuses[it.uri]?.downloadedBytes ?: 0L
                    }
                )} 已保存在设备",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
        }

        AnimatedVisibility(
            visible = selectedUris.isNotEmpty(),
            enter = fadeIn(tween(170)) + slideInVertically(tween(220)) { -it / 2 },
            exit = fadeOut(tween(130)) + slideOutVertically(tween(170)) { -it / 2 }
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        "已选 ${selectedUris.size} 个",
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f).padding(start = 8.dp)
                    )
                    TextButton(onClick = {
                        selectedUris = if (selectedUris.size == visibleUris.size) {
                            emptySet()
                        } else {
                            visibleUris
                        }
                    }) {
                        Icon(Icons.Rounded.SelectAll, contentDescription = null)
                        Text(
                            if (selectedUris.size == visibleUris.size) "取消全选" else "全选",
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                    if (tab == CacheFilesTab.COMPLETED) {
                        TextButton(onClick = {
                            onMove(selectedUris)
                            selectedUris = emptySet()
                        }) {
                            Icon(
                                Icons.AutoMirrored.Rounded.DriveFileMove,
                                contentDescription = null
                            )
                            Text("移动", modifier = Modifier.padding(start = 4.dp))
                        }
                        TextButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Rounded.Delete, contentDescription = null)
                            Text("删除", modifier = Modifier.padding(start = 4.dp))
                        }
                    } else {
                        TextButton(onClick = {
                            val targets = selectedUris
                            selectedUris = emptySet()
                            onCancel(targets)
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = null)
                            Text("取消任务", modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                    IconButton(onClick = { selectedUris = emptySet() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "退出多选")
                    }
                }
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val twoColumns = maxWidth >= 720.dp && maxWidth > maxHeight
            when {
                visibleVideos.isEmpty() -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize().padding(28.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = CircleShape,
                        shadowElevation = 4.dp,
                        modifier = Modifier.size(88.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (tab == CacheFilesTab.COMPLETED) {
                                    Icons.Rounded.Download
                                } else {
                                    Icons.Rounded.CheckCircle
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                    }
                    Text(
                        if (tab == CacheFilesTab.COMPLETED) {
                            "还没有缓存完成的视频"
                        } else {
                            "当前没有缓存任务"
                        },
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 20.dp)
                    )
                    Text(
                        if (tab == CacheFilesTab.COMPLETED) {
                            "在网盘音视频的长按菜单中选择“离线缓存”"
                        } else {
                            "排队、下载、暂停和失败任务会显示在这里"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                else -> LazyVerticalGrid(
                    columns = if (twoColumns) GridCells.Fixed(2) else GridCells.Fixed(1),
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        top = 10.dp,
                        end = 14.dp,
                        bottom = 24.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(visibleVideos, key = { it.uri }) { video ->
                        DenseVideoItem(
                            video = video,
                            cacheStatus = state.offlineCacheStatuses[video.uri],
                            onPlay = { selected ->
                                if (tab == CacheFilesTab.COMPLETED) onPlay(selected)
                            },
                            onLongPress = {
                                selectedUris = selectedUris + video.uri
                            },
                            multiSelectMode = selectedUris.isNotEmpty(),
                            selected = video.uri in selectedUris,
                            onToggleSelection = { uri ->
                                selectedUris = if (uri in selectedUris) {
                                    selectedUris - uri
                                } else {
                                    selectedUris + uri
                                }
                            },
                            wideGrid = twoColumns
                        )
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        GlassAlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除所选缓存？") },
            text = {
                Text(
                    "只会删除 ${selectedUris.size} 个设备缓存文件，不会删除播放列表记录或网盘源文件。之后联网即可继续播放，也可以重新缓存。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val targets = selectedUris
                    confirmDelete = false
                    selectedUris = emptySet()
                    onRemove(targets)
                }) { Text("删除缓存") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            }
        )
    }
}

internal fun cacheProgressText(status: OfflineCacheStatus): String {
    val downloaded = status.downloadedBytes.coerceAtLeast(0L)
    val total = status.totalBytes.coerceAtLeast(0L)
    if (downloaded <= 0L) return if (total > 0L) "0%" else "等待下载"
    val speed = status.bytesPerSecond.takeIf { it > 0 }
        ?.let { "${formatFileSize(it)}/s" }
    val eta = status.etaSeconds?.let(::formatEta)
    if (total <= 0L) {
        return listOfNotNull("已下载 ${formatFileSize(downloaded)}", speed)
            .joinToString(" · ")
    }
    val percentage = downloaded.toDouble() * 100.0 / total.toDouble()
    val label = if (percentage < 1.0) "<1%" else "${percentage.toInt().coerceAtMost(100)}%"
    return listOfNotNull(
        "$label · ${formatFileSize(downloaded)} / ${formatFileSize(total)}",
        speed,
        eta?.let { "剩余约 $it" }
    ).joinToString(" · ")
}

private fun formatEta(seconds: Long): String = when {
    seconds < 60 -> "${seconds.coerceAtLeast(1)} 秒"
    seconds < 3_600 -> "${(seconds + 59) / 60} 分钟"
    else -> {
        val hours = seconds / 3_600
        val minutes = (seconds % 3_600 + 59) / 60
        if (minutes > 0) "$hours 小时 $minutes 分钟" else "$hours 小时"
    }
}

private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L ->
        String.format(Locale.getDefault(), "%.1f GB", bytes / 1073741824.0)
    bytes >= 1024L * 1024L ->
        String.format(Locale.getDefault(), "%.0f MB", bytes / 1048576.0)
    bytes >= 1024L -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

@Composable
private fun SettingsAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(
                    subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LayoutModeSelector(
    displayMode: DisplayMode,
    onDisplayModeChange: (DisplayMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.64f),
        shape = RoundedCornerShape(24.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(3.dp)) {
            LayoutModeChoice(
                label = "双列",
                selected = displayMode == DisplayMode.GRID,
                onClick = { onDisplayModeChange(DisplayMode.GRID) },
                modifier = Modifier.weight(1f)
            )
            LayoutModeChoice(
                label = "单列",
                selected = displayMode == DisplayMode.LIST,
                onClick = { onDisplayModeChange(DisplayMode.LIST) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun LayoutModeChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        shape = RoundedCornerShape(21.dp),
        modifier = modifier.heightIn(min = 46.dp).combinedClickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                label,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                title,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(bottom = 14.dp)
            )
            content()
        }
    }
}

@Composable
private fun ThemeChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.combinedClickable(onClick = onClick).padding(end = 8.dp)
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SettingsToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AboutContent(showBack: Boolean, onBack: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(top = 24.dp, start = 24.dp, end = 24.dp)
    ) {
        if (showBack) {
            IconButton(onClick = onBack, modifier = Modifier.align(Alignment.Start)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回首页")
            }
        }
        Image(
            painter = painterResource(R.drawable.sweet_video),
            contentDescription = null,
            modifier = Modifier.size(112.dp).clip(RoundedCornerShape(28.dp))
        )
        Text(
            "流心播放器 HD",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 20.dp)
        )
        Text(
            "Android 手机 / 平板适配版 · ${BuildConfig.VERSION_NAME}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth().padding(top = 30.dp)
        ) {
            Column(Modifier.padding(22.dp)) {
                Text("关于本版本", fontWeight = FontWeight.Bold)
                Text(
                    "本软件基于鸿蒙版 SweetVideo 项目开发，针对 Android 手机和平板的" +
                        "大屏、横屏与触控操作进行了适配，仅供交流学习使用。",
                    lineHeight = 24.sp,
                    modifier = Modifier.padding(top = 10.dp)
                )
                Text(
                    "请大家多多支持鸿蒙版原作者“白细胞一般兵”。\n" +
                        "鸿蒙版交流 QQ 群：973792610",
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    lineHeight = 23.sp,
                    modifier = Modifier.padding(top = 12.dp)
                )
                Text(
                    "这是独立的非官方 Android 适配版本，遵循 GPL-3.0 开源许可。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 24.dp)
        ) {
            Column(Modifier.padding(18.dp)) {
                Text("核心能力", fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 12.dp)
                ) {
                    listOf("本地媒体", "阿里云盘", "夸克扫码", "续播记忆", "离线缓存")
                        .forEach { label ->
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                shape = CircleShape
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                }
            }
        }
    }
}

private fun greetingText(): String {
    val hour = SimpleDateFormat("H", Locale.getDefault()).format(Date()).toIntOrNull() ?: 12
    return when (hour) {
        in 5..10 -> "早上好"
        in 11..13 -> "中午好"
        in 14..18 -> "下午好"
        else -> "晚上好"
    }
}
