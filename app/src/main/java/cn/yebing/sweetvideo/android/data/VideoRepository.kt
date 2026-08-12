package cn.yebing.sweetvideo.android.data

import android.annotation.SuppressLint
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduCloudFile
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduImportRequest
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduVideoMetadata
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavCloudFile
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavImportRequest
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavVideoMetadata
import cn.yebing.sweetvideo.android.model.HOME_FOLDER_ID
import cn.yebing.sweetvideo.android.model.LibraryFolder
import cn.yebing.sweetvideo.android.model.VideoItem
import cn.yebing.sweetvideo.android.model.VideoSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class LibraryData(
    val videos: List<VideoItem>,
    val folders: List<LibraryFolder>
)

data class ImportResult(
    val library: LibraryData,
    val importedCount: Int = 0,
    val reassignedCount: Int = 0,
    val folderCount: Int = 0,
    val failedDirectoryCount: Int = 0
)

data class CreateFolderResult(
    val folders: List<LibraryFolder>,
    val folder: LibraryFolder,
    val created: Boolean
)

class VideoRepository(private val context: Context) {
    private val preferences =
        context.getSharedPreferences("sweet_video_library", Context.MODE_PRIVATE)

    init {
        File(context.filesDir, "folder_covers").deleteRecursively()
    }

    suspend fun loadLibraryPreview(): LibraryData = withContext(Dispatchers.IO) {
        val migrated = readMigratedStorage()
        readSnapshot(migrated) ?: buildFastPreview(migrated)
    }

    suspend fun loadLibrary(): LibraryData = withContext(Dispatchers.IO) {
        val migrated = readMigratedStorage()
        readSnapshot(migrated) ?: loadLibraryInternal(migrated.entries, migrated.folders)
    }

    suspend fun addVideos(
        uris: List<Uri>,
        folderId: String = HOME_FOLDER_ID
    ): ImportResult = withContext(Dispatchers.IO) {
        val migrated = readMigratedStorage()
        val previousLibrary = readSnapshot(migrated) ?: buildFastPreview(migrated)
        val entries = migrated.entries.toMutableList()
        val entryIndexByUri = entries.withIndex()
            .associateTo(mutableMapOf()) { it.value.uri to it.index }
        val targetId = validFolderId(folderId, migrated.folders)
        var imported = 0
        var reassigned = 0

        uris.distinctBy(Uri::toString).forEach { uri ->
            val value = uri.toString()
            val index = entryIndexByUri[value]
            if (index == null) {
                entries += StoredEntry(value, targetId)
                entryIndexByUri[value] = entries.lastIndex
                imported++
            } else if (entries[index].folderId != targetId) {
                entries[index] = entries[index].copy(folderId = targetId)
                reassigned++
            }
        }
        writeEntries(entries)
        ImportResult(
            library = buildImportLibrary(entries, migrated.folders, previousLibrary),
            importedCount = imported,
            reassignedCount = reassigned
        )
    }

    suspend fun addBaiduVideos(
        files: List<BaiduCloudFile>,
        folderId: String = HOME_FOLDER_ID
    ): ImportResult = withContext(Dispatchers.IO) {
        val migrated = readMigratedStorage()
        val previousLibrary = readSnapshot(migrated) ?: buildFastPreview(migrated)
        val entries = migrated.entries.toMutableList()
        val entryIndexByUri = entries.withIndex()
            .associateTo(mutableMapOf()) { it.value.uri to it.index }
        val targetId = validFolderId(folderId, migrated.folders)
        var imported = 0
        var reassigned = 0

        files.filter { !it.isDirectory && it.isPlayableMedia }
            .distinctBy(BaiduCloudFile::fsId)
            .forEach { file ->
                val value = file.stableUri
                val stored = StoredEntry(
                    uri = value,
                    folderId = targetId,
                    sourceType = VideoSourceType.BAIDU_NETDISK.name,
                    remoteFileId = file.fsId,
                    remotePath = file.path,
                    sourceTitle = file.name,
                    sourceDurationMs = file.durationMs,
                    sourceWidth = file.width,
                    sourceHeight = file.height,
                    sourceSizeBytes = file.sizeBytes,
                    thumbnailUrl = file.thumbnailUrl,
                    sourceResolutionHint = file.resolutionHint
                )
                val index = entryIndexByUri[value]
                if (index == null) {
                    entries += stored
                    entryIndexByUri[value] = entries.lastIndex
                    imported++
                } else {
                    val existing = entries[index]
                    if (existing.folderId != targetId) reassigned++
                    entries[index] = stored.copy(
                        customTitle = existing.customTitle,
                        subtitleUri = existing.subtitleUri,
                        sourceDurationMs = stored.sourceDurationMs.takeIf { it > 0 }
                            ?: existing.sourceDurationMs,
                        sourceWidth = stored.sourceWidth.takeIf { it > 0 }
                            ?: existing.sourceWidth,
                        sourceHeight = stored.sourceHeight.takeIf { it > 0 }
                            ?: existing.sourceHeight,
                        thumbnailUrl = stored.thumbnailUrl ?: existing.thumbnailUrl,
                        sourceResolutionHint = stored.sourceResolutionHint
                            ?: existing.sourceResolutionHint
                    )
                }
            }
        writeEntries(entries)
        ImportResult(
            library = buildImportLibrary(entries, migrated.folders, previousLibrary),
            importedCount = imported,
            reassignedCount = reassigned
        )
    }

