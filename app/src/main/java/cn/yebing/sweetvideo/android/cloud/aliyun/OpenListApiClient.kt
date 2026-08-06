package cn.yebing.sweetvideo.android.cloud.aliyun

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

internal class OpenListApiClient(
    private val baseUrl: String,
    private val adminPassword: String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    suspend fun ping(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(Request.Builder().url("$baseUrl/ping").build()).execute().use {
                it.isSuccessful
            }
        }.getOrDefault(false)
    }

    suspend fun configureAliyun(refreshToken: String) = withContext(Dispatchers.IO) {
        val token = login()
        val storage = findAliyunStorage(token)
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
                if (user.optString("username") == READ_ONLY_USERNAME) {
                    existing = user
                    break
                }
            }
        }
        val payload = readOnlyUserPayload(password, existing?.optLong("id") ?: 0L)
        requestJson(
            method = "POST",
            path = "/api/admin/user/${if (existing == null) "create" else "update"}",
            token = token,
            body = payload
        )
    }

    suspend fun disconnectAliyun() = withContext(Dispatchers.IO) {
        val token = login()
        val storage = findAliyunStorage(token) ?: return@withContext
        val id = storage.optLong("id")
        if (id > 0) {
            requestJson(
                method = "POST",
                path = "/api/admin/storage/delete?id=$id",
                token = token
            )
        }
    }

    private fun login(): String {
        val response = requestJson(
            method = "POST",
            path = "/api/auth/login",
            body = JSONObject()
                .put("username", "admin")
                .put("password", adminPassword)
        )
        return response.optJSONObject("data")?.optString("token")
            ?.takeIf(String::isNotBlank)
            ?: throw IllegalStateException("内置 OpenList 登录失败")
    }

    private fun findAliyunStorage(token: String): JSONObject? {
        val response = requestJson(
            method = "GET",
            path = "/api/admin/storage/list?page=1&per_page=100",
            token = token
        )
        val content = response.optJSONObject("data")?.optJSONArray("content") ?: return null
        for (index in 0 until content.length()) {
            val storage = content.optJSONObject(index) ?: continue
            if (storage.optString("driver") == DRIVER_NAME &&
                storage.optString("mount_path") == MOUNT_PATH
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
            if (!response.isSuccessful || json.optInt("code") !in 200..299) {
                throw IllegalStateException(
                    json.optString("message").ifBlank {
                        "内置 OpenList 请求失败（HTTP ${response.code}）"
                    }
                )
            }
            return json
        }
    }

    companion object {
        const val MOUNT_PATH = "/阿里云盘"
        const val READ_ONLY_USERNAME = "sweetvideo"
        private const val DRIVER_NAME = "AliyundriveOpen"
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
                .put("mount_path", MOUNT_PATH)
                .put("order", 0)
                .put("driver", DRIVER_NAME)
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

        internal fun readOnlyUserPayload(password: String, id: Long = 0L): JSONObject =
            JSONObject()
                .put("id", id)
                .put("username", READ_ONLY_USERNAME)
                .put("password", password)
                .put("base_path", MOUNT_PATH)
                .put("role", 0)
                .put("disabled", false)
                .put("permission", WEB_DAV_READ_PERMISSION)
                .put("sso_id", "")
                .put("allow_ldap", false)
    }
}
