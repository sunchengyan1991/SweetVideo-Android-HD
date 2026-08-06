package cn.yebing.sweetvideo.android.cloud.aliyun

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.util.Base64
import java.util.concurrent.TimeUnit

data class AliyunOAuthResult(
    val accessToken: String,
    val refreshToken: String
)

internal data class AliyunAuthorizationSession(
    val url: String,
    val cookies: List<String>
)

internal fun parseAliyunOAuthResult(url: String): AliyunOAuthResult? {
    val rawFragment = runCatching { URI(url).rawFragment }.getOrNull()
        ?.takeIf(String::isNotBlank)
        ?: return null
    // URLDecoder treats an unescaped '+' as a space. OpenList currently returns
    // a Base64 fragment, so restore it before decoding to tolerate either the
    // encoded or the raw callback form.
    val fragment = URLDecoder.decode(rawFragment, Charsets.UTF_8.name())
        .replace(' ', '+')
    val decoded = runCatching {
        String(Base64.getDecoder().decode(fragment), Charsets.UTF_8)
    }.recoverCatching {
        String(Base64.getUrlDecoder().decode(fragment), Charsets.UTF_8)
    }.getOrNull() ?: return null
    val json = runCatching { JSONObject(decoded) }.getOrNull() ?: return null
    val refreshToken = json.optString("refresh_token").trim()
    val accessToken = json.optString("access_token").trim()
    if (refreshToken.isBlank() || accessToken.isBlank()) return null
    return AliyunOAuthResult(accessToken = accessToken, refreshToken = refreshToken)
}

internal const val ALIYUN_OAUTH_URL =
    "https://api.oplist.org/alicloud/requests?driver_txt=alicloud_go&server_use=true"
internal const val ALIYUN_OAUTH_COOKIE_ORIGIN = "https://api.oplist.org/"

internal class AliyunOAuthClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()
) {
    suspend fun authorizationSession(): AliyunAuthorizationSession = withContext(Dispatchers.IO) {
        client.newCall(
            Request.Builder()
                .url(ALIYUN_OAUTH_URL)
                .header("Accept", "application/json")
                .header("User-Agent", "SweetVideo-Android/1.0 AliyunOAuth")
                .build()
        ).execute().use { response ->
            val redirect = response.header("Location")
                ?.let(::validateAliyunAuthorizationUrl)
            if (response.code in 300..399 && redirect != null) {
                return@withContext AliyunAuthorizationSession(
                    url = redirect,
                    cookies = response.headers("Set-Cookie")
                )
            }
            if (!response.isSuccessful) {
                throw IllegalStateException("阿里云盘授权服务暂时不可用（HTTP ${response.code}）")
            }
            val url = parseAliyunAuthorizationResponse(response.body?.string().orEmpty())
                ?: throw IllegalStateException("阿里云盘授权服务返回了无效地址")
            AliyunAuthorizationSession(
                url = url,
                cookies = response.headers("Set-Cookie")
            )
        }
    }
}

internal fun parseAliyunAuthorizationResponse(body: String): String? {
    val candidate = runCatching { JSONObject(body).optString("text") }
        .getOrNull()
        ?.trim()
        ?.takeIf(String::isNotBlank)
        ?: body.trim().takeIf { it.startsWith("https://", ignoreCase = true) }
    return candidate?.let(::validateAliyunAuthorizationUrl)
}

internal fun validateAliyunAuthorizationUrl(value: String): String? {
    val uri = runCatching { URI(value) }.getOrNull() ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true)) return null
    if (!isAllowedAliyunAuthHost(uri.host)) return null
    return value
}

internal fun isAllowedAliyunAuthHost(host: String?): Boolean {
    val normalized = host?.lowercase()?.trimEnd('.') ?: return false
    return normalized == "api.oplist.org" ||
        normalized == "openapi.aliyundrive.com" ||
        normalized == "auth.alipan.com" ||
        normalized == "www.alipan.com" ||
        normalized.endsWith(".aliyun.com") ||
        normalized.endsWith(".aliyundrive.com") ||
        normalized.endsWith(".alipan.com")
}