    suspend fun addBaiduImport(
        request: BaiduImportRequest,
        folderId: String = HOME_FOLDER_ID
    ): ImportResult = withContext(Dispatchers.IO) {
        val migrated = readMigratedStorage()
        val previousLibrary = readSnapshot(migrated) ?: buildFastPreview(migrated)
        val entries = migrated.entries.toMutableList()
        val entryIndexByUri = entries.withIndex()
            .associateTo(mutableMapOf()) { it.value.uri to it.index }
        val folders = migrated.folders.toMutableList()
        val targetId = validFolderId(folderId, folders)
        val requestedRoots = request.directoryRoots
            .map { normalizeRemotePath(it) }
            .filter { it != "/" }
            .distinct()
            .sortedBy(String::length)
        val roots = buildList {
            requestedRoots.forEach { candidate ->
                if (none { candidate == it || candidate.startsWith("$it/") }) {
                    add(candidate)
                }
            }
        }
        var imported = 0
        var reassigned = 0

        fun ensureRemoteFolder(name: String, parentId: String, remotePath: String): String {
            val sourceUri = "baidupan://directory${normalizeRemotePath(remotePath)}"
            folders.firstOrNull { it.sourceUri == sourceUri }?.let { return it.id }
            folders.firstOrNull {
                it.name.equals(name, ignoreCase = true) &&
                    sameFolderLevel(it.parentId, parentId)
            }?.let { return it.id }
            val nextSortOrder = folders
                .filter { sameFolderLevel(it.parentId, parentId) }
                .maxOfOrNull(LibraryFolder::sortOrder)
                ?.plus(1)
                ?: 0
            return LibraryFolder(
                id = newFolderId(),
                name = name,
                parentId = parentId,
                sourceUri = sourceUri,
                sortOrder = nextSortOrder
            ).also(folders::add).id
        }

        fun destinationFolder(file: BaiduCloudFile): String {
            val filePath = normalizeRemotePath(file.path)
            val root = roots.firstOrNull { filePath == it || filePath.startsWith("$it/") }
                ?: return targetId
            val parentPath = filePath.substringBeforeLast('/', root)
            val relativeParent = parentPath.removePrefix(root).trim('/')
            val segments = buildList {
                add(root.substringAfterLast('/'))
                if (relativeParent.isNotBlank()) addAll(relativeParent.split('/'))
            }
            var parentId = targetId
            var remoteCursor = root.substringBeforeLast('/', "")
            segments.forEach { segment ->
                remoteCursor = "$remoteCursor/$segment"
                parentId = ensureRemoteFolder(segment, parentId, remoteCursor)
            }
            return parentId
        }

        request.files
            .filter { !it.isDirectory && it.isPlayableMedia }
            .distinctBy(BaiduCloudFile::fsId)
            .forEach { file ->
                val destinationId = destinationFolder(file)
                val stored = StoredEntry(
                    uri = file.stableUri,
                    folderId = destinationId,
                    sourceType = VideoSourceType.BAIDU_NETDISK.name,
                    remoteFileId = file.fsId,
                    remotePath = file.path,
                    sourceTitle = file.name,
                    sourceDurationMs = file.durationMs,
                    sourceWidth = file.width,
                    sourceHeight = file.height,
                    sourceSizeBytes = file.sizeBytes,
                    thumbnailUrl = file.thumbnailUrl,
                    sourceResolutionHint = file.resolutionHint
                )
                val index = entryIndexByUri[file.stableUri]
                if (index == null) {
                    entries += stored
                    entryIndexByUri[file.stableUri] = entries.lastIndex
                    imported++
                } else {
                    val existing = entries[index]
                    if (existing.folderId != destinationId) reassigned++
                    entries[index] = stored.copy(
                        customTitle = existing.customTitle,
                        subtitleUri = existing.subtitleUri,
                        sourceDurationMs = stored.sourceDurationMs.takeIf { it > 0 }
                            ?: existing.sourceDurationMs,
                        sourceWidth = stored.sourceWidth.takeIf { it > 0 }
                            ?: existing.sourceWidth,
                        sourceHeight = stored.sourceHeight.takeIf { it > 0 }
                            ?: existing.sourceHeight,
                        thumbnailUrl = stored.thumbnailUrl ?: existing.thumbnailUrl,
                        sourceResolutionHint = stored.sourceResolutionHint
                            ?: existing.sourceResolutionHint
                    )
                }
            }
        writeFolders(folders)
        writeEntries(entries)
        ImportResult(
            library = buildImportLibrary(entries, folders, previousLibrary),
            importedCount = imported,
            reassignedCount = reassigned
        )
    }

    suspend fun addWebDavImport(
        request: WebDavImportRequest,
        folderId: String = HOME_FOLDER_ID
    ): ImportResult = withContext(Dispatchers.IO) {
        val migrated = readMigratedStorage()
        val previousLibrary = readSnapshot(migrated) ?: buildFastPreview(migrated)
        val entries = migrated.entries.toMutableList()
        val entryIndexByUri = entries.withIndex()
            .associateTo(mutableMapOf()) { it.value.uri to it.index }
        val folders = migrated.folders.toMutableList()
        val targetId = validFolderId(folderId, folders)
        val requestedRoots = request.directoryRoots
            .map(::normalizeRemotePath)
            .filter { it != "/" }
            .distinct()
            .sortedBy(String::length)
        val roots = buildList {
            requestedRoots.forEach { candidate ->
                if (none { candidate == it || candidate.startsWith("$it/") }) add(candidate)
            }
        }
        var imported = 0
        var reassigned = 0

        fun ensureRemoteFolder(name: String, parentId: String, remotePath: String): String {
            val sourceUri = "webdav://${request.accountId}/directory${normalizeRemotePath(remotePath)}"
            folders.firstOrNull { it.sourceUri == sourceUri }?.let { return it.id }
            folders.firstOrNull {
                it.name.equals(name, ignoreCase = true) &&
                    sameFolderLevel(it.parentId, parentId)
            }?.let { return it.id }
            val nextSortOrder = folders
                .filter { sameFolderLevel(it.parentId, parentId) }
                .maxOfOrNull(LibraryFolder::sortOrder)
                ?.plus(1)
                ?: 0
            return LibraryFolder(
                id = newFolderId(),
                name = name,
                parentId = parentId,
                sourceUri = sourceUri,
                sortOrder = nextSortOrder
            ).also(folders::add).id
        }

        fun destinationFolder(file: WebDavCloudFile): String {
            val filePath = normalizeRemotePath(file.path)
            val root = roots.firstOrNull { filePath == it || filePath.startsWith("$it/") }
                ?: return targetId
            val parentPath = filePath.substringBeforeLast('/', root)
            val relativeParent = parentPath.removePrefix(root).trim('/')
            val segments = buildList {
                add(root.substringAfterLast('/'))
                if (relativeParent.isNotBlank()) addAll(relativeParent.split('/'))
            }
            var parentId = targetId
            var remoteCursor = root.substringBeforeLast('/', "")
            segments.forEach { segment ->
                remoteCursor = "$remoteCursor/$segment"
                parentId = ensureRemoteFolder(segment, parentId, remoteCursor)
            }
            return parentId
        }

        request.files
            .filter { !it.isDirectory && it.isPlayableMedia }
            .distinctBy(WebDavCloudFile::stableUri)
            .forEach { file ->
                val destinationId = destinationFolder(file)
                val stored = StoredEntry(
                    uri = file.stableUri,
                    folderId = destinationId,
                    sourceType = request.sourceType.name,
                    remoteAccountId = request.accountId,
                    remotePath = file.path,
                    sourceTitle = file.name,
                    sourceSizeBytes = file.sizeBytes
                )
                val index = entryIndexByUri[file.stableUri]
                if (index == null) {
                    entries += stored
                    entryIndexByUri[file.stableUri] = entries.lastIndex
                    imported++
                } else {
                    val existing = entries[index]
                    if (existing.folderId != destinationId) reassigned++
                    entries[index] = stored.copy(
                        customTitle = existing.customTitle,
                        subtitleUri = existing.subtitleUri,
                        sourceDurationMs = existing.sourceDurationMs,
                        sourceWidth = existing.sourceWidth,
                        sourceHeight = existing.sourceHeight,
                        thumbnailUrl = existing.thumbnailUrl,
                        sourceResolutionHint = existing.sourceResolutionHint
                    )
                }
            }
        writeFolders(folders)
        writeEntries(entries)
        ImportResult(
            library = buildImportLibrary(entries, folders, previousLibrary),
            importedCount = imported,
            reassignedCount = reassigned
        )
    }

