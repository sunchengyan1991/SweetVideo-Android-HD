package cn.yebing.sweetvideo.android.data

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import cn.yebing.sweetvideo.android.model.VideoItem
import cn.yebing.sweetvideo.android.model.VideoSourceType
import cn.yebing.sweetvideo.android.model.cloudLabel
import cn.yebing.sweetvideo.android.model.isWebDav
import cn.yebing.sweetvideo.android.model.resolutionTagFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

data class CloudDownloadIdentity(
    val sourceType: VideoSourceType,
    val remoteFileId: Long? = null,
    val remoteAccountId: String? = null,
    val remotePath: String? = null
)

data class CloudDownloadLocation(
    val url: String,
    val requestHeaders: Map<String, String> = emptyMap(),
    val sourceLabel: String = "网盘"
)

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
    val message: String? = null,
    val bytesPerSecond: Long = 0,
    val sourceLabel: String? = null,
    val updatedAt: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    val localPlaybackUri: String? = null
) {
    val progress: Float?
        get() = if (totalBytes > 0) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }

    val resolutionTag: String?
        get() = resolutionTagFor(width, height)

    val etaSeconds: Long?
        get() = if (bytesPerSecond > 0 && totalBytes > downloadedBytes) {
            (totalBytes - downloadedBytes + bytesPerSecond - 1) / bytesPerSecond
        } else {
            null
        }
}

data class OfflineCacheMoveResult(
    val movedCount: Int,
    val failedCount: Int
)

/**
 * Persistent application-level queue layered over Android DownloadManager.
 *
 * Only [maxConcurrentDownloads] tasks are submitted to DownloadManager. Tasks that have not
 * acquired a slot remain in our own queue, so a large batch cannot permanently exhaust the
 * system queue. DownloadManager keeps active transfers alive across process restarts and resumes
 * HTTP range downloads where the server supports it. The persisted system ID is reconciled on
 * every launch; missing, failed and stalled jobs are returned to the application queue.
 */
