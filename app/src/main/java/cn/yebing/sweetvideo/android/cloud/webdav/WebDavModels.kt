package cn.yebing.sweetvideo.android.cloud.webdav

import cn.yebing.sweetvideo.android.model.VideoSourceType
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

data class WebDavAccount(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val baseUrl: String,
    val username: String,
    val password: String,
    val allowInsecureHttp: Boolean = false
) {
    val normalizedBaseUrl: String
        get() = normalizeWebDavBaseUrl(baseUrl)

    val requestHeaders: Map<String, String>
        get() = basicAuthHeaders(username, password)
}

data class WebDavCloudFile(
    val accountId: String,
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0,
    val contentType: String? = null
) {
    val stableUri: String
        get() {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("$accountId:$path".toByteArray(StandardCharsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            return "webdav://file/$digest"
        }

    val isVideo: Boolean
        get() = !isDirectory && (
            contentType?.startsWith("video/", ignoreCase = true) == true ||
                extension in VIDEO_EXTENSIONS
            )

    val isAudio: Boolean
        get() = !isDirectory && (
            contentType?.startsWith("audio/", ignoreCase = true) == true ||
                extension in AUDIO_EXTENSIONS
            )

    val isPlayableMedia: Boolean
        get() = isVideo || isAudio

    private val extension: String
        get() = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

    private companion object {
        val VIDEO_EXTENSIONS = setOf(
            "mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "m2ts",
            "flv", "wmv", "rmvb", "3gp", "mpg", "mpeg", "vob", "ogv"
        )
        val AUDIO_EXTENSIONS = setOf(
            "mp3", "m4a", "aac", "flac", "wav", "ogg", "oga", "opus",
            "amr", "3ga", "ac3", "ec3"
        )
    }
}

data class WebDavImportRequest(
    val accountId: String,
    val files: List<WebDavCloudFile>,
    val directoryRoots: List<String> = emptyList(),
    val sourceType: VideoSourceType = VideoSourceType.ALIYUN_WEBDAV
)

data class WebDavVideoMetadata(
    val videoUri: String,
    val durationMs: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    val playbackUrl: String? = null,
    val requestHeaders: Map<String, String> = emptyMap(),
    val thumbnailUrl: String? = null
)

data class WebDavDownloadLocation(
    val url: String,
    val requestHeaders: Map<String, String>,
    val isDirect: Boolean
)

class WebDavException(message: String) : Exception(message)

internal fun normalizeWebDavBaseUrl(value: String): String {
    val trimmed = value.trim()
    require(trimmed.isNotBlank()) { "请输入 WebDAV 地址" }
    val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
    val uri = URI(withScheme)
    require(uri.scheme.equals("https", true) || uri.scheme.equals("http", true)) {
        "WebDAV 地址必须使用 http 或 https"
    }
    require(!uri.host.isNullOrBlank()) { "WebDAV 地址格式不正确" }
    val path = uri.rawPath.orEmpty().ifBlank { "/dav/" }
    val normalizedPath = if (path == "/") "/dav/" else "/${path.trim('/')}/"
    return URI(
        uri.scheme.lowercase(Locale.ROOT),
        null,
        uri.host,
        uri.port,
        normalizedPath,
        null,
        null
    ).toASCIIString()
}

internal fun normalizeWebDavPath(value: String): String {
    val clean = value.trim().replace('\\', '/').trim('/')
    return if (clean.isBlank()) "/" else "/$clean"
}

internal fun collapseWebDavDirectoryRoots(paths: Collection<String>): List<String> {
    val roots = paths.map(::normalizeWebDavPath).distinct().sortedWith(
        compareBy<String>(String::length).thenBy { it }
    )
    return buildList {
        roots.forEach { candidate ->
            val covered = any { root ->
                root == "/" || candidate == root || candidate.startsWith("$root/")
            }
            if (!covered) add(candidate)
        }
    }
}

internal fun basicAuthHeaders(username: String, password: String): Map<String, String> {
    if (username.isBlank() && password.isBlank()) return emptyMap()
    val value = java.util.Base64.getEncoder()
        .encodeToString("$username:$password".toByteArray(StandardCharsets.UTF_8))
    return mapOf("Authorization" to "Basic $value")
}
