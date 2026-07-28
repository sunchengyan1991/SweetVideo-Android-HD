package cn.yebing.sweetvideo.android.cloud.baidu

import cn.yebing.sweetvideo.android.BuildConfig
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
            ?: throw BaiduApiException(-1, "未能获取网盘视频播放地址")
        val dlink = info.optString("dlink")
        if (dlink.isBlank()) throw BaiduApiException(-1, "该网盘视频暂时不能在线播放")
        val token = requiredSession().accessToken
        if (dlink.contains("access_token=")) dlink
        else "$dlink${if ('?' in dlink) '&' else '?'}access_token=${encode(token)}"
    }

    private fun requestJson(
        endpoint: String,
        parameters: LinkedHashMap<String, String>
    ): JSONObject {
        parameters["access_token"] = requiredSession().accessToken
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
                .getOrElse { throw BaiduApiException(code, "百度网盘返回了无法识别的数据") }
            val errno = json.optInt("errno", 0)
            if (code !in 200..299 || errno != 0) {
                if (errno in AUTH_ERRORS || code == 401) sessionStore.clear()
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
        val mediaInfo = optJSONObject("media_info")
        val videoInfo = mediaInfo?.optJSONObject("video_info")
        val thumbs = optJSONObject("thumbs")
        val durationSeconds = when {
            optLong("duration", 0) > 0 -> optLong("duration")
            mediaInfo?.optLong("duration", 0) ?: 0 > 0 -> mediaInfo?.optLong("duration") ?: 0
            else -> videoInfo?.optLong("duration", 0) ?: 0
        }
        return BaiduCloudFile(
            fsId = optLong("fs_id"),
            path = optString("path"),
            name = optString("server_filename").ifBlank {
                optString("path").substringAfterLast('/')
            },
            isDirectory = optInt("isdir", 0) == 1,
            sizeBytes = optLong("size", 0),
            durationMs = durationSeconds * 1000L,
            width = videoInfo?.optInt("width", 0) ?: optInt("width", 0),
            height = videoInfo?.optInt("height", 0) ?: optInt("height", 0),
            thumbnailUrl = sequenceOf("url3", "url2", "url1")
                .mapNotNull { key -> thumbs?.optString(key)?.takeIf(String::isNotBlank) }
                .firstOrNull()
        )
    }

    private fun errorMessage(errno: Int): String = when (errno) {
        6, 110, 111, -6 -> "百度网盘授权已过期，请重新登录"
        -7, 31066 -> "当前目录不存在或已被移动"
        31034 -> "请求过于频繁，请稍后再试"
        31045 -> "百度网盘视频暂时无法生成播放地址"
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
        private val AUTH_ERRORS = setOf(6, 110, 111, -6)
    }
}
