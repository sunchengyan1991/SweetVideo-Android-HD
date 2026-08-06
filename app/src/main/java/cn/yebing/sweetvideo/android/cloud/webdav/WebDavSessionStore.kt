package cn.yebing.sweetvideo.android.cloud.webdav

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class WebDavSessionStore(context: Context) {
    private val preferences = context.getSharedPreferences(
        "sweet_video_webdav_auth",
        Context.MODE_PRIVATE
    )

    fun accounts(): List<WebDavAccount> = readPayload()?.let { payload ->
        val array = payload.optJSONArray("accounts") ?: JSONArray()
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("id")
                val baseUrl = item.optString("baseUrl")
                if (id.isBlank() || baseUrl.isBlank()) continue
                add(
                    WebDavAccount(
                        id = id,
                        name = item.optString("name").ifBlank { "阿里云盘" },
                        baseUrl = baseUrl,
                        username = item.optString("username"),
                        password = item.optString("password"),
                        allowInsecureHttp = item.optBoolean("allowInsecureHttp", false)
                    )
                )
            }
        }
    }.orEmpty()

    fun current(): WebDavAccount? {
        val accounts = accounts()
        val currentId = preferences.getString(KEY_CURRENT_ID, null)
        return accounts.firstOrNull { it.id == currentId } ?: accounts.firstOrNull()
    }

    fun find(id: String?): WebDavAccount? = id?.let { accountId ->
        accounts().firstOrNull { it.id == accountId }
    }

    fun upsert(account: WebDavAccount): WebDavAccount {
        val accounts = accounts().toMutableList()
        val matchingIndex = accounts.indexOfFirst { it.id == account.id }
        if (matchingIndex >= 0) accounts[matchingIndex] = account else accounts += account
        write(accounts)
        preferences.edit().putString(KEY_CURRENT_ID, account.id).apply()
        return account
    }

    fun setCurrent(id: String) {
        if (find(id) != null) preferences.edit().putString(KEY_CURRENT_ID, id).apply()
    }

    fun remove(id: String) {
        val remaining = accounts().filterNot { it.id == id }
        write(remaining)
        val replacement = remaining.firstOrNull()?.id
        preferences.edit().apply {
            if (replacement == null) remove(KEY_CURRENT_ID) else putString(KEY_CURRENT_ID, replacement)
        }.apply()
    }

    private fun readPayload(): JSONObject? {
        val encrypted = preferences.getString(KEY_ACCOUNTS, null) ?: return null
        return runCatching {
            val bytes = Base64.decode(encrypted, Base64.NO_WRAP)
            val ivSize = bytes.first().toInt() and 0xFF
            require(ivSize in 12..32 && bytes.size > ivSize + 1)
            val iv = bytes.copyOfRange(1, ivSize + 1)
            val payload = bytes.copyOfRange(ivSize + 1, bytes.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
            JSONObject(String(cipher.doFinal(payload), Charsets.UTF_8))
        }.getOrElse {
            preferences.edit().remove(KEY_ACCOUNTS).remove(KEY_CURRENT_ID).apply()
            null
        }
    }

    private fun write(accounts: List<WebDavAccount>) {
        val array = JSONArray()
        accounts.forEach { account ->
            array.put(
                JSONObject()
                    .put("id", account.id)
                    .put("name", account.name)
                    .put("baseUrl", account.normalizedBaseUrl)
                    .put("username", account.username)
                    .put("password", account.password)
                    .put("allowInsecureHttp", account.allowInsecureHttp)
            )
        }
        val bytes = JSONObject().put("accounts", array).toString().toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val combined = byteArrayOf(iv.size.toByte()) + iv + cipher.doFinal(bytes)
        preferences.edit().putString(
            KEY_ACCOUNTS,
            Base64.encodeToString(combined, Base64.NO_WRAP)
        ).apply()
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
        const val KEY_ACCOUNTS = "encrypted_accounts"
        const val KEY_CURRENT_ID = "current_account_id"
        const val KEY_ALIAS = "sweet_video_webdav_accounts"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
