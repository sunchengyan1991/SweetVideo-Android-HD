package cn.yebing.sweetvideo.android.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

internal data class HttpByteRange(val start: Long, val endInclusive: Long) {
    val length: Long get() = endInclusive - start + 1
}

internal object QuarkRangePlan {
    fun create(totalBytes: Long, requestedSegments: Int): List<HttpByteRange> {
        require(totalBytes > 0) { "文件大小必须大于 0" }
        val segments = requestedSegments.coerceIn(1, totalBytes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        val baseSize = totalBytes / segments
        val remainder = totalBytes % segments
        var start = 0L
        return buildList(segments) {
            repeat(segments) { index ->
                val size = baseSize + if (index < remainder) 1 else 0
                add(HttpByteRange(start, start + size - 1))
                start += size
            }
        }
    }

    fun totalFromContentRange(value: String?): Long? = value
        ?.substringAfterLast('/', "")
        ?.takeIf { it != "*" }
        ?.toLongOrNull()
        ?.takeIf { it > 0 }

    fun isHlsUrl(value: String): Boolean = value
        .substringBefore('?')
        .substringBefore('#')
        .endsWith(".m3u8", ignoreCase = true)
}

internal data class QuarkHlsPlaylist(val segmentUris: List<String>) {
    companion object {
        fun parse(value: String): QuarkHlsPlaylist {
            val lines = value.lineSequence().map(String::trim).filter(String::isNotBlank).toList()
            require(lines.firstOrNull() == "#EXTM3U") { "夸克 HLS 清单格式无效" }
            require(lines.none { it.startsWith("#EXT-X-KEY:") && !it.contains("METHOD=NONE") }) {
                "暂不支持加密的夸克 HLS 缓存"
            }
            require(lines.none { it.startsWith("#EXT-X-BYTERANGE:") }) {
                "暂不支持分段字节范围的夸克 HLS 缓存"
            }
            require(lines.none { it.startsWith("#EXT-X-MAP:") }) {
                "暂不支持初始化分片的夸克 HLS 缓存"
            }
            val segments = lines.filterNot { it.startsWith('#') }
            require(segments.isNotEmpty()) { "夸克 HLS 清单没有视频分片" }
            return QuarkHlsPlaylist(segments)
        }
    }
}

internal class ParallelRangeUnsupportedException(
    message: String,
    val allowSystemFallback: Boolean = true
) : Exception(message)

/**
 * Some Quark direct-file routes support byte ranges while Android DownloadManager uses one
 * connection. Download three non-overlapping ranges in parallel when the resolved route proves
 * that capability. HLS playlists and non-range routes are rejected before writing data and fall
 * back to DownloadManager.
 */
internal class QuarkParallelDownloader(
    private val client: OkHttpClient = defaultClient()
) {
    suspend fun download(
        location: CloudDownloadLocation,
        destination: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        val totalBytes = try {
            probeRangeSupport(location)
        } catch (unsupported: ParallelRangeUnsupportedException) {
            if (QuarkRangePlan.isHlsUrl(location.url)) {
                return@withContext downloadHls(location, destination, onProgress)
            }
            throw unsupported
        }
        if (totalBytes < MIN_PARALLEL_BYTES && QuarkRangePlan.isHlsUrl(location.url)) {
            return@withContext downloadHls(location, destination, onProgress)
        } else if (totalBytes < MIN_PARALLEL_BYTES) {
            throw ParallelRangeUnsupportedException("文件较小，使用系统缓存更合适")
        }
        downloadRanges(location, destination, totalBytes, onProgress)
    }

    private suspend fun downloadRanges(
        location: CloudDownloadLocation,
        destination: File,
        totalBytes: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Long {
        destination.parentFile?.mkdirs()
        val ranges = QuarkRangePlan.create(totalBytes, SEGMENT_COUNT)
        val parts = ranges.indices.map { index -> partFile(destination, index) }
        parts.zip(ranges).forEach { (part, range) ->
            if (part.length() > range.length) part.delete()
        }
        val downloaded = AtomicLong(
            parts.zip(ranges).sumOf { (part, range) -> part.length().coerceAtMost(range.length) }
        )
        onProgress(downloaded.get(), totalBytes)

        coroutineScope {
            ranges.mapIndexed { index, range ->
                async(Dispatchers.IO) {
                    downloadRange(
                        location = location,
                        range = range,
                        part = parts[index],
                        downloaded = downloaded,
                        totalBytes = totalBytes,
                        onProgress = onProgress
                    )
                }
            }.awaitAll()
        }

        val temporary = File(destination.parentFile, "${destination.name}.quark.merge")
        if (temporary.exists()) temporary.delete()
        FileOutputStream(temporary).buffered(MERGE_BUFFER_BYTES).use { output ->
            parts.forEach { part -> part.inputStream().buffered(MERGE_BUFFER_BYTES).use { it.copyTo(output) } }
        }
        check(temporary.length() == totalBytes) {
            "夸克分段合并大小异常：${temporary.length()}/$totalBytes"
        }
        if (destination.exists()) destination.delete()
        check(temporary.renameTo(destination)) { "无法保存夸克缓存文件" }
        parts.forEach { it.delete() }
        onProgress(totalBytes, totalBytes)
        return totalBytes
    }

    private suspend fun downloadHls(
        location: CloudDownloadLocation,
        destination: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Long = coroutineScope {
        val playlistText = withResponse(location.url, location) { response ->
            if (!response.isSuccessful) error("夸克 HLS 清单请求失败（HTTP ${response.code}）")
            response.body?.string() ?: error("夸克 HLS 清单为空")
        }
        val playlist = QuarkHlsPlaylist.parse(playlistText)
        val baseUrl = location.url.toHttpUrl()
        val partsDirectory = hlsPartsDirectory(destination)
        val identity = hlsResumeIdentity(baseUrl.toString(), playlist.segmentUris)
        val identityFile = File(partsDirectory, HLS_IDENTITY_FILE)
        if (identityFile.takeIf(File::isFile)?.readText() != identity) {
            partsDirectory.takeIf(File::exists)?.deleteRecursively()
        }
        partsDirectory.mkdirs()
        identityFile.writeText(identity)
        val completedParts = playlist.segmentUris.indices.map { index ->
            File(partsDirectory, "%05d.done".format(index))
        }
        partsDirectory.listFiles { file -> file.name.endsWith(".partial") }
            ?.forEach(File::delete)
        val downloaded = AtomicLong(completedParts.sumOf { it.length().coerceAtLeast(0) })
        onProgress(downloaded.get(), UNKNOWN_TOTAL_BYTES)
        val semaphore = Semaphore(HLS_CONCURRENCY)
        playlist.segmentUris.mapIndexed { index, segmentUri ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val completed = completedParts[index]
                    if (completed.isFile && completed.length() > 0) return@withPermit
                    val resolved = baseUrl.resolve(segmentUri)
                        ?: error("夸克 HLS 分片地址无效")
                    val partial = File(partsDirectory, "%05d.partial".format(index))
                    if (partial.exists()) partial.delete()
                    withResponse(resolved.toString(), location) { response ->
                        if (!response.isSuccessful) {
                            error("夸克 HLS 分片请求失败（HTTP ${response.code}）")
                        }
                        val body = response.body ?: error("夸克 HLS 分片为空")
                        FileOutputStream(partial).buffered(WRITE_BUFFER_BYTES).use { output ->
                            body.byteStream().use { input ->
                                val buffer = ByteArray(WRITE_BUFFER_BYTES)
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    output.write(buffer, 0, read)
                                    onProgress(
                                        downloaded.addAndGet(read.toLong()),
                                        UNKNOWN_TOTAL_BYTES
                                    )
                                }
                            }
                        }
                    }
                    check(partial.length() > 0) { "夸克 HLS 分片写入失败" }
                    check(partial.renameTo(completed)) { "无法保存夸克 HLS 分片" }
                }
            }
        }.awaitAll()

        val temporary = File(destination.parentFile, "${destination.name}.quark.merge")
        if (temporary.exists()) temporary.delete()
        FileOutputStream(temporary).buffered(MERGE_BUFFER_BYTES).use { output ->
            completedParts.forEach { part ->
                check(part.isFile && part.length() > 0) { "夸克 HLS 分片不完整" }
                part.inputStream().buffered(MERGE_BUFFER_BYTES).use { it.copyTo(output) }
            }
        }
        check(temporary.length() > 0) { "夸克 HLS 合并文件为空" }
        if (destination.exists()) destination.delete()
        check(temporary.renameTo(destination)) { "无法保存夸克 HLS 缓存文件" }
        partsDirectory.deleteRecursively()
        onProgress(destination.length(), destination.length())
        destination.length()
    }

