package cn.yebing.sweetvideo.android

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduCloudFile
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduImportRequest
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduNetdiskClient
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduSessionStore
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduVideoMetadata
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavClient
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavImportRequest
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavSessionStore
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavCloudFile
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavDownloadLocation
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavVideoMetadata
import cn.yebing.sweetvideo.android.cloud.aliyun.EmbeddedOpenListManager
import cn.yebing.sweetvideo.android.data.CloudDownloadIdentity
import cn.yebing.sweetvideo.android.data.CloudDownloadLocation
import cn.yebing.sweetvideo.android.data.ImportResult
import cn.yebing.sweetvideo.android.data.OfflineCacheManager
import cn.yebing.sweetvideo.android.data.OfflineCacheState
import cn.yebing.sweetvideo.android.data.OfflineCacheStatus
import cn.yebing.sweetvideo.android.data.VideoRepository
import cn.yebing.sweetvideo.android.model.HOME_FOLDER_ID
import cn.yebing.sweetvideo.android.model.LibraryFolder
import cn.yebing.sweetvideo.android.model.VideoItem
import cn.yebing.sweetvideo.android.model.VideoSourceType
import cn.yebing.sweetvideo.android.model.cloudLabel
import cn.yebing.sweetvideo.android.model.isWebDav
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.text.Collator
import java.util.Locale
import java.util.UUID

enum class DisplayMode { GRID, LIST }
enum class SortMode { ADDED, NAME, DURATION, RECENT }
enum class FolderSortMode { ADDED, NAME, COUNT }
enum class HomeSection { LIBRARY, RECENT, SETTINGS, CACHE_FILES, ABOUT }

private fun sameFolderLevel(first: String?, second: String?): Boolean =
    first?.takeUnless { it == HOME_FOLDER_ID } ==
        second?.takeUnless { it == HOME_FOLDER_ID }

private val folderNameCollator = Collator.getInstance(Locale.CHINA).apply {
    strength = Collator.PRIMARY
}

internal fun compareFolderNames(first: String, second: String): Int {
    val token = Regex("\\d+|\\D+")
    val left = token.findAll(first.trim()).map(MatchResult::value).toList()
    val right = token.findAll(second.trim()).map(MatchResult::value).toList()
    for (index in 0 until minOf(left.size, right.size)) {
        val a = left[index]
        val b = right[index]
        val comparison = if (a.all(Char::isDigit) && b.all(Char::isDigit)) {
            val normalizedA = a.trimStart('0').ifEmpty { "0" }
            val normalizedB = b.trimStart('0').ifEmpty { "0" }
            normalizedA.length.compareTo(normalizedB.length)
                .takeIf { it != 0 }
                ?: normalizedA.compareTo(normalizedB)
                    .takeIf { it != 0 }
                ?: a.length.compareTo(b.length)
        } else {
            synchronized(folderNameCollator) { folderNameCollator.compare(a, b) }
        }
        if (comparison != 0) return comparison
    }
    return left.size.compareTo(right.size)
}

data class FolderTreeEntry(
    val folder: LibraryFolder,
    val depth: Int
)

data class SweetVideoUiState(
    val videos: List<VideoItem> = emptyList(),
    val folders: List<LibraryFolder> = emptyList(),
    val isLoading: Boolean = true,
    val isImporting: Boolean = false,
    val importingMessage: String? = null,
    val search: String = "",
    val selectedFolderId: String = HOME_FOLDER_ID,
    val section: HomeSection = HomeSection.LIBRARY,
    val displayMode: DisplayMode = DisplayMode.GRID,
    val sortMode: SortMode = SortMode.ADDED,
    val ascending: Boolean = true,
    val folderSortMode: FolderSortMode = FolderSortMode.ADDED,
    val folderAscending: Boolean = true,
    val folderSortLocked: Boolean = false,
    val darkTheme: Boolean? = null,
    val keepScreenOn: Boolean = true,
    val gestureControl: Boolean = true,
    val showHomeFolder: Boolean = true,
    val currentVideo: VideoItem? = null,
    val openingVideoUri: String? = null,
    val openingMessage: String? = null,
    val multiSelectMode: Boolean = false,
    val selectedVideoUris: Set<String> = emptySet(),
    val offlineCacheStatuses: Map<String, OfflineCacheStatus> = emptyMap(),
    val cacheConcurrency: Int = 3,
    val notice: String? = null
) {
    val selectedFolderName: String
        get() = if (selectedFolderId == HOME_FOLDER_ID) {
            "首页"
        } else {
            folders.firstOrNull { it.id == selectedFolderId }?.name ?: "首页"
        }

    val selectedFolderPath: List<LibraryFolder>
        get() {
            if (selectedFolderId == HOME_FOLDER_ID) return emptyList()
            val foldersById = folders.associateBy(LibraryFolder::id)
            val path = mutableListOf<LibraryFolder>()
            val visited = mutableSetOf<String>()
            var current = foldersById[selectedFolderId]
            while (current != null && visited.add(current.id)) {
                path += current
                current = current.parentId
                    ?.takeUnless { it == HOME_FOLDER_ID }
                    ?.let(foldersById::get)
            }
            return path.asReversed()
        }

    val selectedRootFolderId: String
        get() = if (selectedFolderId == HOME_FOLDER_ID) {
            HOME_FOLDER_ID
        } else {
            selectedFolderPath.firstOrNull()?.id ?: selectedFolderId
        }

    val selectedParentFolderId: String?
        get() = selectedFolderPath.dropLast(1).lastOrNull()?.id

    val currentSubfolders: List<LibraryFolder>
        get() = if (selectedFolderId == HOME_FOLDER_ID) {
            emptyList()
        } else {
            sortFolders(folders.filter { it.parentId == selectedFolderId })
        }

    val folderTabs: List<LibraryFolder>
        get() = buildList {
            if (showHomeFolder) add(LibraryFolder(HOME_FOLDER_ID, "首页"))
            addAll(
                sortFolders(
                    folders.filter { it.parentId == null || it.parentId == HOME_FOLDER_ID }
                )
            )
        }

    val folderTree: List<FolderTreeEntry>
        get() {
            val result = mutableListOf<FolderTreeEntry>()
            val roots = sortFolders(
                folders.filter { it.parentId == null || it.parentId == HOME_FOLDER_ID }
            )
            val visited = mutableSetOf<String>()
            fun addBranch(folder: LibraryFolder, depth: Int) {
                if (!visited.add(folder.id)) return
                result += FolderTreeEntry(folder, depth)
                sortFolders(folders.filter { it.parentId == folder.id })
                    .forEach { addBranch(it, depth + 1) }
            }
            roots.forEach { addBranch(it, 0) }
            folders.filterNot { it.id in visited }
                .sortedBy { it.name }
                .forEach { addBranch(it, 0) }
            return result
        }

    val visibleVideos: List<VideoItem>
        get() {
            var result = videos.asSequence()
            if (section == HomeSection.RECENT) {
                result = result.filter { it.lastPlayedAt > 0 }
            } else if (selectedFolderId != HOME_FOLDER_ID) {
                result = if (folders.any { it.parentId == selectedFolderId }) {
                    emptySequence()
                } else {
                    result.filter { it.folderId == selectedFolderId }
                }
            }
            if (search.isNotBlank()) {
                result = result.filter { it.title.contains(search, ignoreCase = true) }
            }
            val filtered = result.toList()
            val sorted = when (sortMode) {
                SortMode.ADDED -> filtered
                SortMode.NAME -> filtered.sortedBy { it.title.lowercase() }
                SortMode.DURATION -> filtered.sortedBy { it.durationMs }
                SortMode.RECENT -> filtered.sortedBy { it.lastPlayedAt }
            }
            return if (ascending) sorted else sorted.reversed()
        }

    fun videoCount(folderId: String): Int {
        if (folderId == HOME_FOLDER_ID) return videos.size
        val accepted = descendantIds(folderId)
        return videos.count { it.folderId in accepted }
    }

    fun folderPreviewVideo(folderId: String): VideoItem? {
        val accepted = descendantIds(folderId)
        return videos.firstOrNull {
            it.folderId in accepted && !it.thumbnailUrl.isNullOrBlank()
        } ?: videos.firstOrNull { it.folderId in accepted }
    }

    fun isFolderDescendant(folderId: String, possibleParentId: String): Boolean =
        possibleParentId in descendantIds(folderId)

    private fun sortFolders(values: List<LibraryFolder>): List<LibraryFolder> {
        val sorted = when (folderSortMode) {
            FolderSortMode.ADDED -> values.sortedWith(
                compareBy<LibraryFolder> { it.sortOrder }.thenBy { it.createdAt }
            )
            FolderSortMode.NAME -> values.sortedWith { first, second ->
                compareFolderNames(first.name, second.name)
            }
            FolderSortMode.COUNT -> values.sortedBy { videoCount(it.id) }
        }
        return if (folderAscending) sorted else sorted.reversed()
    }

    private fun descendantIds(parentId: String): Set<String> {
        val result = mutableSetOf(parentId)
        var changed: Boolean
        do {
            changed = false
            folders.forEach { folder ->
                if (folder.parentId in result && result.add(folder.id)) changed = true
            }
        } while (changed)
        return result
    }
}