    suspend fun updateBaiduVideoMetadata(
        metadataByFileId: Map<Long, BaiduVideoMetadata>
    ): Boolean = withContext(Dispatchers.IO) {
        if (metadataByFileId.isEmpty()) return@withContext false
        val migrated = readMigratedStorage()
        val entries = migrated.entries.toMutableList()
        var changed = false
        entries.indices.forEach { index ->
            val entry = entries[index]
            val fileId = entry.remoteFileId ?: return@forEach
            val metadata = metadataByFileId[fileId] ?: return@forEach
            val updated = entry.copy(
                sourceDurationMs = metadata.durationMs.takeIf { it > 0 }
                    ?: entry.sourceDurationMs,
                sourceWidth = metadata.width.takeIf { it > 0 } ?: entry.sourceWidth,
                sourceHeight = metadata.height.takeIf { it > 0 } ?: entry.sourceHeight,
                thumbnailUrl = metadata.thumbnailUrl ?: entry.thumbnailUrl,
                sourceResolutionHint = metadata.resolutionHint
                    ?: entry.sourceResolutionHint
            )
            if (updated != entry) {
                entries[index] = updated
                changed = true
            }
        }
        if (changed) {
            writeEntries(entries)
            preferences.edit().remove(KEY_SNAPSHOT).apply()
        }
        changed
    }

    suspend fun updateWebDavVideoMetadata(
        metadataByUri: Map<String, WebDavVideoMetadata>
    ): Boolean = withContext(Dispatchers.IO) {
        if (metadataByUri.isEmpty()) return@withContext false
        val migrated = readMigratedStorage()
        val entries = migrated.entries.toMutableList()
        var changed = false
        entries.indices.forEach { index ->
            val entry = entries[index]
            val metadata = metadataByUri[entry.uri] ?: return@forEach
            val updated = entry.copy(
                sourceDurationMs = metadata.durationMs.takeIf { it > 0 }
                    ?: entry.sourceDurationMs,
                sourceWidth = metadata.width.takeIf { it > 0 } ?: entry.sourceWidth,
                sourceHeight = metadata.height.takeIf { it > 0 } ?: entry.sourceHeight,
                thumbnailUrl = metadata.thumbnailUrl ?: entry.thumbnailUrl
            )
            if (updated != entry) {
                entries[index] = updated
                changed = true
            }
        }
        if (changed) {
            writeEntries(entries)
            preferences.edit().remove(KEY_SNAPSHOT).apply()
        }
        changed
    }

    suspend fun createFolder(
        name: String,
        parentId: String?,
        requestedFolderId: String? = null
    ): CreateFolderResult =
        withContext(Dispatchers.IO) {
            val migrated = readMigratedStorage()
            val folders = migrated.folders.toMutableList()
            val cleanName = name.trim()
            val safeParentId = when {
                parentId == null -> null
                parentId == HOME_FOLDER_ID -> HOME_FOLDER_ID
                folders.any { it.id == parentId } -> parentId
                else -> null
            }
            val existing = folders.firstOrNull {
                it.parentId == safeParentId && it.name.equals(cleanName, ignoreCase = true)
            }
            val nextSortOrder = folders
                .filter { sameFolderLevel(it.parentId, safeParentId) }
                .maxOfOrNull(LibraryFolder::sortOrder)
                ?.plus(1)
                ?: 0
            val folder = existing ?: LibraryFolder(
                id = requestedFolderId ?: newFolderId(),
                name = cleanName,
                parentId = safeParentId,
                sortOrder = nextSortOrder
            ).also(folders::add)
            if (existing == null) writeFolders(folders)
            CreateFolderResult(
                folders = folders,
                folder = folder,
                created = existing == null
            )
        }

    /** Folder-only mutations must not rebuild local video metadata. */
    suspend fun renameFolder(folderId: String, name: String): Pair<List<LibraryFolder>, Boolean> =
        withContext(Dispatchers.IO) {
            val folders = readFolders().toMutableList()
            val index = folders.indexOfFirst { it.id == folderId }
            val cleanName = name.trim()
            if (index < 0 || folderId == HOME_FOLDER_ID || cleanName.isEmpty()) {
                return@withContext folders to false
            }
            val current = folders[index]
            val duplicate = folders.any {
                it.id != folderId && it.parentId == current.parentId &&
                    it.name.equals(cleanName, ignoreCase = true)
            }
            if (duplicate) {
                return@withContext folders to false
            }
            folders[index] = current.copy(name = cleanName)
            writeFolders(folders)
            folders to true
        }

