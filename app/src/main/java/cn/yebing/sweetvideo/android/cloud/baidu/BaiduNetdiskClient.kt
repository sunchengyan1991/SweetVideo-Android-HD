package cn.yebing.sweetvideo.android.cloud.baidu

import android.media.MediaMetadataRetriever
import cn.yebing.sweetvideo.android.BuildConfig
import cn.yebing.sweetvideo.android.model.normalizeResolutionTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

class BaiduNetdiskClient(
    private val sessionStore: BaiduSessionStore
) {
    val isConfigured: Boolean
        get() = BuildConfig.BAIDU_APP_KEY.isNotBlank()

    val hasUsableSession: Boolean
        get() = sessionStore.read()?.isUsable == true

    fun authorizationUrl(scanLogin: Boolean = false): String {
        val parameters = linkedMapOf(
            "response_type" to "token",
            "client_id" to BuildConfig.BAIDU_APP_KEY,
            "redirect_uri" to BuildConfig.BAIDU_REDIRECT_URI,
            "scope" to "basic,netdisk",
            "force_login" to "1"
        )
        if (scanLogin) {
            parameters += linkedMapOf(
                "display" to "tv",
                "qrcode" to "1",
                "qrloginfrom" to "tv",
                "qrcodeW" to "260",
                "qrcodeH" to "260",
                "userReg" to "1",
                "appName" to "流心播放器",
                "appTip" to "请使用百度网盘 App 扫码授权"
            )
        } else {
            parameters["display"] = "mobile"
        }
        return "$AUTHORIZE_ENDPOINT?${parameters.toQuery()}"
    }

    fun acceptAuthorizationRedirect(url: String): Boolean {
        val fragment = runCatching { URI(url).rawFragment }.getOrNull()
            ?: url.substringAfter('#', "")
        if (fragment.isBlank()) return false
        val values = fragment.split('&').mapNotNull { part ->
            val index = part.indexOf('=')
            if (index <= 0) null else part.substring(0, index) to
                java.net.URLDecoder.decode(part.substring(index + 1), Charsets.UTF_8.name())
        }.toMap()
        val token = values["access_token"].orEmpty()
        if (token.isBlank()) return false
        val expiresIn = values["expires_in"]?.toLongOrNull() ?: 2_592_000L
        sessionStore.write(
            BaiduSession(
                accessToken = token,
                expiresAt = System.currentTimeMillis() + expiresIn * 1000L
            )
        )
        return true
    }

    fun signOut() = sessionStore.clear()

    suspend fun listDirectory(
        path: String,
        start: Int = 0,
        limit: Int = 200
    ): BaiduFilePage = withContext(Dispatchers.IO) {
        val result = mutableListOf<BaiduCloudFile>()
        var offset = start
        var pageCount = 0
        var hasMore: Boolean
        do {
            val json = requestJson(
                LIST_ENDPOINT,
                linkedMapOf(
                    "method" to "list",
                    "dir" to path,
                    "start" to offset.toString(),
                    "limit" to limit.toString(),
                    "web" to "1",
                    "folder" to "0",
                    "order" to "name",
                    "desc" to "0",
                    "showempty" to "0"
                )
            )
            val values = json.optJSONArray("list") ?: JSONArray()
            val files = buildList {
                for (index in 0 until values.length()) {
                    values.optJSONObject(index)?.toCloudFile()?.let(::add)
                }
            }
            result += files
            offset += files.size
            pageCount++
            hasMore = (json.optInt("has_more", 0) == 1 || files.size >= limit) &&
                files.isNotEmpty() &&
                pageCount < MAX_LIST_PAGES
        } while (hasMore)
        BaiduFilePage(
            files = result,
            hasMore = hasMore
        )
    }

    suspend fun resolvePlaybackUrl(fileId: Long): String = withContext(Dispatchers.IO) {
        val json = requestJson(
            METADATA_ENDPOINT,
            linkedMapOf(
                "method" to "filemetas",
                "fsids" to JSONArray().put(fileId).toString(),
                "dlink" to "1",
                "thumb" to "1",
                "extra" to "1"
            )
        )
        val info = json.optJSONArray("list")?.optJSONObject(0)
            ?: throw BaiduApiException(-1, "未能获取网盘音视频播放地址")
        val dlink = info.optString("dlink")
        if (dlink.isBlank()) throw BaiduApiException(-1, "该网盘音视频暂时不能在线播放")
        val token = requiredSession().accessToken
        if (dlink.contains("access_token=")) dlink
        else "$dlink${if ('?' in dlink) '&' else '?'}access_token=${encode(token)}"
    }

    suspend fun loadVideoMetadata(
        fileIds: Collection<Long>
    ): Map<Long, BaiduVideoMetadata> = withContext(Dispatchers.IO) {
        val result = mutableMapOf<Long, BaiduVideoMetadata>()
        fileIds.asSequence()
            .filter { it > 0 }
            .distinct()
            .chunked(MAX_METADATA_BATCH)
            .forEach { batch ->
                val fsids = JSONArray().apply { batch.forEach { put(it) } }
                val json = requestJson(
                    METADATA_ENDPOINT,
                    linkedMapOf(
                        "method" to "filemetas",
                        "fsids" to fsids.toString(),
                        "dlink" to "1",
                        "thumb" to "1",
                        "extra" to "1"
                    )
                )
                val values = json.optJSONArray("list") ?: JSONArray()
                for (index in 0 until values.length()) {
                    val metadata = values.optJSONObject(index)?.toVideoMetadata() ?: continue
                    if (metadata.fsId > 0) result[metadata.fsId] = metadata
                }
            }
        result
    }

    suspend fun probeVideoMetadata(
        fileId: Long,
        providedUrl: String? = null
    ): BaiduVideoMetadata? =
        withContext(Dispatchers.IO) {
            if (fileId <= 0) return@withContext null
            val playbackUrl = providedUrl
                ?.takeIf(String::isNotBlank)
                ?.let(::authenticatedDownloadUrl)
                ?: resolvePlaybackUrl(fileId)
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(
                    playbackUrl,
                    mapOf("User-Agent" to USER_AGENT)
                )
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
                BaiduVideoMetadata(
                    fsId = fileId,
                    durationMs = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_DURATION
                    )?.toLongOrNull() ?: 0,
                    width = width,
                    height = height
                ).takeIf {
                    it.durationMs > 0 || (it.width > 0 && it.height > 0)
                }
            } finally {
                runCatching { retriever.release() }
            }
        }

    private fun requestJson(
        endpoint: String,
        parameters: LinkedHashMap<String, String>
    ): JSONObject {
        val requestAccessToken = requiredSession().accessToken
        parameters["access_token"] = requestAccessToken
        val connection = URL("$endpoint?${parameters.toQuery()}").openConnection()
            as HttpURLConnection
        return try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 15_000
            connection.readTimeout = 25_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
            val json = runCatching { JSONObject(body) }
                .getOrElse {
                    if (isBaiduAuthorizationFailure(errno = 0, httpCode = code)) {
                        sessionStore.clearIfAccessTokenMatches(requestAccessToken)
                    }
                    throw BaiduApiException(code, "百度网盘返回了无法识别的数据")
                }
            val errno = json.optInt("errno", 0)
            if (code !in 200..299 || errno != 0) {
                if (isBaiduAuthorizationFailure(errno, code)) {
                    sessionStore.clearIfAccessTokenMatches(requestAccessToken)
                }
                throw BaiduApiException(errno.takeIf { it != 0 } ?: code, errorMessage(errno))
            }
            json
        } finally {
            connection.disconnect()
        }
    }

    private fun requiredSession(): BaiduSession =
        sessionStore.read()?.takeIf(BaiduSession::isUsable)
            ?: throw BaiduApiException(111, "百度网盘授权已过期，请重新登录")

    private fun JSONObject.toCloudFile(): BaiduCloudFile {
        val metadata = toVideoMetadata()
        val thumbs = optJSONObject("thumbs")
        return BaiduCloudFile(
            fsId = optLong("fs_id"),
            path = optString("path"),
            name = optString("server_filename").ifBlank {
                optString("path").substringAfterLast('/')
            },
            isDirectory = optInt("isdir", 0) == 1,
            sizeBytes = optLong("size", 0),
            durationMs = metadata.durationMs,
            width = metadata.width,
            height = metadata.height,
            thumbnailUrl = sequenceOf("url3", "url2", "url1")
                .mapNotNull { key -> thumbs?.optString(key)?.takeIf(String::isNotBlank) }
                .firstOrNull(),
            resolutionHint = metadata.resolutionHint
        )
    }

    private fun JSONObject.toVideoMetadata(): BaiduVideoMetadata {
        val sources = flattenedObjects()
        var width = sources.firstPositiveInt(WIDTH_KEYS)
        var height = sources.firstPositiveInt(HEIGHT_KEYS)
        val resolutionValue = sources.asSequence()
            .flatMap { source -> source.resolutionValues() }
            .firstOrNull { normalizeResolutionTag(it) != null }
        RESOLUTION_PATTERN.find(resolutionValue.orEmpty())?.let { resolution ->
            if (width <= 0) {
                width = resolution.groupValues[1].toIntOrNull() ?: 0
            }
            if (height <= 0) {
                height = resolution.groupValues[2].toIntOrNull() ?: 0
            }
        }
        val durationSeconds = sources.asSequence()
            .flatMap { source -> DURATION_KEYS.asSequence().map { source.optLong(it, 0) } }
            .firstOrNull { it > 0 }
            ?: 0
        val thumbs = optJSONObject("thumbs")
        return BaiduVideoMetadata(
            fsId = optLong("fs_id"),
            durationMs = durationSeconds * 1000L,
            width = width,
            height = height,
            thumbnailUrl = sequenceOf("url3", "url2", "url1")
                .mapNotNull { key -> thumbs?.optString(key)?.takeIf(String::isNotBlank) }
                .firstOrNull(),
            resolutionHint = resolutionValue,
            probeUrl = optString("dlink")
                .takeIf(String::isNotBlank)
                ?.let(::authenticatedDownloadUrl)
        )
    }

    private fun authenticatedDownloadUrl(dlink: String): String {
        if (dlink.contains("access_token=")) return dlink
        val token = requiredSession().accessToken
        return "$dlink${if ('?' in dlink) '&' else '?'}access_token=${encode(token)}"
    }

    private fun JSONObject.flattenedObjects(): List<JSONObject> {
        val result = mutableListOf<JSONObject>()
        fun collect(value: Any?, depth: Int) {
            if (depth > 5 || value == null || value == JSONObject.NULL) return
            when (value) {
                is JSONObject -> {
                    result += value
                    value.keys().forEach { key -> collect(value.opt(key), depth + 1) }
                }
                is JSONArray -> {
                    for (index in 0 until value.length()) {
                        collect(value.opt(index), depth + 1)
                    }
                }
                is String -> {
                    val clean = value.trim()
                    when {
                        clean.startsWith("{") -> runCatching { JSONObject(clean) }
                            .getOrNull()
                            ?.let { collect(it, depth + 1) }
                        clean.startsWith("[") -> runCatching { JSONArray(clean) }
                            .getOrNull()
                            ?.let { collect(it, depth + 1) }
                    }
                }
            }
        }
        collect(this, 0)
        return result
    }

    private fun JSONObject.resolutionValues(): Sequence<String> =
        RESOLUTION_KEYS.asSequence()
            .map { optString(it) }
            .filter(String::isNotBlank)

    private fun List<JSONObject>.firstPositiveInt(keys: Set<String>): Int =
        asSequence()
            .flatMap { source -> keys.asSequence().map { source.optInt(it, 0) } }
            .firstOrNull { it > 0 }
            ?: 0

    private fun errorMessage(errno: Int): String = when (errno) {
        6, 110, 111, -6 -> "百度网盘授权已过期，请重新登录"
        -7, 31066 -> "当前目录不存在或已被移动"
        31034 -> "请求过于频繁，请稍后再试"
        31045 -> "百度网盘音视频暂时无法生成播放地址"
        else -> "百度网盘请求失败（$errno）"
    }

    private fun Map<String, String>.toQuery(): String =
        entries.joinToString("&") { "${encode(it.key)}=${encode(it.value)}" }

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())

    companion object {
        const val USER_AGENT = "pan.baidu.com"
        private const val AUTHORIZE_ENDPOINT =
            "https://openapi.baidu.com/oauth/2.0/authorize"
        private const val LIST_ENDPOINT =
            "https://pan.baidu.com/rest/2.0/xpan/file"
        private const val METADATA_ENDPOINT =
            "https://pan.baidu.com/rest/2.0/xpan/multimedia"
        private const val MAX_LIST_PAGES = 25
        private const val MAX_METADATA_BATCH = 100
        private val RESOLUTION_PATTERN = Regex("""(\d{2,5})\s*[xX×*]\s*(\d{2,5})""")
        private val WIDTH_KEYS = setOf(
            "width", "video_width", "display_width", "coded_width"
        )
        private val HEIGHT_KEYS = setOf(
            "height", "video_height", "display_height", "coded_height"
        )
        private val DURATION_KEYS = setOf(
            "duration", "video_duration", "duration_seconds"
        )
        private val RESOLUTION_KEYS = setOf(
            "resolution", "video_resolution", "dimension", "dimensions",
            "definition", "quality", "clarity", "video_size"
        )
    }
}
