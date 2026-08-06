package cn.yebing.sweetvideo.android.cloud.baidu

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class BaiduSessionStore(context: Context) {
    private val preferences =
        context.getSharedPreferences("sweet_video_baidu_auth", Context.MODE_PRIVATE)

    fun read(): BaiduSession? = synchronized(SESSION_LOCK) {
        readUnlocked()
    }

    private fun readUnlocked(): BaiduSession? {
        val encrypted = preferences.getString(KEY_SESSION, null) ?: return null
        return runCatching {
            val bytes = Base64.decode(encrypted, Base64.NO_WRAP)
            val ivSize = bytes.first().toInt() and 0xFF
            require(ivSize in 12..32 && bytes.size > ivSize + 1)
            val iv = bytes.copyOfRange(1, ivSize + 1)
            val payload = bytes.copyOfRange(ivSize + 1, bytes.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
            val json = JSONObject(String(cipher.doFinal(payload), Charsets.UTF_8))
            BaiduSession(
                accessToken = json.getString("accessToken"),
                expiresAt = json.getLong("expiresAt")
            )
        }.getOrElse {
            preferences.edit().remove(KEY_SESSION).apply()
            null
        }
    }

    fun write(session: BaiduSession) = synchronized(SESSION_LOCK) {
        val json = JSONObject()
            .put("accessToken", session.accessToken)
            .put("expiresAt", session.expiresAt)
            .toString()
            .toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val payload = cipher.doFinal(json)
        val combined = byteArrayOf(iv.size.toByte()) + iv + payload
        preferences.edit()
            .putString(KEY_SESSION, Base64.encodeToString(combined, Base64.NO_WRAP))
            .apply()
    }

    fun clear() = synchronized(SESSION_LOCK) {
        preferences.edit().remove(KEY_SESSION).apply()
    }

    /** Prevent an older in-flight request from erasing a freshly authorized token. */
    fun clearIfAccessTokenMatches(failedAccessToken: String): Boolean =
        synchronized(SESSION_LOCK) {
            val current = readUnlocked()?.accessToken
            if (!shouldClearBaiduSession(failedAccessToken, current)) {
                return@synchronized false
            }
            preferences.edit().remove(KEY_SESSION).apply()
            true
        }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        val SESSION_LOCK = Any()
        const val KEY_SESSION = "encrypted_session"
        const val KEY_ALIAS = "sweet_video_baidu_oauth"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