    /** Moving a virtual folder changes only hierarchy metadata, never the media entries. */
    suspend fun moveFolder(
        folderId: String,
        parentId: String?
    ): Pair<List<LibraryFolder>, Boolean> =
        withContext(Dispatchers.IO) {
            val folders = readFolders().toMutableList()
            val index = folders.indexOfFirst { it.id == folderId }
            if (index < 0 || folderId == HOME_FOLDER_ID) {
                return@withContext folders to false
            }
            val safeParentId = when {
                parentId == null -> null
                parentId == HOME_FOLDER_ID -> HOME_FOLDER_ID
                folders.any { it.id == parentId } -> parentId
                else -> null
            }
            var cursor = safeParentId
            val visited = mutableSetOf<String>()
            while (cursor != null && cursor != HOME_FOLDER_ID && visited.add(cursor)) {
                if (cursor == folderId) {
                    return@withContext folders to false
                }
                cursor = folders.firstOrNull { it.id == cursor }?.parentId
            }
            val current = folders[index]
            val duplicate = folders.any {
                it.id != folderId && it.parentId == safeParentId &&
                    it.name.equals(current.name, ignoreCase = true)
            }
            if (duplicate) {
                return@withContext folders to false
            }
            val nextSortOrder = folders
                .filter { it.id != folderId && sameFolderLevel(it.parentId, safeParentId) }
                .maxOfOrNull(LibraryFolder::sortOrder)
                ?.plus(1)
                ?: 0
            folders[index] = current.copy(
                parentId = safeParentId,
                sortOrder = nextSortOrder
            )
            writeFolders(folders)
            folders to true
        }

    suspend fun reorderFolder(folderId: String, targetIndex: Int): List<LibraryFolder> =
        withContext(Dispatchers.IO) {
            val folders = readFolders().toMutableList()
            val current = folders.firstOrNull { it.id == folderId }
                ?: return@withContext folders
            val siblings = folders
                .filter { sameFolderLevel(it.parentId, current.parentId) }
                .sortedWith(compareBy<LibraryFolder> { it.sortOrder }.thenBy { it.createdAt })
                .toMutableList()
            val oldIndex = siblings.indexOfFirst { it.id == folderId }
            if (oldIndex < 0) {
                return@withContext folders
            }
            val moved = siblings.removeAt(oldIndex)
            siblings.add(targetIndex.coerceIn(0, siblings.size), moved)
            val orderById = siblings.mapIndexed { index, folder ->
                folder.id to index.toLong()
            }.toMap()
            folders.indices.forEach { index ->
                orderById[folders[index].id]?.let { sortOrder ->
                    folders[index] = folders[index].copy(sortOrder = sortOrder)
                }
            }
            writeFolders(folders)
            folders
        }

    suspend fun deleteFolder(folderId: String): LibraryData = withContext(Dispatchers.IO) {
        val migrated = readMigratedStorage()
        val folderIds = mutableSetOf(folderId)
        var changed: Boolean
        do {
            changed = false
            migrated.folders.forEach { folder ->
                if (folder.parentId in folderIds && folderIds.add(folder.id)) changed = true
            }
        } while (changed)
        val deletedEntries = migrated.entries.filter { it.folderId in folderIds }
        val folders = migrated.folders.filterNot { it.id in folderIds }
        val entries = migrated.entries.filterNot { it.folderId in folderIds }
        writeFolders(folders)
        writeEntries(entries)
        clearVideoState(deletedEntries.map { it.uri })
        loadLibraryInternal(entries, folders)
    }

    suspend fun renameVideo(uri: String, title: String): Pair<LibraryData, Boolean> =
        withContext(Dispatchers.IO) {
            val migrated = readMigratedStorage()
            val entries = migrated.entries.toMutableList()
            val index = entries.indexOfFirst { it.uri == uri }
            val cleanTitle = title.trim()
            if (index < 0 || cleanTitle.isEmpty()) {
                return@withContext loadLibraryInternal(entries, migrated.folders) to false
            }
            entries[index] = entries[index].copy(customTitle = cleanTitle)
            writeEntries(entries)
            loadLibraryInternal(entries, migrated.folders) to true
        }

    suspend fun moveVideos(uris: Collection<String>, folderId: String): LibraryData =
        withContext(Dispatchers.IO) {
            val migrated = readMigratedStorage()
            val targetId = validFolderId(folderId, migrated.folders)
            val values = uris.toSet()
            val entries = migrated.entries.map { entry ->
                if (entry.uri in values) entry.copy(folderId = targetId) else entry
            }
            writeEntries(entries)
            loadLibraryInternal(entries, migrated.folders)
        }

    suspend fun setSubtitle(uri: String, subtitleUri: String?): LibraryData =
        withContext(Dispatchers.IO) {
            val migrated = readMigratedStorage()
            val entries = migrated.entries.map { entry ->
                if (entry.uri == uri) entry.copy(subtitleUri = subtitleUri) else entry
            }
            writeEntries(entries)
            loadLibraryInternal(entries, migrated.folders)
        }