internal data class FolderSidebarData(
    val tree: List<FolderTreeEntry>,
    val videoCounts: Map<String, Int>
)

internal fun buildFolderSidebarData(
    folders: List<LibraryFolder>,
    videos: List<VideoItem>,
    sortMode: FolderSortMode,
    ascending: Boolean,
    expandedFolderIds: Set<String> = emptySet()
): FolderSidebarData {
    val videoCounts = calculateFolderVideoCounts(folders, videos)
    val childrenByParent = folders.groupBy { folder ->
        folder.parentId?.takeUnless { it == HOME_FOLDER_ID }
    }

    fun sorted(values: List<LibraryFolder>): List<LibraryFolder> {
        val ordered = when (sortMode) {
            FolderSortMode.ADDED -> values.sortedWith(
                compareBy<LibraryFolder> { it.sortOrder }.thenBy { it.createdAt }
            )
            FolderSortMode.NAME -> values.sortedWith { first, second ->
                compareFolderNames(first.name, second.name)
            }
            FolderSortMode.COUNT -> values.sortedBy { videoCounts[it.id] ?: 0 }
        }
        return if (ascending) ordered else ordered.asReversed()
    }

    val tree = mutableListOf<FolderTreeEntry>()
    val visited = mutableSetOf<String>()
    fun addBranch(folder: LibraryFolder, depth: Int) {
        if (!visited.add(folder.id)) return
        tree += FolderTreeEntry(folder, depth)
        if (folder.id in expandedFolderIds) {
            sorted(childrenByParent[folder.id].orEmpty())
                .forEach { addBranch(it, depth + 1) }
        }
    }
    sorted(childrenByParent[null].orEmpty()).forEach { addBranch(it, 0) }
    val folderIds = folders.mapTo(mutableSetOf(), LibraryFolder::id)
    sorted(
        folders.filter { folder ->
            folder.id !in visited &&
                folder.parentId != HOME_FOLDER_ID &&
                folder.parentId !in folderIds
        }
    ).forEach { addBranch(it, 0) }

    return FolderSidebarData(tree, videoCounts)
}

internal fun expandedFolderPathIds(
    folders: List<LibraryFolder>,
    selectedFolderId: String
): Set<String> {
    val byId = folders.associateBy(LibraryFolder::id)
    val result = linkedSetOf<String>()
    var current = byId[selectedFolderId]
    while (current != null && result.add(current.id)) {
        current = current.parentId?.let(byId::get)
    }
    return result
}

internal fun calculateFolderVideoCounts(
    folders: List<LibraryFolder>,
    videos: List<VideoItem>
): Map<String, Int> {
    val directCounts = videos.groupingBy(VideoItem::folderId).eachCount()
    val childrenByParent = folders.groupBy(LibraryFolder::parentId)
    val cached = mutableMapOf<String, Int>()
    val visiting = mutableSetOf<String>()

    fun count(folderId: String): Int {
        cached[folderId]?.let { return it }
        if (!visiting.add(folderId)) return directCounts[folderId] ?: 0
        val total = (directCounts[folderId] ?: 0) +
            childrenByParent[folderId].orEmpty().sumOf { count(it.id) }
        visiting.remove(folderId)
        cached[folderId] = total
        return total
    }

    folders.forEach { count(it.id) }
    return cached + (HOME_FOLDER_ID to videos.size)
}

private fun List<VideoItem>.withCachedDimensions(
    statuses: Map<String, OfflineCacheStatus>
): List<VideoItem> {
    var changed = false
    val updated = map { video ->
        val status = statuses[video.uri]
        if (
            video.sourceType != VideoSourceType.LOCAL &&
            status?.state == OfflineCacheState.CACHED &&
            status.width > 0 &&
            status.height > 0 &&
            (video.width <= 0 || video.height <= 0)
        ) {
            changed = true
            video.copy(width = status.width, height = status.height)
        } else {
            video
        }
    }
    return if (changed) updated else this
}

internal fun shouldRefreshBaiduVideoMetadata(video: VideoItem): Boolean =
    video.sourceType == VideoSourceType.BAIDU_NETDISK &&
        video.remoteFileId != null &&
        (
            (!video.isAudioItem && video.resolutionTag == null) ||
                video.thumbnailSourceUri.isNullOrBlank()
            )

internal fun shouldRefreshWebDavVideoMetadata(video: VideoItem): Boolean =
    video.sourceType.isWebDav &&
        !video.isAudioItem &&
        (
            video.resolutionTag == null ||
                video.durationMs <= 0 ||
                video.thumbnailSourceUri.isNullOrBlank()
            )

internal fun canMoveFolders(state: SweetVideoUiState): Boolean =
    !state.folderSortLocked

internal fun shouldShowLibraryLoadingSkeleton(state: SweetVideoUiState): Boolean =
    state.isLoading && state.videos.isEmpty() && state.folders.isEmpty()

internal fun selectBaiduMetadataProbeIds(
    fileIds: List<Long>,
    attemptCounts: Map<Long, Int>,
    limit: Int
): List<Long> = fileIds.asSequence()
    .filter { it > 0 }
    .distinct()
    .sortedBy { attemptCounts[it] ?: 0 }
    .take(limit.coerceAtLeast(0))
    .toList()

class SweetVideoViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = VideoRepository(application)
    private val baiduClient = BaiduNetdiskClient(BaiduSessionStore(application))
    private val webDavSessionStore = WebDavSessionStore(application)
    private val webDavClient = WebDavClient()
    private val embeddedOpenListManager = EmbeddedOpenListManager(application)
    private val offlineCacheManager = OfflineCacheManager(
        context = application,
        resolveDownload = ::resolveCloudDownload
    )
    private val settings =
        application.getSharedPreferences("sweet_video_settings", Context.MODE_PRIVATE)
    private val folderReorderMutex = Mutex()
    private val importMutex = Mutex()
    private val baiduMetadataMutex = Mutex()
    private val baiduMetadataProbeSemaphore = Semaphore(3)
    private val baiduMetadataProbeAttempts = mutableMapOf<Long, Int>()
    private val webDavMetadataMutex = Mutex()
    private val webDavMetadataProbeSemaphore = Semaphore(3)
    private val webDavMetadataProbeAttempts = mutableMapOf<String, Int>()
    private var webDavMetadataJob: Job? = null
    private var playRequestJob: Job? = null
    private val _uiState = MutableStateFlow(
        SweetVideoUiState(
            selectedFolderId = settings.getString(
                KEY_LAST_SELECTED_FOLDER,
                HOME_FOLDER_ID
            ) ?: HOME_FOLDER_ID,
            displayMode = if (settings.getBoolean("list_mode", false)) {
                DisplayMode.LIST
            } else {
                DisplayMode.GRID
            },
            darkTheme = if (settings.contains("dark_theme")) {
                settings.getBoolean("dark_theme", false)
            } else {
                null
            },
            keepScreenOn = settings.getBoolean("keep_screen_on", true),
            gestureControl = settings.getBoolean("gesture_control", true),
            showHomeFolder = settings.getBoolean("show_home_folder", true),
            folderSortMode = runCatching {
                FolderSortMode.valueOf(
                    settings.getString("folder_sort_mode", FolderSortMode.ADDED.name)
                        ?: FolderSortMode.ADDED.name
                )
            }.getOrDefault(FolderSortMode.ADDED),
            folderAscending = settings.getBoolean("folder_sort_ascending", true),
            folderSortLocked = settings.getBoolean(KEY_FOLDER_SORT_LOCKED, false)
        )
    )
    val uiState: StateFlow<SweetVideoUiState> = _uiState.asStateFlow()

    init {
        offlineCacheManager.startMonitoring(viewModelScope)
        viewModelScope.launch {
            offlineCacheManager.statuses.collectLatest { statuses ->
                _uiState.update { state ->
                    state.copy(
                        videos = state.videos.withCachedDimensions(statuses),
                        offlineCacheStatuses = statuses
                    )
                }
            }
        }
        viewModelScope.launch {
            offlineCacheManager.maxConcurrentDownloads.collectLatest { concurrency ->
                _uiState.update { it.copy(cacheConcurrency = concurrency) }
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val preview = repository.loadLibraryPreview()
            val previewFolderId = validSelectedFolderId(
                requested = _uiState.value.selectedFolderId,
                folders = preview.folders,
                showHomeFolder = _uiState.value.showHomeFolder
            )
            settings.edit().putString(KEY_LAST_SELECTED_FOLDER, previewFolderId).apply()
            _uiState.update {
                it.copy(
                    videos = preview.videos.withCloudRuntimeData()
                        .withCachedDimensions(it.offlineCacheStatuses),
                    folders = preview.folders,
                    selectedFolderId = previewFolderId,
                    isLoading = false,
                    notice = null
                )
            }
            // Never make the local library wait for the embedded cloud process.
            // Start it only after the saved folders/videos are already visible.
            val openListStart = async {
                buildList {
                    if (embeddedOpenListManager.isConfigured) {
                        runCatching { embeddedOpenListManager.ensureStarted() }
                            .exceptionOrNull()?.let(::add)
                    }
                    if (embeddedOpenListManager.isQuarkConfigured) {
                        runCatching {
                            embeddedOpenListManager.ensureQuarkStarted()
                            migrateQuarkCacheRouteOnce()
                        }
                            .exceptionOrNull()?.let(::add)
                    }
                }.firstOrNull()
            }
            val library = repository.loadLibrary()
            val previewUris = preview.videos.map(VideoItem::uri)
            val currentUris = _uiState.value.videos.map(VideoItem::uri)
            if (library != preview && currentUris == previewUris) {
                _uiState.update {
                    val selectedFolderId = validSelectedFolderId(
                        requested = it.selectedFolderId,
                        folders = library.folders,
                        showHomeFolder = it.showHomeFolder
                    )
                    settings.edit()
                        .putString(KEY_LAST_SELECTED_FOLDER, selectedFolderId)
                        .apply()
                    it.copy(
                        videos = library.videos.withCloudRuntimeData()
                            .withCachedDimensions(it.offlineCacheStatuses),
                        folders = library.folders,
                        selectedFolderId = selectedFolderId,
                        isLoading = false
                    )
                }
            }
            openListStart.await()?.let { failure ->
                _uiState.update {
                    it.copy(notice = "网盘服务启动失败：${failure.message ?: "未知错误"}")
                }
            }
            refreshMissingBaiduVideoMetadata()
            refreshMissingWebDavVideoMetadata()
        }
    }

    fun addVideos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val target = _uiState.value.selectedFolderId
            performImport(
                importingMessage = "正在后台导入视频，现有播放列表可继续使用",
                operation = { repository.addVideos(uris, target) },
                successMessage = { result ->
                    when {
                        result.importedCount > 0 && result.reassignedCount > 0 ->
                            "已导入 ${result.importedCount} 个视频，移动 ${result.reassignedCount} 个到当前文件夹"
                        result.importedCount > 0 -> "已导入 ${result.importedCount} 个视频"
                        result.reassignedCount > 0 ->
                            "已将 ${result.reassignedCount} 个视频移动到当前文件夹"
                        else -> "所选视频已在播放列表中"
                    }
                }
            )
        }
    }

    private suspend fun performImport(
        importingMessage: String,
        operation: suspend () -> ImportResult,
        successMessage: (ImportResult) -> String,
        prepareVideos: List<VideoItem>.() -> List<VideoItem> = { this },
        afterSuccess: () -> Unit = {}
    ) {
        importMutex.withLock {
            _uiState.update {
                it.copy(isImporting = true, importingMessage = importingMessage)
            }
            runCatching { operation() }
                .onSuccess { result ->
                    _uiState.update {
                        it.copy(
                            videos = result.library.videos.prepareVideos(),
                            folders = result.library.folders,
                            isImporting = false,
                            importingMessage = null,
                            section = HomeSection.LIBRARY,
                            notice = successMessage(result)
                        )
                    }
                    afterSuccess()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            importingMessage = null,
                            notice = "导入失败：${error.message ?: "请稍后重试"}"
                        )
                    }
                }
        }
    }

    fun addBaiduVideos(files: List<BaiduCloudFile>) {
        if (files.isEmpty()) return
        viewModelScope.launch {
            val target = _uiState.value.selectedFolderId
            performImport(
                importingMessage = "正在后台导入百度网盘媒体，现有播放列表可继续使用",
                operation = { repository.addBaiduVideos(files, target) },
                successMessage = { result ->
                    when {
                        result.importedCount > 0 && result.reassignedCount > 0 ->
                            "已从百度网盘添加 ${result.importedCount} 个音视频，移动 ${result.reassignedCount} 个到当前文件夹"
                        result.importedCount > 0 ->
                            "已从百度网盘添加 ${result.importedCount} 个音视频"
                        result.reassignedCount > 0 ->
                            "已将 ${result.reassignedCount} 个网盘音视频移动到当前文件夹"
                        else -> "所选网盘音视频已在播放列表中"
                    }
                },
                afterSuccess = ::refreshMissingBaiduVideoMetadata
            )
        }
    }

    fun addBaiduImport(request: BaiduImportRequest) {
        if (request.files.isEmpty()) return
        viewModelScope.launch {
            val target = _uiState.value.selectedFolderId
            val directoryCount = request.directoryRoots.distinct().size
            performImport(
                importingMessage = "正在后台导入 $directoryCount 个网盘文件夹，现有播放列表可继续使用",
                operation = { repository.addBaiduImport(request, target) },
                successMessage = { result ->
                    when {
                        result.importedCount > 0 && directoryCount > 0 ->
                            "已递归导入 ${result.importedCount} 个网盘音视频，并保留目录结构"
                        result.importedCount > 0 ->
                            "已从百度网盘添加 ${result.importedCount} 个音视频"
                        result.reassignedCount > 0 ->
                            "已更新 ${result.reassignedCount} 个网盘音视频所在文件夹"
                        else -> "所选网盘音视频已在播放列表中"
                    }
                },
                afterSuccess = ::refreshMissingBaiduVideoMetadata
            )
        }
    }

    fun addWebDavImport(request: WebDavImportRequest) {
        if (request.files.isEmpty()) return
        viewModelScope.launch {
            val target = _uiState.value.selectedFolderId
            val source = request.sourceType.cloudLabel
            val directoryCount = request.directoryRoots.distinct().size
            performImport(
                importingMessage = "正在后台导入 $directoryCount 个${source}文件夹，现有播放列表可继续使用",
                operation = { repository.addWebDavImport(request, target) },
                successMessage = { result ->
                    when {
                        result.importedCount > 0 && directoryCount > 0 ->
                            "已递归导入 ${result.importedCount} 个${source}音视频，并保留目录结构"
                        result.importedCount > 0 ->
                            "已从${source}添加 ${result.importedCount} 个音视频"
                        result.reassignedCount > 0 ->
                            "已更新 ${result.reassignedCount} 个${source}音视频所在文件夹"
                        else -> "所选${source}音视频已在播放列表中"
                    }
                },
                prepareVideos = { withCloudRuntimeData() },
                afterSuccess = ::refreshMissingWebDavVideoMetadata
            )
        }
    }

    private fun refreshMissingBaiduVideoMetadata(
        requestedFolderId: String = _uiState.value.selectedFolderId
    ) {
        if (!baiduClient.hasUsableSession) return
        viewModelScope.launch {
            baiduMetadataMutex.withLock {
                val candidates = _uiState.value.videos.filter {
                    shouldRefreshBaiduVideoMetadata(it) &&
                        (
                            requestedFolderId == HOME_FOLDER_ID ||
                                it.folderId == requestedFolderId
                        )
                }
                if (candidates.isEmpty()) return@withLock
                val apiMetadata = runCatching {
                    baiduClient.loadVideoMetadata(
                        candidates.mapNotNull(VideoItem::remoteFileId)
                    )
                }.getOrNull().orEmpty()
                applyBaiduVideoMetadata(apiMetadata)

                val unresolved = _uiState.value.videos
                    .filter { video ->
                        video.uri in candidates.map(VideoItem::uri) &&
                            !video.isAudioItem &&
                            video.resolutionTag == null
                    }
                    .mapNotNull(VideoItem::remoteFileId)
                    .let { fileIds ->
                        selectBaiduMetadataProbeIds(
                            fileIds = fileIds,
                            attemptCounts = baiduMetadataProbeAttempts,
                            limit = MAX_REMOTE_METADATA_PROBES
                        )
                    }
                unresolved.forEach { fileId ->
                    baiduMetadataProbeAttempts[fileId] =
                        (baiduMetadataProbeAttempts[fileId] ?: 0) + 1
                }
                if (unresolved.isEmpty()) return@withLock
                val probedMetadata = coroutineScope {
                    unresolved.map { fileId ->
                        async {
                            baiduMetadataProbeSemaphore.withPermit {
                                withTimeoutOrNull(REMOTE_METADATA_TIMEOUT_MS) {
                                    runCatching {
                                        baiduClient.probeVideoMetadata(
                                            fileId = fileId,
                                            providedUrl = apiMetadata[fileId]?.probeUrl
                                        )
                                    }.getOrNull()
                                }
                            }
                        }
                    }.awaitAll().filterNotNull().associateBy(BaiduVideoMetadata::fsId)
                }
                applyBaiduVideoMetadata(probedMetadata)
            }
        }
    }

    private suspend fun applyBaiduVideoMetadata(
        metadata: Map<Long, BaiduVideoMetadata>
    ) {
        if (metadata.isEmpty()) return
        repository.updateBaiduVideoMetadata(metadata)
        _uiState.update { state ->
            state.copy(
                videos = state.videos.map { video ->
                    val fileId = video.remoteFileId
                    val value = fileId?.let(metadata::get) ?: return@map video
                    video.copy(
                        durationMs = maxOf(video.durationMs, value.durationMs),
                        width = value.width.takeIf { it > 0 } ?: video.width,
                        height = value.height.takeIf { it > 0 } ?: video.height,
                        thumbnailUrl = value.thumbnailUrl ?: video.thumbnailUrl,
                        thumbnailSourceUri = value.probeUrl ?: video.thumbnailSourceUri,
                        resolutionHint = value.resolutionHint ?: video.resolutionHint
                    )
                }
            )
        }
    }

    private fun refreshMissingWebDavVideoMetadata(
        requestedFolderId: String = _uiState.value.selectedFolderId
    ) {
        webDavMetadataJob?.cancel()
        webDavMetadataJob = viewModelScope.launch {
            webDavMetadataMutex.withLock {
                while (true) {
                    val candidates = _uiState.value.videos
                        .filter {
                            shouldRefreshWebDavVideoMetadata(it) &&
                                (requestedFolderId == HOME_FOLDER_ID ||
                                    it.folderId == requestedFolderId) &&
                                (webDavMetadataProbeAttempts[it.uri] ?: 0) <
                                MAX_WEBDAV_METADATA_ATTEMPTS
                        }
                        .sortedBy { webDavMetadataProbeAttempts[it.uri] ?: 0 }
                        .take(WEBDAV_METADATA_BATCH_SIZE)
                    if (candidates.isEmpty()) break
                    candidates.forEach { video ->
                        webDavMetadataProbeAttempts[video.uri] =
                            (webDavMetadataProbeAttempts[video.uri] ?: 0) + 1
                    }
                    val metadata = coroutineScope {
                        candidates.map { video ->
                            async {
                                webDavMetadataProbeSemaphore.withPermit {
                                    withTimeoutOrNull(REMOTE_METADATA_TIMEOUT_MS) {
                                        val path = video.remotePath
                                            ?: return@withTimeoutOrNull null
                                        val embedded = EmbeddedOpenListManager.isEmbeddedAccountId(
                                            video.remoteAccountId
                                        )
                                        val resolved = if (embedded) {
                                            runCatching {
                                                embeddedOpenListManager.resolveMediaLocation(
                                                    requireNotNull(video.remoteAccountId),
                                                    path
                                                )
                                            }.getOrNull()
                                        } else {
                                            val account = webDavSessionStore.find(
                                                video.remoteAccountId
                                            ) ?: return@withTimeoutOrNull null
                                            val location = runCatching {
                                                webDavClient.resolveDownloadLocation(account, path)
                                            }.getOrElse {
                                                WebDavDownloadLocation(
                                                    url = webDavClient.playbackUrl(account, path),
                                                    requestHeaders = account.requestHeaders,
                                                    isDirect = false
                                                )
                                            }
                                            cn.yebing.sweetvideo.android.cloud.aliyun
                                                .EmbeddedMediaLocation(account, location)
                                        } ?: return@withTimeoutOrNull null
                                        // Publish the fresh direct link and provider thumbnail as
                                        // soon as they arrive. Container probing can take several
                                        // more seconds and should not keep the card black meanwhile.
                                        _uiState.update { state ->
                                            state.copy(
                                                videos = state.videos.map { current ->
                                                    if (current.uri != video.uri) current else {
                                                        current.copy(
                                                            playbackUri = resolved.location.url,
                                                            requestHeaders =
                                                                resolved.location.requestHeaders,
                                                            thumbnailSourceUri =
                                                                resolved.location.url,
                                                            thumbnailUrl = resolved.thumbnailUrl
                                                                ?: current.thumbnailUrl
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                        runCatching {
                                            webDavClient.probeVideoMetadata(
                                                resolved.account,
                                                WebDavCloudFile(
                                                    accountId = resolved.account.id,
                                                    path = path,
                                                    name = video.title,
                                                    isDirectory = false,
                                                    sizeBytes = video.sizeBytes,
                                                    contentType = "video/*"
                                                ),
                                                resolved.location,
                                                resolved.thumbnailUrl
                                            )
                                        }.getOrNull()
                                    }
                                }
                            }
                        }.awaitAll().filterNotNull().associateBy(WebDavVideoMetadata::videoUri)
                    }
                    if (metadata.isNotEmpty()) {
                        repository.updateWebDavVideoMetadata(metadata)
                        _uiState.update { state ->
                            state.copy(
                                videos = state.videos.map { video ->
                                    val value = metadata[video.uri] ?: return@map video
                                    video.copy(
                                        durationMs = maxOf(video.durationMs, value.durationMs),
                                        width = value.width.takeIf { it > 0 } ?: video.width,
                                        height = value.height.takeIf { it > 0 } ?: video.height,
                                        playbackUri = value.playbackUrl ?: video.playbackUri,
                                        thumbnailSourceUri = value.playbackUrl
                                            ?: video.thumbnailSourceUri,
                                        thumbnailUrl = value.thumbnailUrl
                                            ?: video.thumbnailUrl,
                                        requestHeaders = if (value.playbackUrl != null) {
                                            value.requestHeaders
                                        } else {
                                            video.requestHeaders
                                        }
                                    )
                                }
                            )
                        }
                    }
                    delay(WEBDAV_METADATA_BATCH_PAUSE_MS)
                }
            }
        }
    }

    fun addFolder(uri: Uri) {
        viewModelScope.launch {
            val parentId = _uiState.value.selectedFolderId
            performImport(
                importingMessage = "正在后台扫描文件夹，现有播放列表可继续使用",
                operation = { repository.addFolder(uri, parentId) },
                successMessage = { result ->
                    val found = result.importedCount + result.reassignedCount
                    buildString {
                        if (found > 0) {
                            append("已导入整文件夹，共发现 $found 个视频")
                        } else {
                            append("文件夹已添加，但没有发现支持的视频")
                        }
                        if (result.failedDirectoryCount > 0) {
                            append("；${result.failedDirectoryCount} 个子目录无法读取")
                        }
                    }
                }
            )
        }
    }

    fun createFolder(name: String, parentId: String?) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            _uiState.update { it.copy(notice = "请输入文件夹名称") }
            return
        }
        viewModelScope.launch {
            val previousState = _uiState.value
            val safeParentId = when {
                parentId == null -> null
                parentId == HOME_FOLDER_ID -> HOME_FOLDER_ID
                previousState.folders.any { it.id == parentId } -> parentId
                else -> null
            }
            val existing = previousState.folders.firstOrNull {
                it.parentId == safeParentId && it.name.equals(cleanName, ignoreCase = true)
            }
            if (existing != null) {
                _uiState.update {
                    it.copy(
                        selectedFolderId = existing.id,
                        section = HomeSection.LIBRARY,
                        notice = "同名文件夹已存在，已为你打开"
                    )
                }
                return@launch
            }
            val nextSortOrder = previousState.folders
                .filter {
                    it.parentId?.takeUnless { id -> id == HOME_FOLDER_ID } ==
                        safeParentId?.takeUnless { id -> id == HOME_FOLDER_ID }
                }
                .maxOfOrNull(LibraryFolder::sortOrder)
                ?.plus(1)
                ?: 0
            val optimisticFolder = LibraryFolder(
                id = UUID.randomUUID().toString(),
                name = cleanName,
                parentId = safeParentId,
                sortOrder = nextSortOrder
            )
            _uiState.update {
                it.copy(
                    folders = it.folders + optimisticFolder,
                    selectedFolderId = optimisticFolder.id,
                    section = HomeSection.LIBRARY,
                    notice = "正在创建“${optimisticFolder.name}”…"
                )
            }
            folderReorderMutex.withLock {
                runCatching {
                    repository.createFolder(
                        name = cleanName,
                        parentId = safeParentId,
                        requestedFolderId = optimisticFolder.id
                    )
                }.onSuccess { result ->
                    _uiState.update {
                        it.copy(
                            folders = result.folders,
                            selectedFolderId = result.folder.id,
                            notice = if (result.created) {
                                "文件夹“${result.folder.name}”已创建"
                            } else {
                                "同名文件夹已存在，已为你打开"
                            }
                        )
                    }
                }.onFailure {
                    _uiState.update { current ->
                        current.copy(
                            folders = current.folders.filterNot {
                                it.id == optimisticFolder.id
                            },
                            selectedFolderId = if (
                                current.selectedFolderId == optimisticFolder.id
                            ) {
                                previousState.selectedFolderId
                            } else {
                                current.selectedFolderId
                            },
                            notice = "文件夹创建失败，请重试"
                        )
                    }
                }
            }
        }
    }

    fun renameFolder(folderId: String, name: String) {
        val cleanName = name.trim()
        val before = _uiState.value
        val current = before.folders.firstOrNull { it.id == folderId }
        if (
            current == null || cleanName.isBlank() ||
            before.folders.any {
                it.id != folderId && it.parentId == current.parentId &&
                    it.name.equals(cleanName, ignoreCase = true)
            }
        ) {
            _uiState.update {
                it.copy(notice = "重命名失败：同级目录可能存在同名文件夹")
            }
            return
        }
        _uiState.update { state ->
            state.copy(
                folders = state.folders.map { folder ->
                    if (folder.id == folderId) folder.copy(name = cleanName) else folder
                },
                videos = state.videos.map { video ->
                    if (video.folderId == folderId) video.copy(folder = cleanName) else video
                },
                notice = "文件夹已重命名"
            )
        }
        viewModelScope.launch {
            folderReorderMutex.withLock {
                runCatching { repository.renameFolder(folderId, cleanName) }
                    .onSuccess { (folders, success) ->
                        if (success) {
                            _uiState.update { it.copy(folders = folders) }
                        } else {
                            rollbackFolderRename(folderId, current.name)
                        }
                    }
                    .onFailure { rollbackFolderRename(folderId, current.name) }
            }
        }
    }

    fun moveFolder(folderId: String, parentId: String?) {
        val before = _uiState.value
        if (!canMoveFolders(before)) {
            showFolderSortLockedNotice()
            return
        }
        val current = before.folders.firstOrNull { it.id == folderId } ?: return
        val safeParentId = when {
            parentId == null -> null
            parentId == HOME_FOLDER_ID -> HOME_FOLDER_ID
            before.folders.any { it.id == parentId } -> parentId
            else -> null
        }
        if (
            safeParentId == folderId ||
            (safeParentId != null && before.isFolderDescendant(folderId, safeParentId)) ||
            before.folders.any {
                it.id != folderId && it.parentId == safeParentId &&
                    it.name.equals(current.name, ignoreCase = true)
            }
        ) {
            _uiState.update { it.copy(notice = "无法移动到该位置") }
            return
        }
        val nextSortOrder = before.folders
            .filter { it.id != folderId && sameFolderLevel(it.parentId, safeParentId) }
            .maxOfOrNull(LibraryFolder::sortOrder)
            ?.plus(1)
            ?: 0
        _uiState.update { state ->
            state.copy(
                folders = state.folders.map { folder ->
                    if (folder.id == folderId) {
                        folder.copy(parentId = safeParentId, sortOrder = nextSortOrder)
                    } else {
                        folder
                    }
                },
                notice = "文件夹已移动"
            )
        }
        viewModelScope.launch {
            folderReorderMutex.withLock {
                runCatching { repository.moveFolder(folderId, safeParentId) }
                    .onSuccess { (folders, success) ->
                        _uiState.update {
                            if (success) it.copy(folders = folders) else it.copy(
                                folders = before.folders,
                                notice = "无法移动到该位置"
                            )
                        }
                    }
                    .onFailure {
                        _uiState.update {
                            it.copy(
                                folders = before.folders,
                                notice = "文件夹移动保存失败，请重试"
                            )
                        }
                    }
            }
        }
    }

    private fun rollbackFolderRename(folderId: String, oldName: String) {
        _uiState.update { state ->
            state.copy(
                folders = state.folders.map { folder ->
                    if (folder.id == folderId) folder.copy(name = oldName) else folder
                },
                videos = state.videos.map { video ->
                    if (video.folderId == folderId) video.copy(folder = oldName) else video
                },
                notice = "文件夹重命名保存失败，请重试"
            )
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            val library = repository.deleteFolder(folderId)
            _uiState.update { state ->
                val selectedFolderId = if (
                    state.selectedFolderId == folderId ||
                    library.folders.none { folder -> folder.id == state.selectedFolderId }
                ) {
                    validSelectedFolderId(
                        requested = HOME_FOLDER_ID,
                        folders = library.folders,
                        showHomeFolder = state.showHomeFolder
                    )
                } else {
                    state.selectedFolderId
                }
                settings.edit().putString(KEY_LAST_SELECTED_FOLDER, selectedFolderId).apply()
                state.copy(
                    videos = library.videos,
                    folders = library.folders,
                    selectedFolderId = selectedFolderId,
                    multiSelectMode = false,
                    selectedVideoUris = emptySet(),
                    notice = "文件夹已删除，设备中的源文件未删除"
                )
            }
        }
    }

    fun renameVideo(uri: String, title: String) {
        viewModelScope.launch {
            val (library, success) = repository.renameVideo(uri, title)
            _uiState.update {
                it.copy(
                    videos = library.videos,
                    folders = library.folders,
                    notice = if (success) "视频已重命名" else "重命名失败"
                )
            }
        }
    }

    fun moveVideos(uris: Collection<String>, folderId: String) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val library = repository.moveVideos(uris, folderId)
            _uiState.update {
                it.copy(
                    videos = library.videos,
                    folders = library.folders,
                    multiSelectMode = false,
                    selectedVideoUris = emptySet(),
                    notice = "已移动 ${uris.size} 个视频"
                )
            }
        }
    }

    fun setSubtitle(videoUri: String, subtitleUri: Uri?) {
        viewModelScope.launch {
            val library = repository.setSubtitle(videoUri, subtitleUri?.toString())
            _uiState.update {
                it.copy(
                    videos = library.videos,
                    folders = library.folders,
                    notice = if (subtitleUri == null) "外挂字幕已移除" else "外挂字幕已绑定"
                )
            }
        }
    }

    fun removeVideo(uri: String) {
        viewModelScope.launch {
            offlineCacheManager.removeCached(uri)
            val library = repository.remove(uri)
            _uiState.update {
                it.copy(
                    videos = library.videos,
                    folders = library.folders,
                    notice = "已从播放列表移除，设备源文件未删除"
                )
            }
        }
    }

    fun removeSelectedVideos() {
        val selected = _uiState.value.selectedVideoUris
        if (selected.isEmpty()) return
        viewModelScope.launch {
            selected.forEach { offlineCacheManager.removeCached(it) }
            val library = repository.removeMany(selected)
            _uiState.update {
                it.copy(
                    videos = library.videos,
                    folders = library.folders,
                    multiSelectMode = false,
                    selectedVideoUris = emptySet(),
                    notice = "已从播放列表移除 ${selected.size} 个视频"
                )
            }
        }
    }

    fun deleteSourceVideo(uri: String) {
        viewModelScope.launch {
            val (library, success) = repository.deleteSource(uri)
            _uiState.update {
                it.copy(
                    videos = library.videos,
                    folders = library.folders,
                    notice = if (success) "设备源文件已删除" else "系统未授予删除权限，请在文件管理器中删除"
                )
            }
        }
    }

    fun startMultiSelect(uri: String) = _uiState.update {
        it.copy(multiSelectMode = true, selectedVideoUris = setOf(uri))
    }

    fun toggleVideoSelection(uri: String) = _uiState.update {
        val selected = it.selectedVideoUris.toMutableSet()
        if (!selected.add(uri)) selected.remove(uri)
        it.copy(selectedVideoUris = selected)
    }

    fun selectAllVisibleVideos() = _uiState.update {
        it.copy(
            multiSelectMode = true,
            selectedVideoUris = it.visibleVideos.mapTo(mutableSetOf()) { video -> video.uri }
        )
    }

    fun clearMultiSelect() = _uiState.update {
        it.copy(multiSelectMode = false, selectedVideoUris = emptySet())
    }

    fun cacheVideo(uri: String) {
        cacheVideos(listOf(uri), clearSelection = false)
    }

    fun cacheSelectedVideos() {
        val selected = _uiState.value.selectedVideoUris
        if (selected.isEmpty()) return
        cacheVideos(selected, clearSelection = true)
    }

    private fun cacheVideos(uris: Collection<String>, clearSelection: Boolean) {
        val videos = _uiState.value.videos.filter {
            it.uri in uris && it.sourceType != VideoSourceType.LOCAL
        }
        if (videos.isEmpty()) {
            _uiState.update { it.copy(notice = "所选项目中没有可缓存的网盘音视频") }
            return
        }
        viewModelScope.launch {
            if (clearSelection) {
                _uiState.update {
                    it.copy(multiSelectMode = false, selectedVideoUris = emptySet())
                }
            }
            var queued = 0
            var skipped = 0
            var failed = 0
            videos.forEach { video ->
                runCatching { offlineCacheManager.enqueue(video) }.onSuccess { added ->
                    if (added) queued++ else skipped++
                }.onFailure { failed++ }
            }
            val message = buildString {
                if (queued > 0) append("已加入 $queued 个离线缓存任务")
                if (skipped > 0) {
                    if (isNotEmpty()) append("；")
                    append("$skipped 个已缓存或正在缓存")
                }
                if (failed > 0) {
                    if (isNotEmpty()) append("；")
                    append("$failed 个添加失败，请检查网盘授权")
                }
            }.ifBlank { "没有新增缓存任务" }
            _uiState.update { it.copy(notice = message) }
        }
    }

    fun cancelOfflineCache(uri: String) {
        viewModelScope.launch {
            offlineCacheManager.cancel(uri)
            _uiState.update { it.copy(notice = "已取消离线缓存") }
        }
    }

    fun cancelOfflineCaches(uris: Collection<String>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val cancelled = offlineCacheManager.cancelAll(uris)
            _uiState.update {
                it.copy(
                    notice = if (cancelled > 0) {
                        "已取消 $cancelled 个缓存任务"
                    } else {
                        "所选缓存任务已结束"
                    }
                )
            }
        }
    }

    fun setCacheConcurrency(value: Int) {
        viewModelScope.launch {
            runCatching { offlineCacheManager.setMaxConcurrentDownloads(value) }
                .onSuccess {
                    _uiState.update { it.copy(notice = "缓存并发数已设为 $value") }
                }
                .onFailure {
                    _uiState.update { it.copy(notice = "无法更新缓存并发数") }
                }
        }
    }

    fun removeOfflineCache(uri: String) {
        viewModelScope.launch {
            offlineCacheManager.removeCached(uri)
            _uiState.update { it.copy(notice = "本地缓存已删除，仍可联网播放") }
        }
    }

    fun removeOfflineCaches(uris: Collection<String>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val removed = offlineCacheManager.removeCachedFiles(uris)
            _uiState.update {
                it.copy(notice = "已删除 $removed 个本地缓存，播放列表未受影响")
            }
        }
    }

    fun moveOfflineCaches(uris: Collection<String>, destinationTreeUri: Uri) {
        if (uris.isEmpty()) return
        val titles = _uiState.value.videos
            .filter { it.uri in uris }
            .associate { it.uri to it.title }
        viewModelScope.launch {
            val result = offlineCacheManager.moveCachedFiles(
                videoUris = uris,
                destinationTreeUri = destinationTreeUri,
                titles = titles
            )
            val message = when {
                result.movedCount > 0 && result.failedCount == 0 ->
                    "已移动 ${result.movedCount} 个缓存文件，离线播放路径已更新"
                result.movedCount > 0 ->
                    "已移动 ${result.movedCount} 个，${result.failedCount} 个移动失败"
                else -> "缓存文件移动失败，请检查目标目录写入权限"
            }
            _uiState.update { it.copy(notice = message) }
        }
    }

    fun updateSearch(value: String) = _uiState.update { it.copy(search = value) }

    fun selectFolder(folderId: String) {
        settings.edit().putString(KEY_LAST_SELECTED_FOLDER, folderId).apply()
        _uiState.update {
            it.copy(
                selectedFolderId = folderId,
                section = HomeSection.LIBRARY,
                multiSelectMode = false,
                selectedVideoUris = emptySet()
            )
        }
        refreshMissingBaiduVideoMetadata(folderId)
        refreshMissingWebDavVideoMetadata(folderId)
    }

    fun selectSection(section: HomeSection) = _uiState.update {
        it.copy(
            section = section,
            currentVideo = null,
            multiSelectMode = false,
            selectedVideoUris = emptySet()
        )
    }

    fun clearNotice() = _uiState.update { it.copy(notice = null) }

    fun setDisplayMode(mode: DisplayMode) {
        settings.edit().putBoolean("list_mode", mode == DisplayMode.LIST).apply()
        _uiState.update { it.copy(displayMode = mode) }
    }

    fun setSort(mode: SortMode) {
        _uiState.update {
            if (it.sortMode == mode) it.copy(ascending = !it.ascending)
            else it.copy(sortMode = mode, ascending = mode != SortMode.RECENT)
        }
    }

    fun setFolderSort(mode: FolderSortMode) {
        _uiState.update { state ->
            if (state.folderSortLocked) {
                return@update state.copy(notice = "文件夹排序已锁定，请先解锁")
            }
            val ascending = if (state.folderSortMode == mode) state.folderAscending else true
            settings.edit()
                .putString("folder_sort_mode", mode.name)
                .putBoolean("folder_sort_ascending", ascending)
                .apply()
            state.copy(folderSortMode = mode, folderAscending = ascending)
        }
    }

    fun toggleFolderSortDirection() {
        _uiState.update { state ->
            if (state.folderSortLocked) {
                return@update state.copy(notice = "文件夹排序已锁定，请先解锁")
            }
            val ascending = !state.folderAscending
            settings.edit().putBoolean("folder_sort_ascending", ascending).apply()
            state.copy(folderAscending = ascending)
        }
    }

    fun setFolderSortLocked(locked: Boolean) {
        settings.edit().putBoolean(KEY_FOLDER_SORT_LOCKED, locked).apply()
        _uiState.update {
            it.copy(
                folderSortLocked = locked,
                notice = if (locked) "文件夹排序已锁定" else "文件夹排序已解锁"
            )
        }
    }

    fun showFolderSortLockedNotice() {
        _uiState.update {
            it.copy(notice = "文件夹排序已锁定，请解除排序锁定后再移动")
        }
    }

    fun reorderFolder(folderId: String, direction: Int) {
        if (direction == 0) return
        viewModelScope.launch {
            folderReorderMutex.withLock {
                val state = _uiState.value
                if (!canMoveFolders(state)) {
                    showFolderSortLockedNotice()
                    return@withLock
                }
                val current = state.folders.firstOrNull { it.id == folderId }
                    ?: return@withLock
                fun normalizedParent(value: String?): String? =
                    value?.takeUnless { it == HOME_FOLDER_ID }
                val siblings = state.folders
                    .filter {
                        normalizedParent(it.parentId) == normalizedParent(current.parentId)
                    }
                    .sortedWith(
                        compareBy<LibraryFolder> { it.sortOrder }.thenBy { it.createdAt }
                    )
                val currentIndex = siblings.indexOfFirst { it.id == folderId }
                if (currentIndex < 0) return@withLock
                val targetIndex = (currentIndex + direction).coerceIn(siblings.indices)
                if (targetIndex == currentIndex) return@withLock
                settings.edit()
                    .putString("folder_sort_mode", FolderSortMode.ADDED.name)
                    .putBoolean("folder_sort_ascending", true)
                    .apply()
                val optimisticSiblings = siblings.toMutableList().apply {
                    add(targetIndex, removeAt(currentIndex))
                }
                val optimisticOrder = optimisticSiblings
                    .mapIndexed { index, folder -> folder.id to index.toLong() }
                    .toMap()
                val optimisticFolders = state.folders.map { folder ->
                    optimisticOrder[folder.id]?.let { order -> folder.copy(sortOrder = order) }
                        ?: folder
                }
                _uiState.update {
                    it.copy(
                        folders = optimisticFolders,
                        folderSortMode = FolderSortMode.ADDED,
                        folderAscending = true
                    )
                }
                runCatching { repository.reorderFolder(folderId, targetIndex) }
                    .onSuccess { persistedFolders ->
                        _uiState.update { it.copy(folders = persistedFolders) }
                    }
                    .onFailure {
                        _uiState.update {
                            it.copy(
                                folders = state.folders,
                                notice = "文件夹顺序保存失败，请重试"
                            )
                        }
                    }
            }
        }
    }

    fun setDarkTheme(dark: Boolean?) {
        if (dark == null) settings.edit().remove("dark_theme").apply()
        else settings.edit().putBoolean("dark_theme", dark).apply()
        _uiState.update { it.copy(darkTheme = dark) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        settings.edit().putBoolean("keep_screen_on", enabled).apply()
        _uiState.update { it.copy(keepScreenOn = enabled) }
    }

    fun setGestureControl(enabled: Boolean) {
        settings.edit().putBoolean("gesture_control", enabled).apply()
        _uiState.update { it.copy(gestureControl = enabled) }
    }

    fun setShowHomeFolder(enabled: Boolean) {
        settings.edit().putBoolean("show_home_folder", enabled).apply()
        _uiState.update { state ->
            val fallbackFolderId = state.folders
                .firstOrNull { it.parentId == null || it.parentId == HOME_FOLDER_ID }
                ?.id
                ?: state.folders.firstOrNull()?.id
                ?: HOME_FOLDER_ID
            val updated = state.copy(
                showHomeFolder = enabled,
                selectedFolderId = if (!enabled && state.selectedFolderId == HOME_FOLDER_ID) {
                    fallbackFolderId
                } else {
                    state.selectedFolderId
                }
            )
            settings.edit()
                .putString(KEY_LAST_SELECTED_FOLDER, updated.selectedFolderId)
                .apply()
            updated
        }
    }

    private fun validSelectedFolderId(
        requested: String,
        folders: List<LibraryFolder>,
        showHomeFolder: Boolean
    ): String {
        if (requested == HOME_FOLDER_ID && showHomeFolder) return HOME_FOLDER_ID
        if (folders.any { it.id == requested }) return requested
        return folders
            .firstOrNull { it.parentId == null || it.parentId == HOME_FOLDER_ID }
            ?.id
            ?: folders.firstOrNull()?.id
            ?: HOME_FOLDER_ID
    }

    fun play(video: VideoItem) {
        playRequestJob?.cancel()
        if (video.sourceType == VideoSourceType.LOCAL) {
            _uiState.update {
                it.copy(
                    currentVideo = video,
                    openingVideoUri = null,
                    openingMessage = null
                )
            }
            return
        }
        offlineCacheManager.cachedPlaybackUri(video.uri)?.let { localUri ->
            _uiState.update {
                it.copy(
                    currentVideo = video.copy(playbackUri = localUri),
                    openingVideoUri = null,
                    openingMessage = null,
                    notice = null
                )
            }
            return
        }
        if (video.sourceType.isWebDav) {
            val source = video.sourceType.cloudLabel
            playRequestJob = viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        openingVideoUri = video.uri,
                        openingMessage = "正在连接${source}并准备播放…",
                        notice = null
                    )
                }
                runCatching {
                    if (EmbeddedOpenListManager.isEmbeddedAccountId(video.remoteAccountId)) {
                        embeddedOpenListManager.resolveMediaLocation(
                            requireNotNull(video.remoteAccountId),
                            requireNotNull(video.remotePath) {
                                "${source}文件路径已失效，请重新添加"
                            },
                            forceRefresh = video.playbackRequestId > 0
                        )
                    } else {
                        val account = webDavSessionStore.find(video.remoteAccountId)
                            ?: error("${source}连接信息已失效")
                        val path = requireNotNull(video.remotePath) {
                            "${source}文件路径已失效，请重新添加"
                        }
                        cn.yebing.sweetvideo.android.cloud.aliyun.EmbeddedMediaLocation(
                            account = account,
                            location = WebDavDownloadLocation(
                                url = webDavClient.playbackUrl(account, path),
                                requestHeaders = account.requestHeaders,
                                isDirect = false
                            )
                        )
                    }
                }.onSuccess { resolved ->
                    _uiState.update {
                        it.copy(
                            currentVideo = video.copy(
                                playbackUri = resolved.location.url,
                                requestHeaders = resolved.location.requestHeaders
                            ),
                            openingVideoUri = null,
                            openingMessage = null,
                            notice = null
                        )
                    }
                }.onFailure { error ->
                    _uiState.update {
                        it.copy(
                            openingVideoUri = null,
                            openingMessage = null,
                            notice = error.message ?: "${source}暂时无法播放"
                        )
                    }
                }
            }
            return
        }
        val fileId = video.remoteFileId
        if (fileId == null) {
            _uiState.update { it.copy(notice = "这个百度网盘音视频缺少文件标识，请重新添加") }
            return
        }
        playRequestJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    openingVideoUri = video.uri,
                    openingMessage = "正在连接百度网盘并准备播放…",
                    notice = null
                )
            }
            runCatching { baiduClient.resolvePlaybackUrl(fileId) }
                .onSuccess { playbackUri ->
                    _uiState.update {
                        it.copy(
                            currentVideo = video.copy(playbackUri = playbackUri),
                            openingVideoUri = null,
                            openingMessage = null,
                            notice = null
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            openingVideoUri = null,
                            openingMessage = null,
                            notice = error.message ?: "百度网盘音视频暂时无法播放"
                        )
                    }
                }
        }
    }

    fun retryCloudPlayback(video: VideoItem, positionMs: Long) {
        play(
            video.copy(
                positionMs = positionMs,
                playbackUri = null,
                playbackRequestId = video.playbackRequestId + 1
            )
        )
    }

    private fun List<VideoItem>.withCloudRuntimeData(): List<VideoItem> {
        if (none { it.sourceType.isWebDav }) return this
        val accountsById = webDavSessionStore.accounts().associateBy { it.id }
        return map { video ->
            if (!video.sourceType.isWebDav) return@map video
            // Embedded providers use short-lived HTTPS URLs. Resolve them only
            // when a card needs metadata or the user starts playback instead
            // of waking the loopback service for every library row.
            if (EmbeddedOpenListManager.isEmbeddedAccountId(video.remoteAccountId)) {
                return@map video.copy(
                    playbackUri = null,
                    requestHeaders = emptyMap(),
                    thumbnailSourceUri = null
                )
            }
            val account = accountsById[video.remoteAccountId] ?: return@map video
            val path = video.remotePath ?: return@map video
            video.copy(
                playbackUri = webDavClient.playbackUrl(account, path),
                requestHeaders = account.requestHeaders
            )
        }
    }

    private suspend fun resolveCloudDownload(
        identity: CloudDownloadIdentity
    ): CloudDownloadLocation = when (identity.sourceType) {
        VideoSourceType.BAIDU_NETDISK -> CloudDownloadLocation(
            url = baiduClient.resolvePlaybackUrl(
                requireNotNull(identity.remoteFileId) { "百度网盘文件标识缺失" }
            ),
            requestHeaders = mapOf("User-Agent" to BaiduNetdiskClient.USER_AGENT),
            sourceLabel = "百度网盘"
        )
        VideoSourceType.ALIYUN_WEBDAV, VideoSourceType.QUARK_TV -> {
            val source = identity.sourceType.cloudLabel
            val embedded = EmbeddedOpenListManager.isEmbeddedAccountId(
                identity.remoteAccountId
            )
            val path = identity.remotePath ?: error("${source}文件路径缺失")
            if (embedded) {
                val location = embeddedOpenListManager.resolveMediaLocation(
                    requireNotNull(identity.remoteAccountId),
                    path,
                    forceRefresh = identity.sourceType == VideoSourceType.QUARK_TV
                ).location
                CloudDownloadLocation(
                    url = location.url,
                    requestHeaders = location.requestHeaders.withDefaultUserAgent(),
                    sourceLabel = source
                )
            } else {
                val account = webDavSessionStore.find(identity.remoteAccountId)
                    ?: error("${source}连接信息已失效")
                CloudDownloadLocation(
                    url = webDavClient.playbackUrl(account, path),
                    requestHeaders = account.requestHeaders +
                        ("User-Agent" to WebDavClient.USER_AGENT),
                    sourceLabel = source
                )
            }
        }
        VideoSourceType.LOCAL -> error("本地文件无需网盘缓存")
    }

    fun onEmbeddedCloudReconnected(sourceType: VideoSourceType) {
        if (!sourceType.isWebDav) return
        val embeddedAccountId = when (sourceType) {
            VideoSourceType.ALIYUN_WEBDAV -> EmbeddedOpenListManager.ACCOUNT_ID
            VideoSourceType.QUARK_TV -> EmbeddedOpenListManager.QUARK_ACCOUNT_ID
            else -> null
        }
        embeddedAccountId?.let(embeddedOpenListManager::invalidateMediaLocations)
        val activeVideo = _uiState.value.currentVideo
            ?.takeIf { it.sourceType == sourceType }
        val affectedUris = _uiState.value.videos
            .filter { it.sourceType == sourceType }
            .mapTo(mutableSetOf(), VideoItem::uri)
        affectedUris.forEach(webDavMetadataProbeAttempts::remove)
        _uiState.update { state ->
            state.copy(
                videos = state.videos.map { video ->
                    if (video.sourceType != sourceType) video else video.copy(
                        playbackUri = null,
                        requestHeaders = emptyMap(),
                        thumbnailSourceUri = null
                    )
                },
                notice = "${sourceType.cloudLabel}已重新连接，正在恢复媒体地址"
            )
        }
        viewModelScope.launch {
            if (sourceType == VideoSourceType.QUARK_TV) migrateQuarkCacheRouteOnce()
            offlineCacheManager.retryFailed(sourceType)
            refreshMissingWebDavVideoMetadata(_uiState.value.selectedFolderId)
            activeVideo?.let {
                play(
                    it.copy(
                        playbackUri = null,
                        playbackRequestId = it.playbackRequestId + 1
                    )
                )
            }
        }
    }

    private suspend fun migrateQuarkCacheRouteOnce() {
        if (settings.getBoolean(KEY_QUARK_STREAMING_CACHE_MIGRATED, false)) return
        offlineCacheManager.restartIncomplete(VideoSourceType.QUARK_TV)
        settings.edit().putBoolean(KEY_QUARK_STREAMING_CACHE_MIGRATED, true).commit()
    }

    private fun Map<String, String>.withDefaultUserAgent(): Map<String, String> =
        if (keys.any { it.equals("User-Agent", ignoreCase = true) }) this
        else this + ("User-Agent" to WebDavClient.USER_AGENT)

    fun closePlayer() {
        playRequestJob?.cancel()
        _uiState.update {
            it.copy(
                currentVideo = null,
                openingVideoUri = null,
                openingMessage = null
            )
        }
    }

    fun saveProgress(uri: String, positionMs: Long, durationMs: Long) {
        updateProgress(uri, positionMs, durationMs, synchronous = false)
    }

    fun flushProgress(uri: String, positionMs: Long, durationMs: Long) {
        updateProgress(uri, positionMs, durationMs, synchronous = true)
    }

    private fun updateProgress(
        uri: String,
        positionMs: Long,
        durationMs: Long,
        synchronous: Boolean
    ) {
        repository.saveProgress(uri, positionMs, durationMs, synchronous)
        val safePosition = when {
            durationMs <= 0 -> positionMs
            positionMs >= durationMs - 8_000 -> 0
            else -> positionMs.coerceAtLeast(0)
        }
        val playedAt = System.currentTimeMillis()
        _uiState.update { state ->
            state.copy(
                videos = state.videos.map { video ->
                    if (video.uri == uri) {
                        video.copy(
                            positionMs = safePosition,
                            durationMs = maxOf(
                                video.durationMs,
                                durationMs.takeIf { it > 1_000 } ?: 0
                            ),
                            lastPlayedAt = playedAt
                        )
                    } else {
                        video
                    }
                }
            )
        }
    }

    private companion object {
        const val KEY_LAST_SELECTED_FOLDER = "last_selected_folder_id"
        const val KEY_QUARK_STREAMING_CACHE_MIGRATED = "quark_streaming_cache_migrated_v1"
        const val KEY_FOLDER_SORT_LOCKED = "folder_sort_locked"
        const val MAX_REMOTE_METADATA_PROBES = 30
        const val REMOTE_METADATA_TIMEOUT_MS = 15_000L
        const val WEBDAV_METADATA_BATCH_SIZE = 24
        const val MAX_WEBDAV_METADATA_ATTEMPTS = 3
        const val WEBDAV_METADATA_BATCH_PAUSE_MS = 80L
    }
}