    private suspend fun <T> withResponse(
        url: String,
        location: CloudDownloadLocation,
        block: suspend (Response) -> T
    ): T {
        val call = client.newCall(requestBuilder(location).url(url).build())
        val cancellation = currentCoroutineContext()[kotlinx.coroutines.Job]
            ?.invokeOnCompletion { call.cancel() }
        return try {
            call.execute().use { response -> block(response) }
        } finally {
            cancellation?.dispose()
        }
    }

    private fun hlsResumeIdentity(baseUrl: String, segmentUris: List<String>): String {
        val base = baseUrl.toHttpUrl()
        val stablePaths = segmentUris.joinToString("\n") { segment ->
            base.resolve(segment)?.encodedPath ?: segment.substringBefore('?')
        }
        return MessageDigest.getInstance("SHA-256")
            .digest(stablePaths.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    private fun probeRangeSupport(location: CloudDownloadLocation): Long {
        val request = requestBuilder(location)
            .header("Range", "bytes=0-0")
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code != 206) {
                throw ParallelRangeUnsupportedException(
                    message = "夸克线路不支持分段请求（HTTP ${response.code}）",
                    allowSystemFallback = !QuarkRangePlan.isHlsUrl(location.url)
                )
            }
            return QuarkRangePlan.totalFromContentRange(response.header("Content-Range"))
                ?: throw ParallelRangeUnsupportedException(
                    message = "夸克线路没有返回文件大小",
                    allowSystemFallback = !QuarkRangePlan.isHlsUrl(location.url)
                )
        }
    }