    suspend fun addFolder(
        treeUri: Uri,
        parentId: String = HOME_FOLDER_ID
    ): ImportResult = withContext(Dispatchers.IO) {
        val migrated = readMigratedStorage()
        val previousLibrary = readSnapshot(migrated) ?: buildFastPreview(migrated)
        val entries = migrated.entries.toMutableList()
        val folders = migrated.folders.toMutableList()
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: return@withContext ImportResult(previousLibrary)

        val safeParentId = validParentId(parentId, folders)
        val rootName = root.name?.trim()?.takeIf(String::isNotEmpty) ?: "本地文件夹"
        val rootFolder = folders.firstOrNull {
            it.sourceUri == treeUri.toString()
        } ?: ensureFolder(
            folders = folders,
            name = rootName,
            parentId = safeParentId,
            sourceUri = treeUri.toString()
        )
        val initialFolderCount = folders.size
        val existingUris = entries.withIndex().associate { it.value.uri to it.index }.toMutableMap()
        val visitedDirectories = mutableSetOf<String>()
        var imported = 0
        var reassigned = 0
        var failedDirectories = 0

        fun scan(directory: DocumentFile, libraryFolder: LibraryFolder, depth: Int) {
            if (depth > MAX_DIRECTORY_DEPTH) {
                failedDirectories++
                return
            }
            if (!visitedDirectories.add(directory.uri.toString())) return
            val children = runCatching { directory.listFiles().toList() }
                .getOrElse {
                    failedDirectories++
                    emptyList()
                }
            children.forEach { child ->
                when {
                    child.isDirectory -> {
                        val childName = child.name?.trim()?.takeIf(String::isNotEmpty)
                            ?: "未命名文件夹"
                        val childFolder = ensureFolder(
                            folders = folders,
                            name = childName,
                            parentId = libraryFolder.id,
                            sourceUri = child.uri.toString()
                        )
                        scan(child, childFolder, depth + 1)
                    }
                    child.isFile && isVideo(child) -> {
                        val value = child.uri.toString()
                        val entryIndex = existingUris[value]
                        if (entryIndex == null) {
                            entries += StoredEntry(value, libraryFolder.id)
                            existingUris[value] = entries.lastIndex
                            imported++
                        } else if (entries[entryIndex].folderId != libraryFolder.id) {
                            entries[entryIndex] =
                                entries[entryIndex].copy(folderId = libraryFolder.id)
                            reassigned++
                        }
                    }
                }
            }
        }

        scan(root, rootFolder, 0)
        writeFolders(folders)
        writeEntries(entries)
        ImportResult(
            library = buildImportLibrary(entries, folders, previousLibrary),
            importedCount = imported,
            reassignedCount = reassigned,
            folderCount = folders.size - initialFolderCount + 1,
            failedDirectoryCount = failedDirectories
        )
    }

    @SuppressLint("ApplySharedPref")
    fun saveProgress(
        uri: String,
        positionMs: Long,
        durationMs: Long,
        synchronous: Boolean = false
    ) {
        val progress = readLongMap(KEY_PROGRESS)
        val durations = readLongMap(KEY_DURATIONS)
        val safePosition = when {
            durationMs <= 0 -> positionMs
            positionMs >= durationMs - 8_000 -> 0
            else -> positionMs.coerceAtLeast(0)
        }
        progress.put(uri, safePosition)
        if (durationMs > 1_000) durations.put(uri, durationMs)
        val editor = preferences.edit()
            .putString(KEY_PROGRESS, progress.toString())
            .putString(KEY_DURATIONS, durations.toString())
            .putString(KEY_LAST_PLAYED, readLongMap(KEY_LAST_PLAYED).apply {
                put(uri, System.currentTimeMillis())
            }.toString())
        if (synchronous) editor.commit() else editor.apply()
    }

    suspend fun remove(uri: String): LibraryData = withContext(Dispatchers.IO) {
        removeManyInternal(setOf(uri))
    }

    suspend fun removeMany(uris: Collection<String>): LibraryData = withContext(Dispatchers.IO) {
        removeManyInternal(uris.toSet())
    }

    suspend fun deleteSource(uri: String): Pair<LibraryData, Boolean> =
        withContext(Dispatchers.IO) {
            val sourceUri = Uri.parse(uri)
            val deleted = runCatching {
                DocumentFile.fromSingleUri(context, sourceUri)?.delete() == true
            }.getOrDefault(false) || runCatching {
                context.contentResolver.delete(sourceUri, null, null) > 0
            }.getOrDefault(false)
            val library = if (deleted) removeManyInternal(setOf(uri)) else loadLibraryInternal()
            library to deleted
        }

    private fun removeManyInternal(uris: Set<String>): LibraryData {
        val migrated = readMigratedStorage()
        val entries = migrated.entries.filterNot { it.uri in uris }
        writeEntries(entries)
        clearVideoState(uris)
        return loadLibraryInternal(entries, migrated.folders)
    }

    private fun clearVideoState(uris: Collection<String>) {
        val progress = readLongMap(KEY_PROGRESS)
        val durations = readLongMap(KEY_DURATIONS)
        val recent = readLongMap(KEY_LAST_PLAYED)
        uris.forEach {
            progress.remove(it)
            durations.remove(it)
            recent.remove(it)
        }
        preferences.edit()
            .putString(KEY_PROGRESS, progress.toString())
            .putString(KEY_DURATIONS, durations.toString())
            .putString(KEY_LAST_PLAYED, recent.toString())
            .apply()
    }

    private fun loadLibraryInternal(
        suppliedEntries: List<StoredEntry>? = null,
        suppliedFolders: List<LibraryFolder>? = null
    ): LibraryData {
        val migrated = if (suppliedEntries == null || suppliedFolders == null) {
            readMigratedStorage()
        } else {
            MigratedStorage(suppliedEntries, suppliedFolders)
        }
        val folderNames = migrated.folders.associate { it.id to it.name }
        val progress = readLongMap(KEY_PROGRESS)
        val durations = readLongMap(KEY_DURATIONS)
        val recent = readLongMap(KEY_LAST_PLAYED)
        val videos = migrated.entries.mapNotNull { entry ->
            if (entry.isCloud) {
                entry.toCloudVideo(
                    folder = folderNames[entry.folderId] ?: "首页",
                    storedPosition = progress.optLong(entry.uri, 0),
                    lastPlayed = recent.optLong(entry.uri, 0)
                ).let { video ->
                    video.copy(
                        durationMs = maxOf(
                            video.durationMs,
                            durations.optLong(entry.uri, 0)
                        )
                    )
                }
            } else {
                resolveVideo(
                    uri = Uri.parse(entry.uri),
                    folderId = entry.folderId,
                    folder = folderNames[entry.folderId] ?: "首页",
                    customTitle = entry.customTitle,
                    subtitleUri = entry.subtitleUri,
                    storedPosition = progress.optLong(entry.uri, 0),
                    lastPlayed = recent.optLong(entry.uri, 0)
                )?.let { video ->
                    video.copy(
                        durationMs = maxOf(
                            video.durationMs,
                            durations.optLong(entry.uri, 0)
                        )
                    )
                }
            }
        }
        writeSnapshot(videos)
        return LibraryData(videos, migrated.folders)
    }

