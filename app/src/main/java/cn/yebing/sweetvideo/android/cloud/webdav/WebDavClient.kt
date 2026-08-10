package cn.yebing.sweetvideo.android.cloud.webdav

import android.media.MediaMetadataRetriever
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

class WebDavClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()
) {
    suspend fun test(account: WebDavAccount) {
        listDirectory(account, "/")
    }

    suspend fun listDirectory(
        account: WebDavAccount,
        path: String
    ): List<WebDavCloudFile> = withContext(Dispatchers.IO) {
        validateTransport(account)
        val normalizedPath = normalizeWebDavPath(path)
        try {
            var lastResponseCode = 404
            directoryRequestUrls(account, normalizedPath).forEach { url ->
                val requestBuilder = Request.Builder()
                    .url(url)
                    .method("PROPFIND", PROPFIND_BODY.toRequestBody(XML_MEDIA_TYPE))
                    .header("Depth", "1")
                    .header("User-Agent", USER_AGENT)
                account.requestHeaders.forEach(requestBuilder::header)
                httpClient.newCall(requestBuilder.build()).execute().use { response ->
                    lastResponseCode = response.code
                    if (response.code == 404) return@use
                    if (response.code == 401 || response.code == 403) {
                        throw WebDavException("WebDAV 账号或读取权限不正确")
                    }
                    if (response.code !in listOf(200, 207)) {
                        throw WebDavException("WebDAV 目录加载失败（HTTP ${response.code}）")
                    }
                    val bytes = response.body?.bytes()
                        ?: throw WebDavException("WebDAV 返回了空目录数据")
                    return@withContext parseMultiStatus(bytes, account.id, normalizedPath)
                }
            }
            throw WebDavException("WebDAV 目录加载失败（HTTP $lastResponseCode）")
        } catch (error: WebDavException) {
            throw error
        } catch (error: Exception) {
            throw WebDavException(error.message ?: "无法连接 WebDAV")
        }
    }

    suspend fun collectPlayableMedia(
        account: WebDavAccount,
        rootPath: String,
        maxDirectories: Int = 5_000
    ): List<WebDavCloudFile> {
        val queue = ArrayDeque<String>()
        val visited = mutableSetOf<String>()
        val media = mutableListOf<WebDavCloudFile>()
        queue += normalizeWebDavPath(rootPath)
        while (queue.isNotEmpty()) {
            val directory = queue.removeFirst()
            if (!visited.add(directory)) continue
            if (visited.size > maxDirectories) {
                throw WebDavException("目录过多，最多递归读取 $maxDirectories 个文件夹")
            }
            listDirectory(account, directory).forEach { item ->
                when {
                    item.isDirectory -> queue += item.path
                    item.isPlayableMedia -> media += item
                }
            }
        }
        return media.distinctBy(WebDavCloudFile::stableUri)
    }

    /**
     * Resolve OpenList's WebDAV 302 before handing a large offline transfer to
     * Android DownloadManager. This keeps the app's loopback server out of the
     * data path while the system service downloads from Aliyun's CDN.
     */
    suspend fun resolveDownloadLocation(
        account: WebDavAccount,
        path: String
    ): WebDavDownloadLocation = withContext(Dispatchers.IO) {
        validateTransport(account)
        val sourceUrl = playbackUrl(account, path)
        try {
            var fallback = WebDavDownloadLocation(
                url = sourceUrl,
                requestHeaders = account.requestHeaders + ("Accept-Encoding" to "identity"),
                isDirect = false
            )
            listOf(false, true).forEach { useRangeGet ->
                val builder = Request.Builder()
                    .url(sourceUrl)
                    .header("User-Agent", USER_AGENT)
                    .apply { account.requestHeaders.forEach(::header) }
                if (useRangeGet) builder.get().header("Range", "bytes=0-0") else builder.head()
                httpClient.newCall(builder.build()).execute().use { response ->
                    if (response.code == 401 || response.code == 403) {
                        throw WebDavException("阿里云盘读取授权已失效，请重新连接")
                    }
                    if (!useRangeGet && response.code == 405) return@use
                    if (response.code !in 200..299 && response.code !in 300..399) {
                        throw WebDavException("阿里云盘下载地址获取失败（HTTP ${response.code}）")
                    }
                    fallback = selectWebDavDownloadLocation(
                        sourceUrl = sourceUrl,
                        sourceHeaders = account.requestHeaders,
                        responseCode = response.code,
                        redirectLocation = response.header("Location")
                    )
                    if (fallback.isDirect || useRangeGet) return@withContext fallback
                }
            }
            fallback
        } catch (error: WebDavException) {
            throw error
        } catch (error: Exception) {
            throw WebDavException(error.message ?: "无法获取阿里云盘下载地址")
        }
    }

    suspend fun probeVideoMetadata(
        account: WebDavAccount,
        file: WebDavCloudFile,
        resolvedLocation: WebDavDownloadLocation? = null,
        resolvedThumbnailUrl: String? = null
    ): WebDavVideoMetadata? = withContext(Dispatchers.IO) {
        if (!file.isVideo) return@withContext null
        validateTransport(account)
        val retriever = MediaMetadataRetriever()
        try {
            val location = resolvedLocation
                ?: runCatching { resolveDownloadLocation(account, file.path) }.getOrElse {
                    WebDavDownloadLocation(
                        url = playbackUrl(account, file.path),
                        requestHeaders = account.requestHeaders,
                        isDirect = false
                    )
                }
            runCatching {
                retriever.setDataSource(
                    location.url,
                    location.requestHeaders + ("User-Agent" to USER_AGENT)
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
                WebDavVideoMetadata(
                    videoUri = file.stableUri,
                    durationMs = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_DURATION
                    )?.toLongOrNull() ?: 0,
                    width = width,
                    height = height,
                    playbackUrl = location.url,
                    requestHeaders = location.requestHeaders,
                    thumbnailUrl = resolvedThumbnailUrl
                )
            }.getOrElse {
                // A fresh direct URL is still useful for the card thumbnail and
                // immediate playback even when the platform metadata parser
                // cannot inspect this particular container.
                WebDavVideoMetadata(
                    videoUri = file.stableUri,
                    playbackUrl = location.url,
                    requestHeaders = location.requestHeaders,
                    thumbnailUrl = resolvedThumbnailUrl
                )
            }
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun playbackUrl(account: WebDavAccount, path: String): String {
        val relative = normalizeWebDavPath(path).trim('/')
            .split('/')
            .filter(String::isNotBlank)
            .joinToString("/") { segment ->
                URLEncoder.encode(segment, Charsets.UTF_8.name()).replace("+", "%20")
            }
        return account.normalizedBaseUrl + relative
    }

    internal fun directoryRequestUrls(account: WebDavAccount, path: String): List<String> {
        val url = playbackUrl(account, path)
        if (normalizeWebDavPath(path) == "/") return listOf(url)
        return listOf("${url.trimEnd('/')}/", url.trimEnd('/')).distinct()
    }

    private fun validateTransport(account: WebDavAccount) {
        if (account.normalizedBaseUrl.startsWith("http://", ignoreCase = true)) {
            val host = runCatching { URI(account.normalizedBaseUrl).host }.getOrNull()
            if (!account.allowInsecureHttp || !isLoopbackHost(host)) {
                throw WebDavException("HTTP 仅允许用于 SweetVideo 本机内置的阿里云盘服务")
            }
        }
    }

    internal fun parseMultiStatus(
        bytes: ByteArray,
        accountId: String,
        requestedPath: String
    ): List<WebDavCloudFile> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            // Android's bundled JAXP implementation throws even when XInclude
            // is being disabled, so optional parser switches must be best-effort.
            runCatching { isXIncludeAware = false }
            runCatching { isExpandEntityReferences = false }
        }
        val document = factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        val responses = document.getElementsByTagNameNS("*", "response")
        val normalizedRequested = normalizeWebDavPath(requestedPath)
        return buildList {
            for (index in 0 until responses.length) {
                val response = responses.item(index) as? Element ?: continue
                val href = response.firstText("href") ?: continue
                val decodedPath = decodeHrefPath(href)
                val relativePath = pathRelativeToDavRoot(decodedPath)
                if (relativePath == normalizedRequested) continue
                val name = relativePath.trimEnd('/').substringAfterLast('/')
                if (name.isBlank()) continue
                val isDirectory = response.getElementsByTagNameNS("*", "collection").length > 0
                add(
                    WebDavCloudFile(
                        accountId = accountId,
                        path = relativePath,
                        name = name,
                        isDirectory = isDirectory,
                        sizeBytes = response.firstText("getcontentlength")?.toLongOrNull() ?: 0,
                        contentType = response.firstText("getcontenttype")
                    )
                )
            }
        }.distinctBy(WebDavCloudFile::path).sortedWith(
            compareByDescending<WebDavCloudFile> { it.isDirectory }
                .thenBy { it.name.lowercase() }
        )
    }

    internal fun decodeHrefPath(href: String): String {
        val rawPath = runCatching { URI(href).rawPath }.getOrNull()
            ?: href.substringBefore('?').substringBefore('#')
        // URLDecoder implements HTML form semantics and normally turns '+'
        // into a space. A WebDAV href is a URL path, where an unescaped '+' is
        // a literal filename character, so protect it before percent-decoding.
        return runCatching {
            URLDecoder.decode(rawPath.replace("+", "%2B"), Charsets.UTF_8.name())
        }.getOrDefault(rawPath)
    }

    private fun pathRelativeToDavRoot(decodedPath: String): String {
        val marker = "/dav/"
        val index = decodedPath.indexOf(marker, ignoreCase = true)
        val relative = if (index >= 0) decodedPath.substring(index + marker.length) else decodedPath
        return normalizeWebDavPath(relative)
    }

    private fun Element.firstText(localName: String): String? {
        val nodes = getElementsByTagNameNS("*", localName)
        return if (nodes.length > 0) nodes.item(0).textContent?.trim()?.takeIf(String::isNotBlank) else null
    }

    companion object {
        const val USER_AGENT = "SweetVideo-Android/1.0 WebDAV"
        private val XML_MEDIA_TYPE = "application/xml; charset=utf-8".toMediaType()
        private val PROPFIND_BODY = """
            <?xml version="1.0" encoding="utf-8" ?>
            <d:propfind xmlns:d="DAV:">
              <d:prop>
                <d:resourcetype/>
                <d:getcontentlength/>
                <d:getcontenttype/>
              </d:prop>
            </d:propfind>
        """.trimIndent().toByteArray(Charsets.UTF_8)
    }
}

internal fun isLoopbackHost(host: String?): Boolean = when (host?.lowercase()) {
    "127.0.0.1", "localhost", "::1", "0:0:0:0:0:0:0:1" -> true
    else -> false
}

internal fun selectWebDavDownloadLocation(
    sourceUrl: String,
    sourceHeaders: Map<String, String>,
    responseCode: Int,
    redirectLocation: String?
): WebDavDownloadLocation {
    val directUrl = if (responseCode in 300..399 && !redirectLocation.isNullOrBlank()) {
        runCatching { URI(sourceUrl).resolve(redirectLocation).toString() }
            .getOrNull()
            ?.takeIf { value ->
                runCatching {
                    val uri = URI(value)
                    uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
                }.getOrDefault(false)
            }
    } else {
        null
    }
    return if (directUrl != null) {
        WebDavDownloadLocation(
            url = directUrl,
            requestHeaders = mapOf("Accept-Encoding" to "identity"),
            isDirect = true
        )
    } else {
        WebDavDownloadLocation(
            url = sourceUrl,
            requestHeaders = sourceHeaders + ("Accept-Encoding" to "identity"),
            isDirect = false
        )
    }
}
