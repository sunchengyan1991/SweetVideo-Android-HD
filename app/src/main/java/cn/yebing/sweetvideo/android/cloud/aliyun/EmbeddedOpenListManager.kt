package cn.yebing.sweetvideo.android.cloud.aliyun

import android.content.Context
import android.util.Base64
import android.util.Log
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavAccount
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavDownloadLocation
import cn.yebing.sweetvideo.android.cloud.webdav.WebDavSessionStore
import cn.yebing.sweetvideo.android.cloud.webdav.normalizeWebDavPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import openlistlib.Event
import openlistlib.LogCallback
import openlistlib.Openlistlib
import org.json.JSONObject
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

class EmbeddedOpenListManager(context: Context) : Event, LogCallback {
    private val appContext = context.applicationContext
    private val dataDir = File(appContext.noBackupFilesDir, "sweetvideo_openlist")
    private val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val accountStore = WebDavSessionStore(appContext)
    private val mutex = GLOBAL_MUTEX
    @Volatile private var cachedApi: OpenListApiClient? = null
    @Volatile private var cachedApiPort: Int = -1
    @Volatile private var cachedApiPassword: String? = null
    private val mediaLocationCache = ConcurrentHashMap<String, CachedMediaLocation>()

    val isConfigured: Boolean
        get() = preferences.getBoolean(KEY_CONFIGURED, false)

    val isQuarkConfigured: Boolean
        get() = preferences.getBoolean(KEY_QUARK_CONFIGURED, false)

    suspend fun ensureStarted(): WebDavAccount = ensureStarted(ACCOUNT_ID)

    suspend fun ensureQuarkStarted(): WebDavAccount = ensureStarted(QUARK_ACCOUNT_ID)

    suspend fun ensureStarted(accountId: String): WebDavAccount = mutex.withLock {
        withContext(Dispatchers.IO) {
            require(isEmbeddedAccountId(accountId)) { "不支持的内置网盘账号" }
            val existing = accountStore.find(accountId)
            val fallbackAccount = existing
                ?: accountStore.find(ACCOUNT_ID)
                ?: accountStore.find(QUARK_ACCOUNT_ID)
            val existingAdmin = accountStore.find(ADMIN_ACCOUNT_ID)
            val running = Openlistlib.isRunning("http")
            if (running && existing != null && accountId in RUNTIME_READY_ACCOUNTS) {
                return@withContext existing
            }
            if (!running) RUNTIME_READY_ACCOUNTS.clear()
            val port = if (running) {
                fallbackAccount?.baseUrl?.let { java.net.URI(it).port }?.takeIf { it > 0 }
                    ?: preferences.getInt(KEY_PORT, 0).takeIf { it in 1024..65535 }
                    ?: error("内置 OpenList 端口信息已失效")
            } else {
                resolvePort()
            }
            val adminPassword = existingAdmin?.password?.takeIf(String::isNotBlank)
                ?: fallbackAccount?.password?.takeIf(String::isNotBlank)
                ?: randomPassword()
            val password = existing?.password?.takeIf(String::isNotBlank) ?: randomPassword()
            val quark = accountId == QUARK_ACCOUNT_ID
            val account = WebDavAccount(
                id = accountId,
                name = if (quark) "夸克网盘（实验）" else "阿里云盘",
                baseUrl = "http://127.0.0.1:$port/dav/",
                username = if (quark) {
                    OpenListApiClient.QUARK_READ_ONLY_USERNAME
                } else {
                    OpenListApiClient.READ_ONLY_USERNAME
                },
                password = password,
                allowInsecureHttp = true
            )
            accountStore.upsert(account)
            accountStore.upsert(
                account.copy(
                    id = ADMIN_ACCOUNT_ID,
                    name = "SweetVideo OpenList 管理凭据",
                    username = "admin",
                    password = adminPassword
                )
            )
            accountStore.setCurrent(account.id)
            if (!running) {
                prepareDataDirectory(port)
                Openlistlib.setConfigData(dataDir.absolutePath)
                Openlistlib.setConfigLogStd(false)
                Openlistlib.setConfigDebug(false)
                Openlistlib.init(this@EmbeddedOpenListManager, this@EmbeddedOpenListManager)
                Openlistlib.start()
            }

            val api = OpenListApiClient("http://127.0.0.1:$port", adminPassword)
            repeat(80) {
                if (api.ping()) {
                    if (!running) Openlistlib.setAdminPassword(adminPassword)
                    api.ensureReadOnlyUser(
                        username = account.username,
                        password = password,
                        basePath = if (quark) {
                            OpenListApiClient.QUARK_MOUNT_PATH
                        } else {
                            OpenListApiClient.ALIYUN_MOUNT_PATH
                        }
                    )
                    if (quark) api.ensureQuarkStreamingMode()
                    RUNTIME_READY_ACCOUNTS += accountId
                    return@withContext account
                }
                delay(125)
            }
            throw IllegalStateException(startError ?: "内置 OpenList 启动超时")
        }
    }