    private suspend fun downloadRange(
        location: CloudDownloadLocation,
        range: HttpByteRange,
        part: File,
        downloaded: AtomicLong,
        totalBytes: Long,
        onProgress: (Long, Long) -> Unit
    ) {
        val existing = part.length().coerceAtMost(range.length)
        if (existing == range.length) return
        val requestStart = range.start + existing
        val request = requestBuilder(location)
            .header("Range", "bytes=$requestStart-${range.endInclusive}")
            .build()
        val call = client.newCall(request)
        val cancellation = currentCoroutineContext()[kotlinx.coroutines.Job]
            ?.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { response ->
                if (response.code != 206) {
                    throw ParallelRangeUnsupportedException(
                        "夸克分段请求失败（HTTP ${response.code}）"
                    )
                }
                val body = response.body ?: error("夸克分段响应为空")
                FileOutputStream(part, true).buffered(WRITE_BUFFER_BYTES).use { output ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(WRITE_BUFFER_BYTES)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            val current = downloaded.addAndGet(read.toLong())
                            onProgress(current, totalBytes)
                        }
                    }
                }
            }
        } finally {
            cancellation?.dispose()
        }
        check(part.length() == range.length) {
            "夸克分段大小异常：${part.length()}/${range.length}"
        }
    }

    private fun requestBuilder(location: CloudDownloadLocation): Request.Builder {
        val builder = Request.Builder().url(location.url)
            .header("Accept-Encoding", "identity")
        location.requestHeaders.forEach { (name, value) ->
            if (!name.equals("Range", ignoreCase = true)) builder.header(name, value)
        }
        return builder
    }

    companion object {
        const val SEGMENT_COUNT = 3
        const val UNKNOWN_TOTAL_BYTES = -1L
        private const val HLS_CONCURRENCY = 8
        private const val HLS_IDENTITY_FILE = ".identity"
        private const val MIN_PARALLEL_BYTES = 6L * 1024 * 1024
        private const val WRITE_BUFFER_BYTES = 256 * 1024
        private const val MERGE_BUFFER_BYTES = 1024 * 1024

        fun partFiles(destination: File): List<File> =
            (0 until SEGMENT_COUNT).map { partFile(destination, it) } +
                File(destination.parentFile, "${destination.name}.quark.merge")

        fun deleteArtifacts(destination: File) {
            partFiles(destination).forEach { if (it.isFile) it.delete() }
            hlsPartsDirectory(destination).takeIf(File::exists)?.deleteRecursively()
        }

        private fun partFile(destination: File, index: Int): File =
            File(destination.parentFile, "${destination.name}.quark.part.$index")

        private fun hlsPartsDirectory(destination: File): File =
            File(destination.parentFile, "${destination.name}.quark.hls.parts")

        private fun defaultClient(): OkHttpClient {
            val dispatcher = Dispatcher().apply {
                maxRequests = 6
                maxRequestsPerHost = 6
            }
            return OkHttpClient.Builder()
                .dispatcher(dispatcher)
                .connectionPool(ConnectionPool(6, 3, TimeUnit.MINUTES))
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        }
    }
}