    /**
     * Imports must not re-open every existing local video with MediaMetadataRetriever.
     * Reuse the current snapshot for existing rows and resolve metadata only for newly
     * imported local files. Cloud rows are cheap to rebuild from their persisted data.
     */
    private fun buildImportLibrary(
        entries: List<StoredEntry>,
        folders: List<LibraryFolder>,
        previousLibrary: LibraryData
    ): LibraryData {
        val previousByUri = previousLibrary.videos.associateBy(VideoItem::uri)
        val folderNames = folders.associate { it.id to it.name }
        val progress = readLongMap(KEY_PROGRESS)
        val durations = readLongMap(KEY_DURATIONS)
        val recent = readLongMap(KEY_LAST_PLAYED)
        val videos = entries.mapNotNull { entry ->
            val folderName = folderNames[entry.folderId] ?: "首页"
            val storedPosition = progress.optLong(entry.uri, 0)
            val storedDuration = durations.optLong(entry.uri, 0)
            val lastPlayed = recent.optLong(entry.uri, 0)
            when {
                entry.isCloud -> entry.toCloudVideo(
                    folder = folderName,
                    storedPosition = storedPosition,
                    lastPlayed = lastPlayed
                ).let { video ->
                    video.copy(durationMs = maxOf(video.durationMs, storedDuration))
                }
                previousByUri[entry.uri] != null -> previousByUri.getValue(entry.uri).copy(
                    folderId = entry.folderId,
                    folder = folderName,
                    subtitleUri = entry.subtitleUri,
                    positionMs = storedPosition,
                    durationMs = maxOf(
                        previousByUri.getValue(entry.uri).durationMs,
                        storedDuration
                    ),
                    lastPlayedAt = lastPlayed
                )
                else -> resolveVideo(
                    uri = Uri.parse(entry.uri),
                    folderId = entry.folderId,
                    folder = folderName,
                    customTitle = entry.customTitle,
                    subtitleUri = entry.subtitleUri,
                    storedPosition = storedPosition,
                    lastPlayed = lastPlayed
                )?.let { video ->
                    video.copy(durationMs = maxOf(video.durationMs, storedDuration))
                }
            }
        }
        writeSnapshot(videos)
        return LibraryData(videos, folders)
    }

    private fun buildFastPreview(migrated: MigratedStorage): LibraryData {
        val folderNames = migrated.folders.associate { it.id to it.name }
        val progress = readLongMap(KEY_PROGRESS)
        val durations = readLongMap(KEY_DURATIONS)
        val recent = readLongMap(KEY_LAST_PLAYED)
        val videos = migrated.entries.map { entry ->
            if (entry.isCloud) {
                return@map entry.toCloudVideo(
                    folder = folderNames[entry.folderId] ?: "首页",
                    storedPosition = progress.optLong(entry.uri, 0),
                    lastPlayed = recent.optLong(entry.uri, 0)
                ).let { video ->
                    video.copy(
                        durationMs = maxOf(
                            video.durationMs,
                            durations.optLong(entry.uri, 0)
                        )
                    )
                }
            }
            val uri = Uri.parse(entry.uri)
            val fallbackTitle = Uri.decode(
                uri.lastPathSegment?.substringAfterLast('/') ?: "本地视频"
            )
            VideoItem(
                uri = entry.uri,
                title = entry.customTitle?.takeIf(String::isNotBlank) ?: fallbackTitle,
                folderId = entry.folderId,
                folder = folderNames[entry.folderId] ?: "首页",
                subtitleUri = entry.subtitleUri,
                durationMs = durations.optLong(entry.uri, 0),
                positionMs = progress.optLong(entry.uri, 0),
                lastPlayedAt = recent.optLong(entry.uri, 0)
            )
        }
        return LibraryData(videos, migrated.folders)
    }

    private fun readSnapshot(migrated: MigratedStorage): LibraryData? {
        if (
            !isCompatibleVideoSnapshotVersion(
                preferences.getInt(KEY_SNAPSHOT_VERSION, 0)
            )
        ) {
            return null
        }
        val array = runCatching {
            JSONArray(preferences.getString(KEY_SNAPSHOT, "[]") ?: "[]")
        }.getOrNull() ?: return null
        if (array.length() != migrated.entries.size) return null

        val snapshotByUri = mutableMapOf<String, JSONObject>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: return null
            val uri = item.optString("uri")
            if (uri.isBlank()) return null
            snapshotByUri[uri] = item
        }
        if (snapshotByUri.size != migrated.entries.size) return null