    suspend fun resolveMediaLocation(
        accountId: String,
        path: String,
        forceRefresh: Boolean = false
    ): EmbeddedMediaLocation {
        val remotePath = normalizeWebDavPath(path)
        val cacheKey = "$accountId:$remotePath"
        if (!forceRefresh) {
            val cached = mediaLocationCache[cacheKey]
            val account = accountStore.find(accountId)
            if (
                cached != null &&
                account != null &&
                System.currentTimeMillis() - cached.resolvedAt < MEDIA_LOCATION_TTL_MS
            ) {
                return cached.location.copy(account = account)
            }
        }
        val account = ensureStarted(accountId)
        val mountPath = if (accountId == QUARK_ACCOUNT_ID) {
            OpenListApiClient.QUARK_MOUNT_PATH
        } else {
            OpenListApiClient.ALIYUN_MOUNT_PATH
        }
        val fullPath = if (remotePath == "/") mountPath else mountPath + remotePath
        val link = apiFor(account).resolveDirectLink(fullPath)
        val headers = if (accountId == QUARK_ACCOUNT_ID) {
            link.requestHeaders + ("User-Agent" to OpenListApiClient.QUARK_TV_USER_AGENT)
        } else {
            link.requestHeaders
        }
        return EmbeddedMediaLocation(
            account = account,
            location = WebDavDownloadLocation(
                url = link.url,
                requestHeaders = headers,
                isDirect = true
            ),
            thumbnailUrl = link.thumbnailUrl
        ).also { resolved ->
            mediaLocationCache[cacheKey] = CachedMediaLocation(
                location = resolved,
                resolvedAt = System.currentTimeMillis()
            )
        }
    }

    fun invalidateMediaLocations(accountId: String) {
        mediaLocationCache.keys.removeAll { it.startsWith("$accountId:") }
    }

    suspend fun connect(refreshToken: String): WebDavAccount {
        require(refreshToken.isNotBlank()) { "阿里云盘授权令牌为空" }
        val account = ensureStarted()
        val port = requireNotNull(java.net.URI(account.baseUrl).port.takeIf { it > 0 })
        val adminPassword = accountStore.find(ADMIN_ACCOUNT_ID)?.password
            ?: error("内置 OpenList 管理凭据已失效")
        OpenListApiClient("http://127.0.0.1:$port", adminPassword)
            .configureAliyun(refreshToken)
        invalidateMediaLocations(ACCOUNT_ID)
        accountStore.setCurrent(account.id)
        preferences.edit().putBoolean(KEY_CONFIGURED, true).apply()
        return account
    }

    internal suspend fun beginQuarkQrLogin(): QuarkQrSession {
        val account = ensureQuarkStarted()
        val port = requireNotNull(java.net.URI(account.baseUrl).port.takeIf { it > 0 })
        val adminPassword = accountStore.find(ADMIN_ACCOUNT_ID)?.password
            ?: error("内置 OpenList 管理凭据已失效")
        preferences.edit().putBoolean(KEY_QUARK_CONFIGURED, false).apply()
        return OpenListApiClient("http://127.0.0.1:$port", adminPassword)
            .beginQuarkQrLogin()
    }

