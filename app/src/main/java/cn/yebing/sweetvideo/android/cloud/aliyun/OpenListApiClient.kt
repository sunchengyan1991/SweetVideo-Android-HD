package cn.yebing.sweetvideo.android.cloud.aliyun

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

internal class OpenListApiClient(
    private val baseUrl: String,
    private val adminPassword: String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    @Volatile
    private var cachedAdminToken: String? = null

    suspend fun ping(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(Request.Builder().url("$baseUrl/ping").build()).execute().use {
                it.isSuccessful
            }
        }.getOrDefault(false)
    }

    suspend fun configureAliyun(refreshToken: String) = withContext(Dispatchers.IO) {
        val token = login()
        val storage = findStorage(token, ALIYUN_DRIVER_NAME, ALIYUN_MOUNT_PATH)
        val payload = aliyunStoragePayload(refreshToken, storage?.optLong("id") ?: 0L)
        val endpoint = if (storage == null) "create" else "update"
        requestJson(
            method = "POST",
            path = "/api/admin/storage/$endpoint",
            token = token,
            body = payload
        )
    }

    suspend fun ensureReadOnlyUser(password: String) = withContext(Dispatchers.IO) {
        ensureReadOnlyUser(READ_ONLY_USERNAME, password, ALIYUN_MOUNT_PATH)
    }

    suspend fun ensureReadOnlyUser(
        username: String,
        password: String,
        basePath: String
    ) = withContext(Dispatchers.IO) {
        val token = login()
        val response = requestJson(
            method = "GET",
            path = "/api/admin/user/list?page=1&per_page=100",
            token = token
        )
        val users = response.optJSONObject("data")?.optJSONArray("content")
        var existing: JSONObject? = null
        if (users != null) {
            for (index in 0 until users.length()) {
                val user = users.optJSONObject(index) ?: continue
                if (user.optString("username") == username) {
                    existing = user
                    break
                }
            }
        }
        val payload = readOnlyUserPayload(
            password = password,
            id = existing?.optLong("id") ?: 0L,
            username = username,
            basePath = basePath
        )
        requestJson(
            method = "POST",
            path = "/api/admin/user/${if (existing == null) "create" else "update"}",
            token = token,
            body = payload
        )
    }

    /**
     * Migrate older QuarkTV mounts from the throttled original-file route without replacing
     * their refresh token, device id or stable mount path.
     */
    suspend fun ensureQuarkStreamingMode() = withContext(Dispatchers.IO) {
        val token = login()
        val storage = findStorage(token, QUARK_DRIVER_NAME, QUARK_MOUNT_PATH)
            ?: return@withContext
        val payload = quarkStreamingStoragePayload(storage) ?: return@withContext
        requestJson(
            method = "POST",
            path = "/api/admin/storage/update",
            token = token,
            body = payload
        )
    }

    suspend fun disconnectAliyun() = withContext(Dispatchers.IO) {
        val token = login()
        val storage = findStorage(token, ALIYUN_DRIVER_NAME, ALIYUN_MOUNT_PATH)
            ?: return@withContext
        val id = storage.optLong("id")
        if (id > 0) {
            requestJson(
                method = "POST",
                path = "/api/admin/storage/delete?id=$id",
                token = token
            )
        }
    }

    suspend fun beginQuarkQrLogin(): QuarkQrSession = withContext(Dispatchers.IO) {
        val token = login()
        val existing = findStorage(token, QUARK_DRIVER_NAME, QUARK_MOUNT_PATH)
        val id = existing?.optLong("id") ?: 0L
        val response = requestRawJson(
            method = "POST",
            path = "/api/admin/storage/${if (existing == null) "create" else "update"}",
            token = token,
            body = quarkStoragePayload(id)
        )
        val storageId = response.optJSONObject("data")?.optLong("id")
            ?.takeIf { it > 0 }
            ?: id.takeIf { it > 0 }
            ?: findStorage(token, QUARK_DRIVER_NAME, QUARK_MOUNT_PATH)?.optLong("id")
                ?.takeIf { it > 0 }
            ?: error("夸克扫码存储创建失败")
        val qrImage = extractQuarkQrImage(response.optString("message"))
            ?: error(response.optString("message").ifBlank { "没有获取到夸克登录二维码" })
        QuarkQrSession(storageId = storageId, qrImageBase64 = qrImage)
    }

    suspend fun pollQuarkQrLogin(storageId: Long): Boolean = withContext(Dispatchers.IO) {
        val token = login()
        val storage = findStorage(token, QUARK_DRIVER_NAME, QUARK_MOUNT_PATH)
            ?: error("夸克扫码会话已失效，请重新获取二维码")
        if (storage.optLong("id") != storageId) {
            error("夸克扫码会话已更新，请重新获取二维码")
        }
        val response = requestRawJson(
            method = "POST",
            path = "/api/admin/storage/update",
            token = token,
            body = storage
        )
        response.optInt("code") in 200..299
    }

    suspend fun disconnectQuark() = withContext(Dispatchers.IO) {
        val token = login()
        val storage = findStorage(token, QUARK_DRIVER_NAME, QUARK_MOUNT_PATH)
            ?: return@withContext
        val id = storage.optLong("id")
        if (id > 0) {
            requestJson(
                method = "POST",
                path = "/api/admin/storage/delete?id=$id",
                token = token
            )
        }
    }

    suspend fun resolveDirectLink(path: String): OpenListDirectLink = withContext(Dispatchers.IO) {
        val response = requestJson(
            method = "POST",
            path = "/api/fs/get",
            token = login(),
            body = JSONObject().put("path", path)
        )
        parseDirectLink(response.optJSONObject("data"))
    }

    private fun login(): String {
        cachedAdminToken?.takeIf(String::isNotBlank)?.let { return it }
        val response = requestJson(
            method = "POST",
            path = "/api/auth/login",
            body = JSONObject()
                .put("username", "admin")
                .put("password", adminPassword)
        )
        val token = response.optJSONObject("data")?.optString("token")
            ?.takeIf(String::isNotBlank)
            ?: throw IllegalStateException("内置 OpenList 登录失败")
        cachedAdminToken = token
        return token
    }

    private fun findStorage(token: String, driver: String, mountPath: String): JSONObject? {
        val response = requestJson(
            method = "GET",
            path = "/api/admin/storage/list?page=1&per_page=100",
            token = token
        )
        val content = response.optJSONObject("data")?.optJSONArray("content") ?: return null
        for (index in 0 until content.length()) {
            val storage = content.optJSONObject(index) ?: continue
            if (storage.optString("driver") == driver &&
                storage.optString("mount_path") == mountPath
            ) return storage
        }
        return null
    }

    private fun requestJson(
        method: String,
        path: String,
        token: String? = null,
        body: JSONObject? = null
    ): JSONObject {
        val json = requestRawJson(method, path, token, body)
        if (json.optInt("code") !in 200..299) {
            throw IllegalStateException(
                json.optString("message").ifBlank { "内置 OpenList 请求失败" }
            )
        }
        return json
    }

    private fun requestRawJson(
        method: String,
        path: String,
        token: String? = null,
        body: JSONObject? = null
    ): JSONObject {
        val builder = Request.Builder().url(baseUrl + path)
            .header("User-Agent", "SweetVideo-Android/1.0 EmbeddedOpenList")
        if (!token.isNullOrBlank()) builder.header("Authorization", token)
        if (method == "GET") {
            builder.get()
        } else {
            builder.method(
                method,
                (body ?: JSONObject()).toString().toRequestBody(JSON_MEDIA_TYPE)
            )
        }
        client.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(text) }.getOrElse {
                throw IllegalStateException("内置 OpenList 返回了无效数据（HTTP ${response.code}）")
            }
            return json
        }
    }

    companion object {
        const val ALIYUN_MOUNT_PATH = "/阿里云盘"
        const val QUARK_MOUNT_PATH = "/夸克网盘"
        @Deprecated("Use ALIYUN_MOUNT_PATH")
        const val MOUNT_PATH = ALIYUN_MOUNT_PATH
        const val READ_ONLY_USERNAME = "sweetvideo"
        const val QUARK_READ_ONLY_USERNAME = "sweetvideo_quark"
        const val QUARK_TV_USER_AGENT =
            "Mozilla/5.0 (Linux; U; Android 13; zh-cn; M2004J7AC Build/UKQ1.231108.001) " +
                "AppleWebKit/533.1 (KHTML, like Gecko) Mobile Safari/533.1"
        private const val ALIYUN_DRIVER_NAME = "AliyundriveOpen"
        private const val QUARK_DRIVER_NAME = "QuarkTV"
        private const val QUARK_STREAMING_LINK_METHOD = "streaming"
        private const val WEB_DAV_READ_PERMISSION = 1 shl 8
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        internal fun aliyunStoragePayload(refreshToken: String, id: Long = 0L): JSONObject {
            val addition = JSONObject()
                .put("drive_type", "default")
                .put("root_folder_id", "root")
                .put("refresh_token", refreshToken)
                .put("order_by", "name")
                .put("order_direction", "ASC")
                .put("use_online_api", true)
                .put("alipan_type", "default")
                .put("api_url_address", "https://api.oplist.org/alicloud/renewapi")
                .put("client_id", "")
                .put("client_secret", "")
                .put("remove_way", "trash")
                .put("rapid_upload", false)
                .put("internal_upload", false)
                .put("livp_download_format", "jpeg")
            return JSONObject()
                .put("id", id)
                .put("mount_path", ALIYUN_MOUNT_PATH)
                .put("order", 0)
                .put("driver", ALIYUN_DRIVER_NAME)
                .put("cache_expiration", 30)
                .put("custom_cache_policies", "")
                .put("status", "")
                .put("addition", addition.toString())
                .put("remark", "SweetVideo 内置只读挂载")
                .put("disabled", false)
                .put("disable_index", true)
                .put("enable_sign", false)
                .put("order_by", "name")
                .put("order_direction", "ASC")
                .put("extract_folder", "")
                .put("web_proxy", false)
                .put("webdav_policy", "302_redirect")
                .put("proxy_range", false)
                .put("down_proxy_url", "")
                .put("disable_proxy_sign", false)
        }

        internal fun quarkStoragePayload(id: Long = 0L): JSONObject {
            val addition = JSONObject()
                .put("root_folder_id", "0")
                .put("order_by", "updated_at")
                .put("order_direction", "desc")
                .put("refresh_token", "")
                .put("device_id", "")
                .put("query_token", "")
                .put("link_method", QUARK_STREAMING_LINK_METHOD)
            return JSONObject()
                .put("id", id)
                .put("mount_path", QUARK_MOUNT_PATH)
                .put("order", 0)
                .put("driver", QUARK_DRIVER_NAME)
                .put("cache_expiration", 30)
                .put("custom_cache_policies", "")
                .put("status", "")
                .put("addition", addition.toString())
                .put("remark", "SweetVideo 夸克扫码实验挂载")
                .put("disabled", false)
                .put("disable_index", true)
                .put("enable_sign", false)
                .put("order_by", "name")
                .put("order_direction", "ASC")
                .put("extract_folder", "")
                .put("web_proxy", false)
                .put("webdav_policy", "302_redirect")
                .put("proxy_range", false)
                .put("down_proxy_url", "")
                .put("disable_proxy_sign", false)
        }

        internal fun quarkStreamingStoragePayload(storage: JSONObject): JSONObject? {
            val payload = JSONObject(storage.toString())
            val addition = JSONObject(payload.optString("addition"))
            if (addition.optString("link_method") == QUARK_STREAMING_LINK_METHOD) return null
            addition.put("link_method", QUARK_STREAMING_LINK_METHOD)
            return payload.put("addition", addition.toString())
        }

        internal fun extractQuarkQrImage(message: String): String? =
            Regex("""base64,([A-Za-z0-9+/=]+)""")
                .find(message)
                ?.groupValues
                ?.getOrNull(1)
                ?.takeIf(String::isNotBlank)

        internal fun parseDirectLink(data: JSONObject?): OpenListDirectLink {
            val value = data ?: error("内置 OpenList 没有返回媒体地址")
            val url = value.optString("url").takeIf(String::isNotBlank)
                ?: value.optString("raw_url").takeIf(String::isNotBlank)
                ?: error("内置 OpenList 返回的媒体地址为空")
            val uri = runCatching { URI(url) }.getOrNull()
                ?: error("内置 OpenList 返回的媒体地址无效")
            require(
                uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
            ) { "网盘没有返回可安全使用的 HTTPS 媒体地址" }
            val headerObject = value.optJSONObject("header")
            val headers = buildMap {
                headerObject?.keys()?.forEach { key ->
                    headerObject.optString(key)
                        .takeIf(String::isNotBlank)
                        ?.let { put(key, it) }
                }
                put("Accept-Encoding", "identity")
            }
            val thumbnailUrl = value.optString("thumb")
                .takeIf(String::isNotBlank)
                ?.takeIf { candidate ->
                    runCatching {
                        val thumbnailUri = URI(candidate)
                        thumbnailUri.scheme.equals("https", ignoreCase = true) &&
                            !thumbnailUri.host.isNullOrBlank()
                    }.getOrDefault(false)
                }
            return OpenListDirectLink(
                url = url,
                requestHeaders = headers,
                thumbnailUrl = thumbnailUrl
            )
        }

        internal fun readOnlyUserPayload(
            password: String,
            id: Long = 0L,
            username: String = READ_ONLY_USERNAME,
            basePath: String = ALIYUN_MOUNT_PATH
        ): JSONObject =
            JSONObject()
                .put("id", id)
                .put("username", username)
                .put("password", password)
                .put("base_path", basePath)
                .put("role", 0)
                .put("disabled", false)
                .put("permission", WEB_DAV_READ_PERMISSION)
                .put("sso_id", "")
                .put("allow_ldap", false)
    }
}

internal data class QuarkQrSession(
    val storageId: Long,
    val qrImageBase64: String
)

internal data class OpenListDirectLink(
    val url: String,
    val requestHeaders: Map<String, String>,
    val thumbnailUrl: String? = null
)