        val folderNames = migrated.folders.associate { it.id to it.name }
        val progress = readLongMap(KEY_PROGRESS)
        val durations = readLongMap(KEY_DURATIONS)
        val recent = readLongMap(KEY_LAST_PLAYED)
        val videos = buildList {
            migrated.entries.forEach { entry ->
                val cached = snapshotByUri[entry.uri] ?: return null
                if (cached.optString("folderId") != entry.folderId) return null
                add(
                    VideoItem(
                        uri = entry.uri,
                        title = entry.customTitle?.takeIf(String::isNotBlank)
                            ?: cached.optString("title", "本地视频"),
                        durationMs = maxOf(
                            cached.optLong("durationMs", 0),
                            durations.optLong(entry.uri, 0)
                        ),
                        width = cached.optInt("width", 0),
                        height = cached.optInt("height", 0),
                        sizeBytes = cached.optLong("sizeBytes", 0),
                        folderId = entry.folderId,
                        folder = folderNames[entry.folderId] ?: "首页",
                        subtitleUri = entry.subtitleUri,
                        positionMs = progress.optLong(entry.uri, 0),
                        lastPlayedAt = recent.optLong(entry.uri, 0),
                        sourceType = runCatching {
                            VideoSourceType.valueOf(
                                cached.optString(
                                    "sourceType",
                                    entry.sourceType.ifBlank { VideoSourceType.LOCAL.name }
                                )
                            )
                        }.getOrDefault(VideoSourceType.LOCAL),
                        remoteFileId = entry.remoteFileId,
                        remoteAccountId = entry.remoteAccountId,
                        remotePath = entry.remotePath,
                        thumbnailUrl = entry.thumbnailUrl,
                        resolutionHint = entry.sourceResolutionHint
                    )
                )
            }
        }
        return LibraryData(videos, migrated.folders)
    }

    private fun writeSnapshot(videos: List<VideoItem>) {
        val array = JSONArray()
        videos.forEach { video ->
            array.put(
                JSONObject()
                    .put("uri", video.uri)
                    .put("title", video.title)
                    .put("durationMs", video.durationMs)
                    .put("width", video.width)
                    .put("height", video.height)
                    .put("sizeBytes", video.sizeBytes)
                    .put("folderId", video.folderId)
                    .put("sourceType", video.sourceType.name)
                    .put("resolutionHint", video.resolutionHint ?: "")
            )
        }
        preferences.edit()
            .putString(KEY_SNAPSHOT, array.toString())
            .putInt(KEY_SNAPSHOT_VERSION, CURRENT_VIDEO_SNAPSHOT_VERSION)
            .apply()
    }

    private fun readMigratedStorage(): MigratedStorage {
        val entries = readEntries().toMutableList()
        val folders = readFolders().toMutableList()
        var changed = false
        entries.indices.forEach { index ->
            val entry = entries[index]
            if (entry.folderId.isBlank()) {
                val legacyName = entry.legacyFolder.ifBlank { "首页" }
                val migratedId = if (legacyName == "首页") {
                    HOME_FOLDER_ID
                } else {
                    val folder = folders.firstOrNull {
                        it.name == legacyName && (it.parentId == null || it.parentId == HOME_FOLDER_ID)
                    } ?: LibraryFolder(
                        id = newFolderId(),
                        name = legacyName,
                        parentId = HOME_FOLDER_ID
                    ).also(folders::add)
                    folder.id
                }
                entries[index] = entry.copy(folderId = migratedId)
                changed = true
            }
        }
        if (changed) {
            writeFolders(folders)
            writeEntries(entries)
        }
        return MigratedStorage(entries, folders)
    }

    private fun validFolderId(id: String, folders: List<LibraryFolder>): String =
        if (id == HOME_FOLDER_ID || folders.any { it.id == id }) id else HOME_FOLDER_ID

    private fun validParentId(id: String, folders: List<LibraryFolder>): String =
        if (id == HOME_FOLDER_ID || folders.any { it.id == id }) id else HOME_FOLDER_ID

    private fun ensureFolder(
        folders: MutableList<LibraryFolder>,
        name: String,
        parentId: String?,
        sourceUri: String?
    ): LibraryFolder {
        return folders.firstOrNull {
            (sourceUri != null && it.sourceUri == sourceUri) ||
                (it.parentId == parentId && it.name.equals(name, ignoreCase = true))
        } ?: LibraryFolder(
            id = newFolderId(),
            name = name,
            parentId = parentId,
            sourceUri = sourceUri
        ).also(folders::add)
    }

    private fun isVideo(file: DocumentFile): Boolean {
        if (file.type?.startsWith("video/") == true) return true
        val extension = file.name?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return extension in VIDEO_EXTENSIONS
    }

    private fun resolveVideo(
        uri: Uri,
        folderId: String,
        folder: String,
        customTitle: String?,
        subtitleUri: String?,
        storedPosition: Long,
        lastPlayed: Long
    ): VideoItem? {
        var title = uri.lastPathSegment?.substringAfterLast('/') ?: "本地视频"
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0) title = cursor.getString(nameIndex) ?: title
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
                }
            }
        }

        var duration = 0L
        var width = 0
        var height = 0
        val retriever = MediaMetadataRetriever()
        val metadataLoaded = runCatching {
            retriever.setDataSource(context, uri)
            duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            if (rotation == 90 || rotation == 270) {
                val originalWidth = width
                width = height
                height = originalWidth
            }
        }.isSuccess
        runCatching { retriever.release() }

        if (!metadataLoaded && title.isBlank()) return null
        return VideoItem(
            uri = uri.toString(),
            title = customTitle?.takeIf(String::isNotBlank) ?: title,
            durationMs = duration,
            width = width,
            height = height,
            sizeBytes = size,
            folderId = folderId,
            folder = folder,
            subtitleUri = subtitleUri,
            positionMs = storedPosition,
            lastPlayedAt = lastPlayed
        )
    }

    private fun readEntries(): List<StoredEntry> {
        val array = runCatching {
            JSONArray(preferences.getString(KEY_LIBRARY, "[]") ?: "[]")
        }.getOrDefault(JSONArray())
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val uri = item.optString("uri")
                if (uri.isNotBlank()) {
                    add(
                        StoredEntry(
                            uri = uri,
                            folderId = item.optString("folderId"),
                            legacyFolder = item.optString("folder", "首页"),
                            customTitle = item.optString("customTitle").takeIf(String::isNotBlank),
                            subtitleUri = item.optString("subtitleUri").takeIf(String::isNotBlank),
                            sourceType = item.optString(
                                "sourceType",
                                VideoSourceType.LOCAL.name
                            ),
                            remoteFileId = item.optLong("remoteFileId", 0)
                                .takeIf { it > 0 },
                            remoteAccountId = item.optString("remoteAccountId")
                                .takeIf(String::isNotBlank),
                            remotePath = item.optString("remotePath").takeIf(String::isNotBlank),
                            sourceTitle = item.optString("sourceTitle").takeIf(String::isNotBlank),
                            sourceDurationMs = item.optLong("sourceDurationMs", 0),
                            sourceWidth = item.optInt("sourceWidth", 0),
                            sourceHeight = item.optInt("sourceHeight", 0),
                            sourceSizeBytes = item.optLong("sourceSizeBytes", 0),
                            thumbnailUrl = item.optString("thumbnailUrl").takeIf(String::isNotBlank),
                            sourceResolutionHint = item.optString("sourceResolutionHint")
                                .takeIf(String::isNotBlank)
                        )
                    )
                }
            }
        }
    }

    private fun writeEntries(entries: List<StoredEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("uri", entry.uri)
                    .put("folderId", entry.folderId)
                    .put("customTitle", entry.customTitle ?: "")
                    .put("subtitleUri", entry.subtitleUri ?: "")
                    .put("sourceType", entry.sourceType)
                    .put("remoteFileId", entry.remoteFileId ?: 0)
                    .put("remoteAccountId", entry.remoteAccountId ?: "")
                    .put("remotePath", entry.remotePath ?: "")
                    .put("sourceTitle", entry.sourceTitle ?: "")
                    .put("sourceDurationMs", entry.sourceDurationMs)
                    .put("sourceWidth", entry.sourceWidth)
                    .put("sourceHeight", entry.sourceHeight)
                    .put("sourceSizeBytes", entry.sourceSizeBytes)
                    .put("thumbnailUrl", entry.thumbnailUrl ?: "")
                    .put("sourceResolutionHint", entry.sourceResolutionHint ?: "")
            )
        }
        preferences.edit().putString(KEY_LIBRARY, array.toString()).apply()
    }

    private fun readFolders(): List<LibraryFolder> {
        val array = runCatching {
            JSONArray(preferences.getString(KEY_FOLDERS, "[]") ?: "[]")
        }.getOrDefault(JSONArray())
        var needsMigration = false
        val result = buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("id")
                val name = item.optString("name")
                if (id.isNotBlank() && name.isNotBlank()) {
                    add(
                        LibraryFolder(
                            id = id,
                            name = name,
                            parentId = item.optString("parentId").takeIf(String::isNotBlank),
                            sourceUri = item.optString("sourceUri").takeIf(String::isNotBlank),
                            createdAt = item.optLong("createdAt", 0),
                            sortOrder = if (item.has("sortOrder")) {
                                item.optLong("sortOrder", index.toLong())
                            } else {
                                needsMigration = true
                                index.toLong()
                            }
                        )
                    )
                }
            }
        }
        if (needsMigration) writeFolders(result)
        return result
    }

    private fun writeFolders(folders: List<LibraryFolder>) {
        val array = JSONArray()
        folders.forEach { folder ->
            array.put(
                JSONObject()
                    .put("id", folder.id)
                    .put("name", folder.name)
                    .put("parentId", folder.parentId ?: "")
                    .put("sourceUri", folder.sourceUri ?: "")
                    .put("createdAt", folder.createdAt)
                    .put("sortOrder", folder.sortOrder)
            )
        }
        preferences.edit().putString(KEY_FOLDERS, array.toString()).apply()
    }

    private fun readLongMap(key: String): JSONObject = runCatching {
        JSONObject(preferences.getString(key, "{}") ?: "{}")
    }.getOrDefault(JSONObject())

    private fun newFolderId(): String = UUID.randomUUID().toString()

    private fun sameFolderLevel(first: String?, second: String?): Boolean {
        val normalizedFirst = first?.takeUnless { it == HOME_FOLDER_ID }
        val normalizedSecond = second?.takeUnless { it == HOME_FOLDER_ID }
        return normalizedFirst == normalizedSecond
    }

    private fun normalizeRemotePath(value: String): String {
        val normalized = "/${value.trim().trim('/')}"
        return if (normalized == "/") "/" else normalized
    }

    private data class StoredEntry(
        val uri: String,
        val folderId: String,
        val legacyFolder: String = "",
        val customTitle: String? = null,
        val subtitleUri: String? = null,
        val sourceType: String = VideoSourceType.LOCAL.name,
        val remoteFileId: Long? = null,
        val remoteAccountId: String? = null,
        val remotePath: String? = null,
        val sourceTitle: String? = null,
        val sourceDurationMs: Long = 0,
        val sourceWidth: Int = 0,
        val sourceHeight: Int = 0,
        val sourceSizeBytes: Long = 0,
        val thumbnailUrl: String? = null,
        val sourceResolutionHint: String? = null
    ) {
        val isCloud: Boolean
            get() = sourceType == VideoSourceType.BAIDU_NETDISK.name ||
                sourceType == VideoSourceType.ALIYUN_WEBDAV.name ||
                sourceType == VideoSourceType.QUARK_TV.name ||
                uri.startsWith("baidupan://") ||
                uri.startsWith("webdav://")

        fun toCloudVideo(
            folder: String,
            storedPosition: Long,
            lastPlayed: Long
        ): VideoItem {
            val resolvedSourceType = runCatching { VideoSourceType.valueOf(sourceType) }
                .getOrElse {
                    if (uri.startsWith("webdav://")) VideoSourceType.ALIYUN_WEBDAV
                    else VideoSourceType.BAIDU_NETDISK
                }
            return VideoItem(
            uri = uri,
            title = customTitle?.takeIf(String::isNotBlank)
                ?: sourceTitle?.takeIf(String::isNotBlank)
                ?: remotePath?.substringAfterLast('/')
                ?: when (resolvedSourceType) {
                    VideoSourceType.ALIYUN_WEBDAV -> "阿里云盘媒体"
                    VideoSourceType.QUARK_TV -> "夸克网盘媒体"
                    else -> "百度网盘媒体"
                },
            durationMs = sourceDurationMs,
            width = sourceWidth,
            height = sourceHeight,
            sizeBytes = sourceSizeBytes,
            folderId = folderId,
            folder = folder,
            subtitleUri = subtitleUri,
            positionMs = storedPosition,
            lastPlayedAt = lastPlayed,
            sourceType = resolvedSourceType,
            remoteFileId = remoteFileId,
            remoteAccountId = remoteAccountId,
            remotePath = remotePath,
            thumbnailUrl = thumbnailUrl,
            resolutionHint = sourceResolutionHint
        )
        }
    }

    private data class MigratedStorage(
        val entries: List<StoredEntry>,
        val folders: List<LibraryFolder>
    )

    companion object {
        private const val KEY_LIBRARY = "library"
        private const val KEY_FOLDERS = "folders_v2"
        private const val KEY_PROGRESS = "progress"
        private const val KEY_DURATIONS = "known_durations"
        private const val KEY_LAST_PLAYED = "last_played"
        private const val KEY_SNAPSHOT = "video_snapshot_v1"
        private const val KEY_SNAPSHOT_VERSION = "video_snapshot_version"
        private const val MAX_DIRECTORY_DEPTH = 48
        private val VIDEO_EXTENSIONS = setOf(
            "mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "m2ts",
            "flv", "wmv", "rmvb", "3gp", "mpg", "mpeg", "vob", "ogv"
        )
    }
}

internal const val CURRENT_VIDEO_SNAPSHOT_VERSION = 3

internal fun isCompatibleVideoSnapshotVersion(storedVersion: Int): Boolean =
    storedVersion == CURRENT_VIDEO_SNAPSHOT_VERSION