    internal suspend fun pollQuarkQrLogin(session: QuarkQrSession): WebDavAccount? {
        val account = ensureQuarkStarted()
        val port = requireNotNull(java.net.URI(account.baseUrl).port.takeIf { it > 0 })
        val adminPassword = accountStore.find(ADMIN_ACCOUNT_ID)?.password
            ?: error("内置 OpenList 管理凭据已失效")
        val connected = OpenListApiClient("http://127.0.0.1:$port", adminPassword)
            .pollQuarkQrLogin(session.storageId)
        if (!connected) return null
        invalidateMediaLocations(QUARK_ACCOUNT_ID)
        preferences.edit().putBoolean(KEY_QUARK_CONFIGURED, true).apply()
        accountStore.setCurrent(account.id)
        return account
    }

    suspend fun disconnect() {
        mutex.withLock {
            val account = accountStore.find(ACCOUNT_ID)
            if (account != null) {
                runCatching {
                    val active = ensureStartedUnlocked(account)
                    val port = java.net.URI(active.baseUrl).port
                    val adminPassword = accountStore.find(ADMIN_ACCOUNT_ID)?.password
                        ?: error("内置 OpenList 管理凭据已失效")
                    OpenListApiClient("http://127.0.0.1:$port", adminPassword)
                        .disconnectAliyun()
                }
            }
            preferences.edit().putBoolean(KEY_CONFIGURED, false).apply()
            invalidateMediaLocations(ACCOUNT_ID)
        }
    }

    suspend fun disconnectQuark() {
        mutex.withLock {
            val account = accountStore.find(QUARK_ACCOUNT_ID)
            if (account != null) {
                runCatching {
                    val active = ensureStartedUnlocked(account)
                    val port = java.net.URI(active.baseUrl).port
                    val adminPassword = accountStore.find(ADMIN_ACCOUNT_ID)?.password
                        ?: error("内置 OpenList 管理凭据已失效")
                    OpenListApiClient("http://127.0.0.1:$port", adminPassword)
                        .disconnectQuark()
                }
            }
            preferences.edit().putBoolean(KEY_QUARK_CONFIGURED, false).apply()
            invalidateMediaLocations(QUARK_ACCOUNT_ID)
        }
    }

    fun account(): WebDavAccount? = if (isConfigured) accountStore.find(ACCOUNT_ID) else null

    fun quarkAccount(): WebDavAccount? = if (isQuarkConfigured) {
        accountStore.find(QUARK_ACCOUNT_ID)
    } else {
        null
    }

    private suspend fun ensureStartedUnlocked(account: WebDavAccount): WebDavAccount {
        if (Openlistlib.isRunning("http")) return account
        val adminPassword = accountStore.find(ADMIN_ACCOUNT_ID)?.password
            ?: error("内置 OpenList 管理凭据已失效")
        val port = java.net.URI(account.baseUrl).port
        prepareDataDirectory(port)
        Openlistlib.setConfigData(dataDir.absolutePath)
        Openlistlib.setConfigLogStd(false)
        Openlistlib.setConfigDebug(false)
        Openlistlib.init(this, this)
        Openlistlib.start()
        val api = OpenListApiClient("http://127.0.0.1:$port", adminPassword)
        repeat(80) {
            if (api.ping()) {
                Openlistlib.setAdminPassword(adminPassword)
                api.ensureReadOnlyUser(
                    username = account.username,
                    password = account.password,
                    basePath = if (account.id == QUARK_ACCOUNT_ID) {
                        OpenListApiClient.QUARK_MOUNT_PATH
                    } else {
                        OpenListApiClient.ALIYUN_MOUNT_PATH
                    }
                )
                RUNTIME_READY_ACCOUNTS += account.id
                return account
            }
            delay(125)
        }
        throw IllegalStateException(startError ?: "内置 OpenList 启动超时")
    }

    @Synchronized
    private fun apiFor(account: WebDavAccount): OpenListApiClient {
        val port = java.net.URI(account.baseUrl).port
        val adminPassword = accountStore.find(ADMIN_ACCOUNT_ID)?.password
            ?: error("内置 OpenList 管理凭据已失效")
        if (
            cachedApi == null ||
            cachedApiPort != port ||
            cachedApiPassword != adminPassword
        ) {
            cachedApi = OpenListApiClient("http://127.0.0.1:$port", adminPassword)
            cachedApiPort = port
            cachedApiPassword = adminPassword
        }
        return requireNotNull(cachedApi)
    }

    private fun resolvePort(): Int {
        val saved = preferences.getInt(KEY_PORT, 0)
        if (saved in 1024..65535 && isPortAvailable(saved)) return saved
        val port = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        preferences.edit().putInt(KEY_PORT, port).apply()
        return port
    }

