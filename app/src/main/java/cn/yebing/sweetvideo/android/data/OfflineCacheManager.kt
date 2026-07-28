package cn.yebing.sweetvideo.android.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import cn.yebing.sweetvideo.android.cloud.baidu.BaiduNetdiskClient
import cn.yebing.sweetvideo.android.model.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

enum class OfflineCacheState {
    QUEUED,
    DOWNLOADING,
    CACHED,
    FAILED
}

data class OfflineCacheStatus(
    val videoUri: String,
    val state: OfflineCacheState,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val message: String? = null
) {
    val progress: Float?
        get() = if (totalBytes > 0) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            null
    }
}

data class OfflineCacheMoveResult(
    val movedCount: Int,
    val failedCount: Int
)

class OfflineCacheManager(context: Context) {
    private val appContext = context.applicationContext
    private val downloadManager =
        appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val preferences =
        appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val _statuses = MutableStateFlow(loadInitialStatuses())
    val statuses: StateFlow<Map<String, OfflineCacheStatus>> = _statuses.asStateFlow()

    fun startMonitoring(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                reconcile()
                delay(1_000)
            }
        }
    }

    fun cachedPlaybackUri(videoUri: String): String? {
        val location = completedLocation(readCompleted(), videoUri) ?: return null
        if (locationSize(location) > 0) return normalizedLocation(location)
        removeCompleted(videoUri)
        return null
    }

    suspend fun enqueue(video: VideoItem, downloadUrl: String): Boolean =
        withContext(Dispatchers.IO) {
            if (cachedPlaybackUri(video.uri) != null) return@withContext false
            if (findPendingByVideoUri(video.uri) != null) return@withContext false

            val remoteId = video.remoteFileId ?: return@withContext false
            val extension = video.title.substringAfterLast('.', "mp4")
                .lowercase()
                .takeIf { it.matches(Regex("[a-z0-9]{1,8}")) }
                ?: "mp4"
            val safeTitle = video.title.substringBeforeLast('.', video.title)
                .replace(Regex("[^\\p{L}\\p{N}._-]+"), "_")
                .take(60)
                .ifBlank { "video" }
            val fileName = "${remoteId}_${safeTitle}.$extension"
            val relativePath = "$CACHE_DIRECTORY/$fileName"
            val destination = File(
                appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES),
                relativePath
            )
            destination.parentFile?.mkdirs()
            if (destination.exists()) destination.delete()

            val request = DownloadManager.Request(Uri.parse(downloadUrl))
                .setTitle(video.title)
                .setDescription("流心播放器正在缓存百度网盘视频")
                .setMimeType(videoMimeType(extension))
                .addRequestHeader("User-Agent", BaiduNetdiskClient.USER_AGENT)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                .setDestinationInExternalFilesDir(
                    appContext,
                    Environment.DIRECTORY_MOVIES,
                    relativePath
                )

            val downloadId = downloadManager.enqueue(request)
            writePending(
                readPending().put(
                    downloadId.toString(),
                    JSONObject()
                        .put("videoUri", video.uri)
                        .put("title", video.title)
                        .put("path", destination.absolutePath)
                )
            )
            updateStatus(
                OfflineCacheStatus(
                    videoUri = video.uri,
                    state = OfflineCacheState.QUEUED,
                    totalBytes = video.sizeBytes
                )
            )
            true
        }

    suspend fun cancel(videoUri: String) = withContext(Dispatchers.IO) {
        val pending = readPending()
        val match = findPendingByVideoUri(videoUri, pending) ?: return@withContext
        downloadManager.remove(match.first)
        File(match.second.optString("path")).delete()
        pending.remove(match.first.toString())
        writePending(pending)
        _statuses.value = _statuses.value - videoUri
    }

    suspend fun removeCached(videoUri: String) = withContext(Dispatchers.IO) {
        cancel(videoUri)
        val completed = readCompleted()
        completedLocation(completed, videoUri)?.let(::deleteLocation)
        completed.remove(videoUri)
        writeCompleted(completed)
        _statuses.value = _statuses.value - videoUri
    }

    suspend fun moveCachedFiles(
        videoUris: Collection<String>,
        destinationTreeUri: Uri,
        titles: Map<String, String>
    ): OfflineCacheMoveResult = withContext(Dispatchers.IO) {
        val destinationDirectory =
            DocumentFile.fromTreeUri(appContext, destinationTreeUri)
                ?.takeIf { it.isDirectory && it.canWrite() }
                ?: return@withContext OfflineCacheMoveResult(0, videoUris.size)
        val completed = readCompleted()
        var moved = 0
        var failed = 0

        videoUris.distinct().forEach { videoUri ->
            val sourceLocation = completedLocation(completed, videoUri)
            val input = sourceLocation?.let(::openLocationInputStream)
            if (sourceLocation == null || input == null) {
                failed++
                return@forEach
            }
            val title = titles[videoUri]
                ?: completedTitle(completed, videoUri)
                ?: Uri.parse(sourceLocation).lastPathSegment
                ?: "缓存视频.mp4"
            val target = createUniqueFile(destinationDirectory, title)
            if (target == null) {
                input.close()
                failed++
                return@forEach
            }
            val copied = runCatching {
                input.use { source ->
                    val output = appContext.contentResolver.openOutputStream(target.uri, "w")
                        ?: error("无法写入目标目录")
                    output.use { destination -> source.copyTo(destination, DEFAULT_BUFFER_SIZE) }
                }
                locationSize(target.uri.toString()) > 0
            }.getOrDefault(false)

            if (copied) {
                deleteLocation(sourceLocation)
                writeCompletedEntry(
                    completed = completed,
                    videoUri = videoUri,
                    location = target.uri.toString(),
                    title = title
                )
                val size = locationSize(target.uri.toString())
                updateStatus(
                    OfflineCacheStatus(
                        videoUri = videoUri,
                        state = OfflineCacheState.CACHED,
                        downloadedBytes = size,
                        totalBytes = size
                    )
                )
                moved++
            } else {
                runCatching { target.delete() }
                failed++
            }
        }
        writeCompleted(completed)
        OfflineCacheMoveResult(moved, failed)
    }

    private fun reconcile() {
        val pending = readPending()
        if (pending.length() == 0) {
            validateCompleted()
            return
        }
        val completed = readCompleted()
        val ids = pending.keys().asSequence().mapNotNull(String::toLongOrNull).toList()
        ids.forEach { id ->
            val metadata = pending.optJSONObject(id.toString()) ?: return@forEach
            val videoUri = metadata.optString("videoUri")
            if (videoUri.isBlank()) return@forEach
            downloadManager.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
                if (!cursor.moveToFirst()) {
                    updateStatus(
                        OfflineCacheStatus(
                            videoUri,
                            OfflineCacheState.FAILED,
                            message = "缓存任务已失效，请重新缓存"
                        )
                    )
                    pending.remove(id.toString())
                    return@use
                }
                val status = cursor.getInt(
                    cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
                )
                val downloaded = cursor.getLong(
                    cursor.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR
                    )
                ).coerceAtLeast(0)
                val total = cursor.getLong(
                    cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                ).coerceAtLeast(0)
                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        val path = metadata.optString("path")
                        val file = File(path)
                        if (file.isFile && file.length() > 0) {
                            writeCompletedEntry(
                                completed = completed,
                                videoUri = videoUri,
                                location = Uri.fromFile(file).toString(),
                                title = metadata.optString("title").ifBlank { file.name }
                            )
                            updateStatus(
                                OfflineCacheStatus(
                                    videoUri,
                                    OfflineCacheState.CACHED,
                                    file.length(),
                                    file.length()
                                )
                            )
                        } else {
                            updateStatus(
                                OfflineCacheStatus(
                                    videoUri,
                                    OfflineCacheState.FAILED,
                                    message = "缓存文件写入失败"
                                )
                            )
                        }
                        pending.remove(id.toString())
                    }
                    DownloadManager.STATUS_FAILED -> {
                        val reason = cursor.getInt(
                            cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)
                        )
                        updateStatus(
                            OfflineCacheStatus(
                                videoUri,
                                OfflineCacheState.FAILED,
                                downloaded,
                                total,
                                "缓存失败（$reason），可重新尝试"
                            )
                        )
                        pending.remove(id.toString())
                    }
                    DownloadManager.STATUS_RUNNING -> updateStatus(
                        OfflineCacheStatus(
                            videoUri,
                            OfflineCacheState.DOWNLOADING,
                            downloaded,
                            total
                        )
                    )
                    else -> updateStatus(
                        OfflineCacheStatus(
                            videoUri,
                            OfflineCacheState.QUEUED,
                            downloaded,
                            total
                        )
                    )
                }
            }
        }
        writePending(pending)
        writeCompleted(completed)
    }

    private fun validateCompleted() {
        val completed = readCompleted()
        var changed = false
        val statuses = _statuses.value.toMutableMap()
        completed.keys().asSequence().toList().forEach { videoUri ->
            val location = completedLocation(completed, videoUri)
            val size = location?.let(::locationSize) ?: 0L
            if (location == null || size <= 0) {
                completed.remove(videoUri)
                statuses.remove(videoUri)
                changed = true
            } else {
                statuses[videoUri] = OfflineCacheStatus(
                    videoUri,
                    OfflineCacheState.CACHED,
                    size,
                    size
                )
            }
        }
        if (changed) writeCompleted(completed)
        _statuses.value = statuses
    }

    private fun loadInitialStatuses(): Map<String, OfflineCacheStatus> {
        val result = mutableMapOf<String, OfflineCacheStatus>()
        val completed = readCompleted()
        completed.keys().forEach { videoUri ->
            val location = completedLocation(completed, videoUri)
            val size = location?.let(::locationSize) ?: 0L
            if (size > 0) {
                result[videoUri] = OfflineCacheStatus(
                    videoUri,
                    OfflineCacheState.CACHED,
                    size,
                    size
                )
            }
        }
        val pending = readPending()
        pending.keys().forEach { key ->
            pending.optJSONObject(key)?.optString("videoUri")
                ?.takeIf(String::isNotBlank)
                ?.let { result[it] = OfflineCacheStatus(it, OfflineCacheState.QUEUED) }
        }
        return result
    }

    private fun updateStatus(value: OfflineCacheStatus) {
        _statuses.value = _statuses.value + (value.videoUri to value)
    }

    private fun findPendingByVideoUri(
        videoUri: String,
        pending: JSONObject = readPending()
    ): Pair<Long, JSONObject>? {
        pending.keys().forEach { key ->
            val metadata = pending.optJSONObject(key) ?: return@forEach
            if (metadata.optString("videoUri") == videoUri) {
                return key.toLongOrNull()?.let { it to metadata }
            }
        }
        return null
    }

    private fun removeCompleted(videoUri: String) {
        val completed = readCompleted()
        completed.remove(videoUri)
        writeCompleted(completed)
        _statuses.value = _statuses.value - videoUri
    }

    private fun completedLocation(completed: JSONObject, videoUri: String): String? {
        return when (val value = completed.opt(videoUri)) {
            is JSONObject -> value.optString("location").takeIf(String::isNotBlank)
            is String -> value.takeIf(String::isNotBlank)
            else -> null
        }
    }

    private fun completedTitle(completed: JSONObject, videoUri: String): String? =
        completed.optJSONObject(videoUri)
            ?.optString("title")
            ?.takeIf(String::isNotBlank)

    private fun writeCompletedEntry(
        completed: JSONObject,
        videoUri: String,
        location: String,
        title: String
    ) {
        completed.put(
            videoUri,
            JSONObject()
                .put("location", location)
                .put("title", title)
                .put("cachedAt", System.currentTimeMillis())
        )
    }

    private fun normalizedLocation(value: String): String {
        val uri = Uri.parse(value)
        return if (uri.scheme.isNullOrBlank()) Uri.fromFile(File(value)).toString() else value
    }

    private fun locationSize(value: String): Long {
        val uri = Uri.parse(value)
        if (uri.scheme.isNullOrBlank() || uri.scheme == "file") {
            val file = File(uri.path ?: value)
            return if (file.isFile) file.length() else 0L
        }
        if (uri.scheme != "content") return 0L
        val queried = runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use 0L
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index >= 0 && !cursor.isNull(index)) cursor.getLong(index) else 0L
            } ?: 0L
        }.getOrDefault(0L)
        if (queried > 0) return queried
        return runCatching {
            appContext.contentResolver.openAssetFileDescriptor(uri, "r")
                ?.use { it.length.coerceAtLeast(0L) }
                ?: 0L
        }.getOrDefault(0L)
    }

    private fun openLocationInputStream(value: String): InputStream? {
        val uri = Uri.parse(value)
        return runCatching {
            if (uri.scheme.isNullOrBlank() || uri.scheme == "file") {
                FileInputStream(File(uri.path ?: value))
            } else {
                appContext.contentResolver.openInputStream(uri)
            }
        }.getOrNull()
    }

    private fun deleteLocation(value: String): Boolean {
        val uri = Uri.parse(value)
        return runCatching {
            if (uri.scheme.isNullOrBlank() || uri.scheme == "file") {
                File(uri.path ?: value).delete()
            } else {
                DocumentFile.fromSingleUri(appContext, uri)?.delete() == true
            }
        }.getOrDefault(false)
    }

    private fun createUniqueFile(directory: DocumentFile, title: String): DocumentFile? {
        val safeTitle = title.replace(Regex("[\\\\/:*?\"<>|]+"), "_").ifBlank {
            "缓存视频.mp4"
        }
        val base = safeTitle.substringBeforeLast('.', safeTitle)
        val extension = safeTitle.substringAfterLast('.', "")
        val mimeType = videoMimeType(extension.lowercase())
        var candidate = safeTitle
        var suffix = 2
        while (directory.findFile(candidate) != null) {
            candidate = if (extension.isBlank()) {
                "$base ($suffix)"
            } else {
                "$base ($suffix).$extension"
            }
            suffix++
        }
        return runCatching { directory.createFile(mimeType, candidate) }.getOrNull()
    }

    private fun readPending(): JSONObject = runCatching {
        JSONObject(preferences.getString(KEY_PENDING, "{}") ?: "{}")
    }.getOrDefault(JSONObject())

    private fun writePending(value: JSONObject) {
        preferences.edit().putString(KEY_PENDING, value.toString()).apply()
    }

    private fun readCompleted(): JSONObject = runCatching {
        JSONObject(preferences.getString(KEY_COMPLETED, "{}") ?: "{}")
    }.getOrDefault(JSONObject())

    private fun writeCompleted(value: JSONObject) {
        preferences.edit().putString(KEY_COMPLETED, value.toString()).apply()
    }

    private fun videoMimeType(extension: String): String = when (extension) {
        "ts", "m2ts" -> "video/mp2t"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        else -> "video/mp4"
    }

    private companion object {
        const val PREFERENCES = "sweet_video_offline_cache"
        const val KEY_PENDING = "pending_downloads"
        const val KEY_COMPLETED = "completed_files"
        const val CACHE_DIRECTORY = "SweetVideoOffline"
    }
}
