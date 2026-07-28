package cn.yebing.sweetvideo.android.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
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
        val path = readCompleted().optString(videoUri)
        if (path.isBlank()) return null
        val file = File(path)
        if (file.isFile && file.length() > 0) return Uri.fromFile(file).toString()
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
        completed.optString(videoUri).takeIf(String::isNotBlank)?.let { File(it).delete() }
        completed.remove(videoUri)
        writeCompleted(completed)
        _statuses.value = _statuses.value - videoUri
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
                            completed.put(videoUri, path)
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
            val file = File(completed.optString(videoUri))
            if (!file.isFile || file.length() <= 0) {
                completed.remove(videoUri)
                statuses.remove(videoUri)
                changed = true
            } else {
                statuses[videoUri] = OfflineCacheStatus(
                    videoUri,
                    OfflineCacheState.CACHED,
                    file.length(),
                    file.length()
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
            val file = File(completed.optString(videoUri))
            if (file.isFile && file.length() > 0) {
                result[videoUri] = OfflineCacheStatus(
                    videoUri,
                    OfflineCacheState.CACHED,
                    file.length(),
                    file.length()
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