    private fun isPortAvailable(port: Int): Boolean = runCatching {
        ServerSocket(port, 1, InetAddress.getByName("127.0.0.1")).use { true }
    }.getOrDefault(false)

    private fun prepareDataDirectory(port: Int) {
        check(dataDir.exists() || dataDir.mkdirs()) { "无法创建内置 OpenList 数据目录" }
        val config = File(dataDir, "config.json")
        val json = JSONObject()
            .put("force", true)
            .put("site_url", "http://127.0.0.1:$port")
            .put("scheme", JSONObject()
                .put("address", "127.0.0.1")
                .put("http_port", port)
                .put("https_port", -1)
                .put("force_https", false)
                .put("cert_file", "")
                .put("key_file", "")
                .put("unix_file", "")
                .put("unix_file_perm", "")
                .put("enable_h2c", false)
                .put("enable_h3", false))
            .put("log", JSONObject()
                .put("enable", false)
                .put("name", File(dataDir, "log/log.log").absolutePath)
                .put("max_size", 1)
                .put("max_backups", 1)
                .put("max_age", 1)
                .put("compress", false))
            .put("temp_dir", File(dataDir, "temp").absolutePath)
            .put("bleve_dir", File(dataDir, "bleve").absolutePath)
            // The embedded service only serves a local read-only player. A
            // smaller memory/concurrency budget avoids keeping a server-sized
            // runtime resident while the library is idle.
            .put("auto_memory_limit", 48)
            .put("max_concurrency", 8)
            .put("tls_insecure_skip_verify", false)
            .put("s3", JSONObject().put("enable", false).put("port", -1).put("ssl", false))
            .put("ftp", JSONObject().put("enable", false).put("listen", ""))
            .put("sftp", JSONObject().put("enable", false).put("listen", ""))
            .put("mcp", JSONObject().put("enable", false))
        config.writeText(json.toString(), Charsets.UTF_8)
        dataDir.setReadable(false, false)
        dataDir.setReadable(true, true)
        dataDir.setWritable(false, false)
        dataDir.setWritable(true, true)
        config.setReadable(false, false)
        config.setReadable(true, true)
        config.setWritable(false, false)
        config.setWritable(true, true)
    }

    override fun onStartError(type: String, error: String) {
        startError = "$type: $error"
        Log.e(TAG, startError.orEmpty())
    }

    override fun onShutdown(type: String) {
        Log.d(TAG, "OpenList shutdown: $type")
    }

    override fun onProcessExit(code: Long) {
        Log.e(TAG, "OpenList process exit requested: $code")
    }

    override fun onLog(level: Short, time: Long, message: String) {
        if (level <= 2) Log.w(TAG, message)
    }

    companion object {
        const val ACCOUNT_ID = "sweetvideo-embedded-openlist-aliyun"
        const val QUARK_ACCOUNT_ID = "sweetvideo-embedded-openlist-quark-tv"
        private const val ADMIN_ACCOUNT_ID = "sweetvideo-embedded-openlist-admin"
        private const val TAG = "EmbeddedOpenList"
        private const val PREFERENCES = "sweet_video_embedded_openlist"
        private const val KEY_CONFIGURED = "aliyun_configured"
        private const val KEY_QUARK_CONFIGURED = "quark_tv_configured"
        private const val KEY_PORT = "http_port"
        private val GLOBAL_MUTEX = Mutex()
        private const val MEDIA_LOCATION_TTL_MS = 45_000L
        private val RUNTIME_READY_ACCOUNTS = mutableSetOf<String>()
        @Volatile private var startError: String? = null

        fun isEmbeddedAccountId(accountId: String?): Boolean =
            accountId == ACCOUNT_ID || accountId == QUARK_ACCOUNT_ID

        private fun randomPassword(): String {
            val bytes = ByteArray(32).also(SecureRandom()::nextBytes)
            return Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE)
        }

    }
}

private data class CachedMediaLocation(
    val location: EmbeddedMediaLocation,
    val resolvedAt: Long
)

data class EmbeddedMediaLocation(
    val account: WebDavAccount,
    val location: WebDavDownloadLocation,
    val thumbnailUrl: String? = null
)