@SuppressLint("ApplySharedPref")
class OfflineCacheManager(
    context: Context,
    private val resolveDownload: suspend (CloudDownloadIdentity) -> CloudDownloadLocation
) {
    private val appContext = context.applicationContext
    private val downloadManager =
        appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val preferences =
        appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val queueMutex = GLOBAL_QUEUE_MUTEX
    private val quarkDownloader = QuarkParallelDownloader()
    private val quarkJobs = ConcurrentHashMap<String, Job>()
    @Volatile
    private var downloadScope: CoroutineScope? = null
    private val _maxConcurrentDownloads = MutableStateFlow(readConcurrency())
    val maxConcurrentDownloads: StateFlow<Int> = _maxConcurrentDownloads.asStateFlow()
    private val _statuses = MutableStateFlow(loadInitialStatuses())
    val statuses: StateFlow<Map<String, OfflineCacheStatus>> = _statuses.asStateFlow()

    fun startMonitoring(scope: CoroutineScope) {
        downloadScope = scope
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                runCatching {
                    queueMutex.withLock { reconcileLocked() }
                }
                delay(MONITOR_INTERVAL_MS)
            }
        }
    }

    suspend fun reconcileNow() = withContext(Dispatchers.IO) {
        queueMutex.withLock { reconcileLocked() }
    }

    fun cachedPlaybackUri(videoUri: String): String? {
        val location = completedLocation(readCompleted(), videoUri) ?: return null
        if (locationSize(location) > 0) return normalizedLocation(location)
        removeCompleted(videoUri)
        return null
    }

    suspend fun enqueue(video: VideoItem): Boolean = withContext(Dispatchers.IO) {
        queueMutex.withLock {
            if (cachedPlaybackUri(video.uri) != null) return@withLock false
            if (video.sourceType == VideoSourceType.LOCAL) return@withLock false
            if (
                video.sourceType == VideoSourceType.BAIDU_NETDISK &&
                video.remoteFileId == null
            ) return@withLock false
            if (
                video.sourceType.isWebDav &&
                (video.remoteAccountId.isNullOrBlank() || video.remotePath.isNullOrBlank())
            ) return@withLock false
            val tasks = readTasks().toMutableList()
            val existingIndex = tasks.indexOfFirst { it.videoUri == video.uri }
            if (existingIndex >= 0 && tasks[existingIndex].state != OfflineCacheState.FAILED) {
                return@withLock false
            }

            val destination = cacheDestination(video)
            val now = System.currentTimeMillis()
            val task = CacheTask(
                videoUri = video.uri,
                sourceType = video.sourceType,
                remoteFileId = video.remoteFileId,
                remoteAccountId = video.remoteAccountId,
                remotePath = video.remotePath,
                title = video.title,
                path = destination.absolutePath,
                totalBytes = video.sizeBytes.coerceAtLeast(0),
                state = OfflineCacheState.QUEUED,
                createdAt = if (existingIndex >= 0) tasks[existingIndex].createdAt else now,
                updatedAt = now,
                lastProgressAt = now
            )
            if (existingIndex >= 0) tasks[existingIndex] = task else tasks += task
            writeTasks(tasks)
            publishStatuses(tasks)
            true
        }
    }

    suspend fun retryFailed(sourceType: VideoSourceType): Int = withContext(Dispatchers.IO) {
        queueMutex.withLock {
            val now = System.currentTimeMillis()
            val tasks = readTasks().toMutableList()
            var restored = 0
            tasks.indices.forEach { index ->
                val task = tasks[index]
                if (task.sourceType == sourceType && task.state == OfflineCacheState.FAILED) {
                    tasks[index] = task.copy(
                        downloadId = null,
                        customDownload = false,
                        parallelDisabled = false,
                        state = OfflineCacheState.QUEUED,
                        attempts = 0,
                        updatedAt = now,
                        lastProgressAt = now,
                        transferStartedAt = 0,
                        transferStartBytes = 0,
                        nextAttemptAt = 0,
                        message = "账号已重新连接，正在恢复缓存"
                    )
                    restored++
                }
            }
            if (restored > 0) {
                writeTasks(tasks)
                publishStatuses(tasks)
            }
            reconcileLocked()
            restored
        }
    }

    /**
     * Re-resolve unfinished transfers after a provider changes its media route. A partial
     * original file cannot be resumed safely against a transcoded representation; completed
     * offline files are stored separately and remain untouched.
     */
    suspend fun restartIncomplete(sourceType: VideoSourceType): Int = withContext(Dispatchers.IO) {
        queueMutex.withLock {
            val now = System.currentTimeMillis()
            val tasks = readTasks().toMutableList()
            var restarted = 0
            tasks.indices.forEach { index ->
                val task = tasks[index]
                if (task.sourceType != sourceType) return@forEach
                quarkJobs.remove(task.videoUri)?.cancel()
                task.downloadId?.let { runCatching { downloadManager.remove(it) } }
                deleteIncompleteDestination(task.path)
                tasks[index] = task.copy(
                    downloadId = null,
                    customDownload = false,
                    parallelDisabled = false,
                    state = OfflineCacheState.QUEUED,
                    downloadedBytes = 0,
                    totalBytes = 0,
                    attempts = 0,
                    updatedAt = now,
                    lastProgressAt = now,
                    transferStartedAt = 0,
                    transferStartBytes = 0,
                    nextAttemptAt = 0,
                    message = "下载线路已优化，正在重新开始缓存"
                )
                restarted++
            }
            if (restarted > 0) {
                writeTasks(tasks)
                publishStatuses(tasks)
                reconcileLocked()
            }
            restarted
        }
    }

    suspend fun setMaxConcurrentDownloads(value: Int) = withContext(Dispatchers.IO) {
        require(value in ALLOWED_CONCURRENCY) { "不支持的缓存并发数：$value" }
        queueMutex.withLock {
            preferences.edit().putInt(KEY_CONCURRENCY, value).commit()
            _maxConcurrentDownloads.value = value
            reconcileLocked()
        }
    }

    suspend fun cancel(videoUri: String) = withContext(Dispatchers.IO) {
        queueMutex.withLock {
            val tasks = readTasks().toMutableList()
            val task = tasks.firstOrNull { it.videoUri == videoUri } ?: return@withLock
            quarkJobs.remove(videoUri)?.cancel()
            task.downloadId?.let { runCatching { downloadManager.remove(it) } }
            deleteIncompleteDestination(task.path)
            tasks.removeAll { it.videoUri == videoUri }
            writeTasks(tasks)
            publishStatuses(tasks)
            reconcileLocked()
        }
    }

    suspend fun cancelAll(videoUris: Collection<String>): Int = withContext(Dispatchers.IO) {
        queueMutex.withLock {
            val targets = videoUris.toSet()
            if (targets.isEmpty()) return@withLock 0
            val tasks = readTasks().toMutableList()
            val matches = tasks.filter { it.videoUri in targets }
            matches.forEach { task ->
                quarkJobs.remove(task.videoUri)?.cancel()
                task.downloadId?.let { runCatching { downloadManager.remove(it) } }
                deleteIncompleteDestination(task.path)
            }
            tasks.removeAll { it.videoUri in targets }
            writeTasks(tasks)
            publishStatuses(tasks)
            reconcileLocked()
            matches.size
        }
    }

    suspend fun removeCached(videoUri: String) = withContext(Dispatchers.IO) {
        cancel(videoUri)
        queueMutex.withLock {
            val completed = readCompleted()
            completedLocation(completed, videoUri)?.let(::deleteLocation)
            completed.remove(videoUri)
            writeCompleted(completed)
            publishStatuses(readTasks())
        }
    }

    suspend fun removeCachedFiles(videoUris: Collection<String>): Int =
        withContext(Dispatchers.IO) {
            val targets = videoUris.distinct()
            cancelAll(targets)
            queueMutex.withLock {
                val completed = readCompleted()
                var removed = 0
                targets.forEach { videoUri ->
                    val location = completedLocation(completed, videoUri)
                    if (location != null) {
                        deleteLocation(location)
                        completed.remove(videoUri)
                        removed++
                    }
                }
                writeCompleted(completed)
                publishStatuses(readTasks())
                removed
            }
        }

    suspend fun moveCachedFiles(
        videoUris: Collection<String>,
        destinationTreeUri: Uri,
        titles: Map<String, String>
    ): OfflineCacheMoveResult = withContext(Dispatchers.IO) {
        queueMutex.withLock {
            val destinationDirectory =
                DocumentFile.fromTreeUri(appContext, destinationTreeUri)
                    ?.takeIf { it.isDirectory && it.canWrite() }
                    ?: return@withLock OfflineCacheMoveResult(0, videoUris.size)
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
                        output.use { destination ->
                            source.copyTo(destination, DEFAULT_BUFFER_SIZE)
                        }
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
                    moved++
                } else {
                    runCatching { target.delete() }
                    failed++
                }
            }
            writeCompleted(completed)
            publishStatuses(readTasks())
            OfflineCacheMoveResult(moved, failed)
        }
    }

    private suspend fun reconcileLocked() {
        val tasks = readTasks().toMutableList()
        val completed = readCompleted()
        val now = System.currentTimeMillis()
        var changed = false
        val parallelLaunches = mutableListOf<CacheTask>()

        tasks.toList().forEach { original ->
            val index = tasks.indexOfFirst { it.videoUri == original.videoUri }
            if (index < 0) return@forEach
            if (original.customDownload) {
                if (!quarkJobs.containsKey(original.videoUri) && downloadScope != null) {
                    val resumed = original.copy(
                        updatedAt = now,
                        transferStartedAt = now,
                        transferStartBytes = original.downloadedBytes,
                        message = "正在恢复夸克并行缓存"
                    )
                    tasks[index] = resumed
                    parallelLaunches += resumed
                    changed = true
                }
                return@forEach
            }
            if (original.downloadId == null) return@forEach
            val reconciled = reconcileSystemTask(original, completed, now)
            when {
                reconciled == null -> {
                    tasks.removeAt(index)
                    changed = true
                }
                reconciled != original -> {
                    tasks[index] = reconciled
                    changed = true
                }
            }
        }

        val activeCount = tasks.count { it.downloadId != null || it.customDownload }
        val candidates = OfflineCacheQueuePolicy.selectNext(
            tasks = tasks,
            maxConcurrent = _maxConcurrentDownloads.value,
            activeCount = activeCount,
            isEligible = {
                    it.downloadId == null && !it.customDownload &&
                        it.state == OfflineCacheState.QUEUED &&
                        it.nextAttemptAt <= now
            },
            createdAt = CacheTask::createdAt
        )
        if (candidates.isNotEmpty()) {
            candidates.forEach { candidate ->
                val index = tasks.indexOfFirst { it.videoUri == candidate.videoUri }
                if (index < 0) return@forEach
                if (
                    candidate.sourceType == VideoSourceType.QUARK_TV &&
                    !candidate.parallelDisabled &&
                    downloadScope != null
                ) {
                    val accelerated = candidate.copy(
                        customDownload = true,
                        state = OfflineCacheState.DOWNLOADING,
                        attempts = candidate.attempts + 1,
                        updatedAt = now,
                        lastProgressAt = now,
                        transferStartedAt = now,
                        transferStartBytes = candidate.downloadedBytes,
                        nextAttemptAt = 0,
                        message = "夸克 3 路加速缓存准备中"
                    )
                    tasks[index] = accelerated
                    parallelLaunches += accelerated
                } else {
                    tasks[index] = submitTask(candidate, now)
                }
                changed = true
            }
        }

        if (changed) {
            writeTasks(tasks)
            writeCompleted(completed)
        }
        validateCompleted(completed)
        publishStatuses(tasks)
        parallelLaunches.distinctBy(CacheTask::videoUri).forEach(::launchQuarkDownload)
    }

    private fun reconcileSystemTask(
        task: CacheTask,
        completed: JSONObject,
        now: Long
    ): CacheTask? {
        val downloadId = task.downloadId ?: return task
        val cursor = runCatching {
            downloadManager.query(DownloadManager.Query().setFilterById(downloadId))
        }.getOrNull()
        if (cursor == null) {
            return retryOrFail(task, "系统缓存服务暂时不可用", now)
        }
        cursor.use {
            if (!it.moveToFirst()) {
                return retryOrFail(task, "系统缓存任务已失效，正在恢复", now)
            }
            val systemState = it.intColumn(DownloadManager.COLUMN_STATUS)
            val downloaded = it.longColumn(
                DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR
            ).coerceAtLeast(0)
            val total = it.longColumn(
                DownloadManager.COLUMN_TOTAL_SIZE_BYTES
            ).coerceAtLeast(0)
            val madeProgress = downloaded > task.downloadedBytes
            val progressAt = if (madeProgress) now else task.lastProgressAt

            return when (systemState) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    val file = File(task.path)
                    if (task.sourceType == VideoSourceType.QUARK_TV && file.isHlsPlaylist()) {
                        runCatching { file.delete() }
                        retryOrFail(task, "夸克线路只返回播放清单，已停止无效缓存", now)
                    } else if (file.isFile && file.length() > 0) {
                        writeCompletedEntry(
                            completed = completed,
                            videoUri = task.videoUri,
                            location = Uri.fromFile(file).toString(),
                            title = task.title.ifBlank { file.name }
                        )
                        null
                    } else {
                        retryOrFail(task, "缓存文件写入失败，正在恢复", now)
                    }
                }
                DownloadManager.STATUS_FAILED -> {
                    val reason = it.intColumn(DownloadManager.COLUMN_REASON)
                    retryOrFail(task, "缓存失败（$reason），正在重试", now)
                }
                DownloadManager.STATUS_RUNNING -> {
                    if (now - progressAt >= STALLED_DOWNLOAD_MS) {
                        runCatching { downloadManager.remove(downloadId) }
                        retryOrFail(task, "缓存长时间无进度，已自动恢复", now)
                    } else {
                        task.copy(
                            state = OfflineCacheState.DOWNLOADING,
                            downloadedBytes = downloaded,
                            totalBytes = total.takeIf { value -> value > 0 }
                                ?: task.totalBytes,
                            updatedAt = now,
                            lastProgressAt = progressAt,
                            message = null
                        )
                    }
                }
                DownloadManager.STATUS_PAUSED -> {
                    val reason = it.intColumn(DownloadManager.COLUMN_REASON)
                    val recoverableStall = reason == DownloadManager.PAUSED_UNKNOWN ||
                        reason == DownloadManager.PAUSED_WAITING_TO_RETRY
                    if (recoverableStall && now - progressAt >= STALLED_DOWNLOAD_MS) {
                        runCatching { downloadManager.remove(downloadId) }
                        retryOrFail(task, "系统缓存任务长期暂停，已自动恢复", now)
                    } else {
                        task.copy(
                            state = OfflineCacheState.QUEUED,
                            downloadedBytes = downloaded,
                            totalBytes = total.takeIf { value -> value > 0 }
                                ?: task.totalBytes,
                            updatedAt = now,
                            lastProgressAt = progressAt,
                            message = pausedMessage(reason)
                        )
                    }
                }
                DownloadManager.STATUS_PENDING -> {
                    if (now - progressAt >= STALLED_DOWNLOAD_MS) {
                        runCatching { downloadManager.remove(downloadId) }
                        retryOrFail(task, "系统任务长时间未启动，已自动恢复", now)
                    } else {
                        task.copy(
                            state = OfflineCacheState.QUEUED,
                            downloadedBytes = downloaded,
                            totalBytes = total.takeIf { value -> value > 0 }
                                ?: task.totalBytes,
                            updatedAt = now,
                            lastProgressAt = progressAt,
                            message = "等待系统缓存服务"
                        )
                    }
                }
                else -> retryOrFail(task, "系统缓存任务状态异常，已自动恢复", now)
            }
        }
    }

    private fun launchQuarkDownload(task: CacheTask) {
        val scope = downloadScope ?: return
        if (quarkJobs.containsKey(task.videoUri)) return
        val downloaded = AtomicLong(task.downloadedBytes)
        val total = AtomicLong(task.totalBytes)
        val job = scope.launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
            val reporter = launch(Dispatchers.IO) {
                while (isActive) {
                    delay(PARALLEL_PROGRESS_INTERVAL_MS)
                    persistParallelProgress(task.videoUri, downloaded.get(), total.get())
                }
            }
            try {
                val location = resolveDownload(
                    CloudDownloadIdentity(
                        sourceType = task.sourceType,
                        remoteFileId = task.remoteFileId,
                        remoteAccountId = task.remoteAccountId,
                        remotePath = task.remotePath
                    )
                )
                val size = quarkDownloader.download(
                    location = location,
                    destination = File(task.path)
                ) { current, expected ->
                    downloaded.set(current)
                    total.set(expected)
                }
                downloaded.set(size)
                total.set(size)
                persistParallelProgress(task.videoUri, size, size)
                completeParallelDownload(task.videoUri)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (unsupported: ParallelRangeUnsupportedException) {
                if (unsupported.allowSystemFallback) {
                    fallbackParallelDownload(task.videoUri, unsupported.message)
                } else {
                    retryParallelDownload(task.videoUri, unsupported.message)
                }
            } catch (error: Exception) {
                retryParallelDownload(task.videoUri, error.message)
            } finally {
                reporter.cancel()
                quarkJobs.remove(task.videoUri)
                runCatching { reconcileNow() }
            }
        }
        val previous = quarkJobs.putIfAbsent(task.videoUri, job)
        if (previous == null) job.start() else job.cancel()
    }

    private suspend fun persistParallelProgress(
        videoUri: String,
        downloadedBytes: Long,
        totalBytes: Long
    ) {
        queueMutex.withLock {
            val tasks = readTasks().toMutableList()
            val index = tasks.indexOfFirst { it.videoUri == videoUri && it.customDownload }
            if (index < 0) return@withLock
            val current = tasks[index]
            val now = System.currentTimeMillis()
            tasks[index] = current.copy(
                state = OfflineCacheState.DOWNLOADING,
                downloadedBytes = downloadedBytes.coerceAtLeast(0),
                totalBytes = when {
                    totalBytes > 0 -> totalBytes
                    totalBytes == QuarkParallelDownloader.UNKNOWN_TOTAL_BYTES -> 0
                    else -> current.totalBytes
                },
                updatedAt = now,
                lastProgressAt = if (downloadedBytes > current.downloadedBytes) {
                    now
                } else {
                    current.lastProgressAt
                },
                message = "夸克 3 路加速缓存中"
            )
            writeTasks(tasks)
            publishStatuses(tasks)
        }
    }

    private suspend fun completeParallelDownload(videoUri: String) {
        queueMutex.withLock {
            val tasks = readTasks().toMutableList()
            val index = tasks.indexOfFirst { it.videoUri == videoUri }
            if (index < 0) return@withLock
            val task = tasks[index]
            val destination = File(task.path)
            check(destination.isFile && destination.length() > 0) {
                "夸克缓存文件写入失败"
            }
            val completed = readCompleted()
            writeCompletedEntry(
                completed = completed,
                videoUri = task.videoUri,
                location = Uri.fromFile(destination).toString(),
                title = task.title.ifBlank { destination.name }
            )
            tasks.removeAt(index)
            writeTasks(tasks)
            writeCompleted(completed)
            publishStatuses(tasks)
        }
    }

    private suspend fun fallbackParallelDownload(videoUri: String, reason: String?) {
        queueMutex.withLock {
            val tasks = readTasks().toMutableList()
            val index = tasks.indexOfFirst { it.videoUri == videoUri }
            if (index < 0) return@withLock
            val current = tasks[index]
            deleteIncompleteDestination(current.path)
            val now = System.currentTimeMillis()
            tasks[index] = current.copy(
                downloadId = null,
                customDownload = false,
                parallelDisabled = true,
                state = OfflineCacheState.QUEUED,
                downloadedBytes = 0,
                totalBytes = 0,
                attempts = 0,
                updatedAt = now,
                lastProgressAt = now,
                transferStartedAt = 0,
                transferStartBytes = 0,
                nextAttemptAt = 0,
                message = "3 路加速不可用，已回退系统缓存${reason?.let { "：$it" }.orEmpty()}"
            )
            writeTasks(tasks)
            publishStatuses(tasks)
        }
    }

    private suspend fun retryParallelDownload(videoUri: String, reason: String?) {
        queueMutex.withLock {
            val tasks = readTasks().toMutableList()
            val index = tasks.indexOfFirst { it.videoUri == videoUri }
            if (index < 0) return@withLock
            val current = tasks[index]
            val now = System.currentTimeMillis()
            tasks[index] = if (current.attempts >= MAX_ATTEMPTS) {
                current.copy(
                    customDownload = false,
                    state = OfflineCacheState.FAILED,
                    updatedAt = now,
                    message = reason ?: "夸克加速缓存失败"
                )
            } else {
                current.copy(
                    customDownload = false,
                    state = OfflineCacheState.QUEUED,
                    updatedAt = now,
                    nextAttemptAt = now + retryDelay(current.attempts.coerceAtLeast(1)),
                    message = reason ?: "夸克加速缓存失败，正在断点重试"
                )
            }
            writeTasks(tasks)
            publishStatuses(tasks)
        }
    }

    private suspend fun submitTask(task: CacheTask, now: Long): CacheTask {
        val destination = File(task.path)
        destination.parentFile?.mkdirs()
        if (destination.isFile && destination.length() == 0L) destination.delete()

        return runCatching {
            val download = resolveDownload(
                CloudDownloadIdentity(
                    sourceType = task.sourceType,
                    remoteFileId = task.remoteFileId,
                    remoteAccountId = task.remoteAccountId,
                    remotePath = task.remotePath
                )
            )
            val extension = task.title.substringAfterLast('.', "mp4")
                .lowercase()
                .takeIf { it.matches(Regex("[a-z0-9]{1,8}")) }
                ?: "mp4"
            val relativePath = destination.relativeTo(
                appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                    ?: error("外部存储不可用")
            ).path
            val request = DownloadManager.Request(Uri.parse(download.url))
                .setTitle(task.title)
                .setDescription("流心播放器正在缓存${download.sourceLabel}音视频")
                .setMimeType(mediaMimeType(extension))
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
            download.requestHeaders.forEach(request::addRequestHeader)
            val downloadId = downloadManager.enqueue(request)
            task.copy(
                downloadId = downloadId,
                state = OfflineCacheState.QUEUED,
                attempts = task.attempts + 1,
                updatedAt = now,
                lastProgressAt = now,
                transferStartedAt = now,
                transferStartBytes = task.downloadedBytes,
                nextAttemptAt = 0,
                message = "等待开始缓存"
            )
        }.getOrElse { error ->
            val attempts = task.attempts + 1
            if (attempts >= MAX_ATTEMPTS) {
                task.copy(
                    downloadId = null,
                    state = OfflineCacheState.FAILED,
                    attempts = attempts,
                    updatedAt = now,
                    message = error.message ?: "无法创建缓存任务"
                )
            } else {
                task.copy(
                    downloadId = null,
                    state = OfflineCacheState.QUEUED,
                    attempts = attempts,
                    updatedAt = now,
                    nextAttemptAt = now + retryDelay(attempts),
                    message = error.message ?: "创建缓存任务失败，稍后重试"
                )
            }
        }
    }

    private fun retryOrFail(task: CacheTask, message: String, now: Long): CacheTask {
        task.downloadId?.let { runCatching { downloadManager.remove(it) } }
        val attempts = task.attempts.coerceAtLeast(1)
        return if (attempts >= MAX_ATTEMPTS) {
            task.copy(
                downloadId = null,
                state = OfflineCacheState.FAILED,
                updatedAt = now,
                message = message.removeSuffix("，正在重试")
            )
        } else {
            task.copy(
                downloadId = null,
                state = OfflineCacheState.QUEUED,
                updatedAt = now,
                nextAttemptAt = now + retryDelay(attempts),
                message = message
            )
        }
    }

    private fun publishStatuses(tasks: List<CacheTask>) {
        val result = mutableMapOf<String, OfflineCacheStatus>()
        val completed = readCompleted()
        var completedChanged = false
        completed.keys().asSequence().toList().forEach { videoUri ->
            val location = completedLocation(completed, videoUri) ?: return@forEach
            val size = locationSize(location)
            if (size > 0) {
                val dimensions = ensureCompletedDimensions(
                    completed = completed,
                    videoUri = videoUri,
                    location = location
                )
                completedChanged = completedChanged || dimensions.changed
                result[videoUri] = OfflineCacheStatus(
                    videoUri = videoUri,
                    state = OfflineCacheState.CACHED,
                    downloadedBytes = size,
                    totalBytes = size,
                    width = dimensions.width,
                    height = dimensions.height,
                    localPlaybackUri = normalizedLocation(location)
                )
            }
        }
        if (completedChanged) writeCompleted(completed)
        tasks.forEach { task ->
            val elapsedMs = (task.updatedAt - task.transferStartedAt).coerceAtLeast(0L)
            val transferred = (task.downloadedBytes - task.transferStartBytes).coerceAtLeast(0L)
            val bytesPerSecond = if (task.transferStartedAt > 0 && elapsedMs >= 1_000L) {
                (transferred * 1_000L / elapsedMs).coerceAtLeast(0L)
            } else {
                0L
            }
            result[task.videoUri] = OfflineCacheStatus(
                videoUri = task.videoUri,
                state = task.state,
                downloadedBytes = task.downloadedBytes,
                totalBytes = task.totalBytes,
                message = task.message,
                bytesPerSecond = bytesPerSecond,
                sourceLabel = task.sourceType.cloudLabel,
                updatedAt = task.updatedAt
            )
        }
        _statuses.value = result
    }

    private fun validateCompleted(completed: JSONObject = readCompleted()) {
        var changed = false
        completed.keys().asSequence().toList().forEach { videoUri ->
            val location = completedLocation(completed, videoUri)
            val size = location?.let(::locationSize) ?: 0L
            if (location == null || size <= 0) {
                completed.remove(videoUri)
                changed = true
            }
        }
        if (changed) writeCompleted(completed)
    }

    private fun loadInitialStatuses(): Map<String, OfflineCacheStatus> {
        migrateLegacyPendingDownloads()
        val tasks = readTasks()
        val result = mutableMapOf<String, OfflineCacheStatus>()
        val completed = readCompleted()
        completed.keys().forEach { videoUri ->
            val location = completedLocation(completed, videoUri)
            val size = location?.let(::locationSize) ?: 0L
            if (location != null && size > 0) {
                val dimensions = completedDimensions(completed, videoUri)
                result[videoUri] = OfflineCacheStatus(
                    videoUri,
                    OfflineCacheState.CACHED,
                    size,
                    size,
                    width = dimensions.first,
                    height = dimensions.second,
                    localPlaybackUri = normalizedLocation(location)
                )
            }
        }
        tasks.forEach { task ->
            val elapsedMs = (task.updatedAt - task.transferStartedAt).coerceAtLeast(0L)
            val transferred = (task.downloadedBytes - task.transferStartBytes).coerceAtLeast(0L)
            result[task.videoUri] = OfflineCacheStatus(
                videoUri = task.videoUri,
                state = task.state,
                downloadedBytes = task.downloadedBytes,
                totalBytes = task.totalBytes,
                message = task.message,
                bytesPerSecond = if (task.transferStartedAt > 0 && elapsedMs >= 1_000L) {
                    transferred * 1_000L / elapsedMs
                } else {
                    0L
                },
                sourceLabel = task.sourceType.cloudLabel,
                updatedAt = task.updatedAt
            )
        }
        return result
    }

    private fun migrateLegacyPendingDownloads() {
        if (preferences.getBoolean(KEY_LEGACY_MIGRATED, false)) return
        val tasks = readTasks().toMutableList()
        val legacy = readLegacyPending()
        val completed = readCompleted()
        val now = System.currentTimeMillis()
        legacy.keys().forEach { key ->
            val metadata = legacy.optJSONObject(key) ?: return@forEach
            val videoUri = metadata.optString("videoUri")
            val downloadId = key.toLongOrNull()
            val remoteFileId = videoUri.substringAfterLast('/').toLongOrNull()
            if (
                videoUri.isBlank() ||
                downloadId == null ||
                remoteFileId == null ||
                tasks.any { it.videoUri == videoUri }
            ) {
                return@forEach
            }
            val completedLocation = completedLocation(completed, videoUri)
            if (completedLocation != null && locationSize(completedLocation) > 0) {
                runCatching { downloadManager.remove(downloadId) }
                return@forEach
            }
            tasks += CacheTask(
                videoUri = videoUri,
                sourceType = VideoSourceType.BAIDU_NETDISK,
                remoteFileId = remoteFileId,
                title = metadata.optString("title").ifBlank { "百度网盘视频.mp4" },
                path = metadata.optString("path"),
                state = OfflineCacheState.QUEUED,
                downloadId = downloadId,
                attempts = 1,
                createdAt = now,
                updatedAt = now,
                lastProgressAt = now,
                message = "正在恢复旧缓存任务"
            )
        }
        writeTasks(tasks)
        preferences.edit()
            .putString(KEY_LEGACY_PENDING, "{}")
            .putBoolean(KEY_LEGACY_MIGRATED, true)
            .commit()
    }

    private fun cacheDestination(video: VideoItem): File {
        val extension = video.title.substringAfterLast('.', "mp4")
            .lowercase()
            .takeIf { it.matches(Regex("[a-z0-9]{1,8}")) }
            ?: "mp4"
        val safeTitle = video.title.substringBeforeLast('.', video.title)
            .replace(Regex("[^\\p{L}\\p{N}._-]+"), "_")
            .take(60)
            .ifBlank { "video" }
        val key = MessageDigest.getInstance("SHA-256")
            .digest(video.uri.toByteArray(Charsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        val fileName = "${key}_${safeTitle}.$extension"
        return File(
            appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES),
            "$CACHE_DIRECTORY/$fileName"
        )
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
        val dimensions = probeVideoDimensions(location)
        completed.put(
            videoUri,
            JSONObject()
                .put("location", location)
                .put("title", title)
                .put("cachedAt", System.currentTimeMillis())
                .put("width", dimensions.first)
                .put("height", dimensions.second)
                .put("metadataChecked", true)
        )
    }

    private fun completedDimensions(
        completed: JSONObject,
        videoUri: String
    ): Pair<Int, Int> {
        val value = completed.optJSONObject(videoUri) ?: return 0 to 0
        return value.optInt("width", 0) to value.optInt("height", 0)
    }

    private fun ensureCompletedDimensions(
        completed: JSONObject,
        videoUri: String,
        location: String
    ): CachedDimensions {
        val current = completed.optJSONObject(videoUri)
        val storedWidth = current?.optInt("width", 0) ?: 0
        val storedHeight = current?.optInt("height", 0) ?: 0
        if (
            (storedWidth > 0 && storedHeight > 0) ||
            current?.optBoolean("metadataChecked", false) == true
        ) {
            return CachedDimensions(storedWidth, storedHeight, false)
        }
        val dimensions = probeVideoDimensions(location)
        val updated = current ?: JSONObject()
            .put("location", location)
            .put(
                "title",
                Uri.parse(location).lastPathSegment ?: "缓存视频"
            )
            .put("cachedAt", System.currentTimeMillis())
        updated.put("width", dimensions.first)
            .put("height", dimensions.second)
            .put("metadataChecked", true)
        completed.put(videoUri, updated)
        return CachedDimensions(dimensions.first, dimensions.second, true)
    }

    private fun probeVideoDimensions(location: String): Pair<Int, Int> {
        val retriever = MediaMetadataRetriever()
        return try {
            val uri = Uri.parse(normalizedLocation(location))
            if (uri.scheme.isNullOrBlank()) {
                retriever.setDataSource(location)
            } else {
                retriever.setDataSource(appContext, uri)
            }
            var width = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
            )?.toIntOrNull() ?: 0
            var height = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
            )?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
            )?.toIntOrNull() ?: 0
            if (rotation == 90 || rotation == 270) {
                val originalWidth = width
                width = height
                height = originalWidth
            }
            width to height
        } catch (_: Exception) {
            0 to 0
        } finally {
            runCatching { retriever.release() }
        }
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

    private fun deleteIncompleteDestination(path: String) {
        if (path.isBlank()) return
        val file = File(path)
        if (file.isFile) runCatching { file.delete() }
        runCatching { QuarkParallelDownloader.deleteArtifacts(file) }
    }

    private fun File.isHlsPlaylist(): Boolean = isFile && runCatching {
        inputStream().buffered().use { input ->
            val signature = ByteArray(HLS_SIGNATURE.size)
            input.read(signature) == signature.size && signature.contentEquals(HLS_SIGNATURE)
        }
    }.getOrDefault(false)

    private fun createUniqueFile(directory: DocumentFile, title: String): DocumentFile? {
        val safeTitle = title.replace(Regex("[\\\\/:*?\"<>|]+"), "_").ifBlank {
            "缓存视频.mp4"
        }
        val base = safeTitle.substringBeforeLast('.', safeTitle)
        val extension = safeTitle.substringAfterLast('.', "")
        val mimeType = mediaMimeType(extension.lowercase())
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

    private fun readTasks(): List<CacheTask> {
        val array = runCatching {
            JSONArray(preferences.getString(KEY_TASKS, "[]") ?: "[]")
        }.getOrDefault(JSONArray())
        return buildList {
            for (index in 0 until array.length()) {
                array.optJSONObject(index)?.toCacheTask()?.let(::add)
            }
        }.distinctBy(CacheTask::videoUri)
    }

    private fun writeTasks(tasks: List<CacheTask>) {
        val array = JSONArray()
        tasks.forEach { array.put(it.toJson()) }
        preferences.edit().putString(KEY_TASKS, array.toString()).commit()
    }

    private fun readLegacyPending(): JSONObject = runCatching {
        JSONObject(preferences.getString(KEY_LEGACY_PENDING, "{}") ?: "{}")
    }.getOrDefault(JSONObject())

    private fun readCompleted(): JSONObject = runCatching {
        JSONObject(preferences.getString(KEY_COMPLETED, "{}") ?: "{}")
    }.getOrDefault(JSONObject())

    private fun writeCompleted(value: JSONObject) {
        preferences.edit().putString(KEY_COMPLETED, value.toString()).commit()
    }

    private fun readConcurrency(): Int =
        preferences.getInt(KEY_CONCURRENCY, DEFAULT_CONCURRENCY)
            .takeIf { it in ALLOWED_CONCURRENCY }
            ?: DEFAULT_CONCURRENCY

    private fun mediaMimeType(extension: String): String = when (extension) {
        "ts", "m2ts" -> "video/mp2t"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "ogg", "oga", "opus" -> "audio/ogg"
        "amr" -> "audio/amr"
        "ac3" -> "audio/ac3"
        "ec3" -> "audio/eac3"
        else -> "video/mp4"
    }

    private fun Cursor.intColumn(name: String): Int =
        getInt(getColumnIndexOrThrow(name))

    private fun Cursor.longColumn(name: String): Long =
        getLong(getColumnIndexOrThrow(name))

    private fun pausedMessage(reason: Int): String = when (reason) {
        DownloadManager.PAUSED_WAITING_TO_RETRY -> "网络异常，等待系统重试"
        DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "等待网络连接"
        DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "等待 Wi-Fi 连接"
        else -> "缓存已暂停（$reason）"
    }

    private fun retryDelay(attempts: Int): Long =
        (BASE_RETRY_DELAY_MS * (1L shl (attempts - 1).coerceIn(0, 4)))
            .coerceAtMost(MAX_RETRY_DELAY_MS)

    private data class CachedDimensions(
        val width: Int,
        val height: Int,
        val changed: Boolean
    )

    private data class CacheTask(
        val videoUri: String,
        val sourceType: VideoSourceType = VideoSourceType.BAIDU_NETDISK,
        val remoteFileId: Long? = null,
        val remoteAccountId: String? = null,
        val remotePath: String? = null,
        val title: String,
        val path: String,
        val totalBytes: Long = 0,
        val downloadedBytes: Long = 0,
        val state: OfflineCacheState = OfflineCacheState.QUEUED,
        val downloadId: Long? = null,
        val customDownload: Boolean = false,
        val parallelDisabled: Boolean = false,
        val attempts: Int = 0,
        val createdAt: Long,
        val updatedAt: Long,
        val lastProgressAt: Long,
        val transferStartedAt: Long = 0,
        val transferStartBytes: Long = 0,
        val nextAttemptAt: Long = 0,
        val message: String? = null
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("videoUri", videoUri)
            .put("sourceType", sourceType.name)
            .put("remoteFileId", remoteFileId ?: 0)
            .put("remoteAccountId", remoteAccountId ?: "")
            .put("remotePath", remotePath ?: "")
            .put("title", title)
            .put("path", path)
            .put("totalBytes", totalBytes)
            .put("downloadedBytes", downloadedBytes)
            .put("state", state.name)
            .put("downloadId", downloadId ?: 0)
            .put("customDownload", customDownload)
            .put("parallelDisabled", parallelDisabled)
            .put("attempts", attempts)
            .put("createdAt", createdAt)
            .put("updatedAt", updatedAt)
            .put("lastProgressAt", lastProgressAt)
            .put("transferStartedAt", transferStartedAt)
            .put("transferStartBytes", transferStartBytes)
            .put("nextAttemptAt", nextAttemptAt)
            .put("message", message ?: "")
    }

    private fun JSONObject.toCacheTask(): CacheTask? {
        val videoUri = optString("videoUri")
        val remoteFileId = optLong("remoteFileId", 0)
            .takeIf { it > 0 }
        val sourceType = runCatching {
            VideoSourceType.valueOf(optString("sourceType", VideoSourceType.BAIDU_NETDISK.name))
        }.getOrDefault(VideoSourceType.BAIDU_NETDISK)
        val remoteAccountId = optString("remoteAccountId").takeIf(String::isNotBlank)
        val remotePath = optString("remotePath").takeIf(String::isNotBlank)
        if (videoUri.isBlank()) return null
        if (sourceType == VideoSourceType.BAIDU_NETDISK && remoteFileId == null) return null
        if (
            sourceType.isWebDav &&
            (remoteAccountId == null || remotePath == null)
        ) return null
        val now = System.currentTimeMillis()
        return CacheTask(
            videoUri = videoUri,
            sourceType = sourceType,
            remoteFileId = remoteFileId,
            remoteAccountId = remoteAccountId,
            remotePath = remotePath,
            title = optString("title").ifBlank { "百度网盘视频.mp4" },
            path = optString("path"),
            totalBytes = optLong("totalBytes", 0).coerceAtLeast(0),
            downloadedBytes = optLong("downloadedBytes", 0).coerceAtLeast(0),
            state = runCatching {
                OfflineCacheState.valueOf(optString("state"))
            }.getOrDefault(OfflineCacheState.QUEUED),
            downloadId = optLong("downloadId", 0).takeIf { it > 0 },
            customDownload = optBoolean("customDownload", false),
            parallelDisabled = optBoolean("parallelDisabled", false),
            attempts = optInt("attempts", 0).coerceAtLeast(0),
            createdAt = optLong("createdAt", now),
            updatedAt = optLong("updatedAt", now),
            lastProgressAt = optLong("lastProgressAt", now),
            transferStartedAt = optLong("transferStartedAt", 0),
            transferStartBytes = optLong("transferStartBytes", 0).coerceAtLeast(0),
            nextAttemptAt = optLong("nextAttemptAt", 0),
            message = optString("message").takeIf(String::isNotBlank)
        )
    }

    companion object {
        val ALLOWED_CONCURRENCY = listOf(1, 3, 5, 10, 15, 20)

        private val GLOBAL_QUEUE_MUTEX = Mutex()
        private const val PREFERENCES = "sweet_video_offline_cache"
        private const val KEY_TASKS = "cache_tasks_v2"
        private const val KEY_LEGACY_PENDING = "pending_downloads"
        private const val KEY_LEGACY_MIGRATED = "pending_downloads_migrated_v2"
        private const val KEY_COMPLETED = "completed_files"
        private const val KEY_CONCURRENCY = "max_concurrent_downloads"
        private const val CACHE_DIRECTORY = "SweetVideoOffline"
        private const val DEFAULT_CONCURRENCY = 3
        private const val MAX_ATTEMPTS = 4
        private const val MONITOR_INTERVAL_MS = 1_000L
        private const val PARALLEL_PROGRESS_INTERVAL_MS = 750L
        private val HLS_SIGNATURE = "#EXTM3U".toByteArray(Charsets.US_ASCII)
        private const val STALLED_DOWNLOAD_MS = 15 * 60_000L
        private const val BASE_RETRY_DELAY_MS = 5_000L
        private const val MAX_RETRY_DELAY_MS = 60_000L
    }
}
