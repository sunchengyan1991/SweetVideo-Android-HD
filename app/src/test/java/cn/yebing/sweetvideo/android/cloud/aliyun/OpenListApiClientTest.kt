package cn.yebing.sweetvideo.android.cloud.aliyun

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenListApiClientTest {
    @Test
    fun createsReadOnlyFacingAliyunMountPayload() {
        val payload = OpenListApiClient.aliyunStoragePayload("refresh-token")
        val addition = JSONObject(payload.getString("addition"))

        assertEquals("AliyundriveOpen", payload.getString("driver"))
        assertEquals("/阿里云盘", payload.getString("mount_path"))
        assertEquals("302_redirect", payload.getString("webdav_policy"))
        assertFalse(payload.getBoolean("web_proxy"))
        assertTrue(payload.getBoolean("disable_index"))
        assertEquals("refresh-token", addition.getString("refresh_token"))
        assertTrue(addition.getBoolean("use_online_api"))
        assertEquals(
            "https://api.oplist.org/alicloud/renewapi",
            addition.getString("api_url_address")
        )
        assertEquals("trash", addition.getString("remove_way"))
    }

    @Test
    fun grantsLocalWebDavReadWithoutWritePermissions() {
        val payload = OpenListApiClient.readOnlyUserPayload("secret", 7)

        assertEquals(7L, payload.getLong("id"))
        assertEquals("sweetvideo", payload.getString("username"))
        assertEquals("/阿里云盘", payload.getString("base_path"))
        assertEquals(256, payload.getInt("permission"))
        assertEquals(0, payload.getInt("permission") and (1 shl 9))
        assertEquals(0, payload.getInt("permission") and (1 shl 3))
        assertEquals(0, payload.getInt("permission") and (1 shl 7))
    }

    @Test
    fun createsReadOnlyQuarkTvMountPayload() {
        val payload = OpenListApiClient.quarkStoragePayload(9)
        val addition = JSONObject(payload.getString("addition"))

        assertEquals(9L, payload.getLong("id"))
        assertEquals("QuarkTV", payload.getString("driver"))
        assertEquals("/夸克网盘", payload.getString("mount_path"))
        assertEquals("302_redirect", payload.getString("webdav_policy"))
        assertFalse(payload.getBoolean("web_proxy"))
        assertEquals("0", addition.getString("root_folder_id"))
        assertEquals("streaming", addition.getString("link_method"))
        assertEquals("", addition.getString("refresh_token"))
        assertEquals("", addition.getString("query_token"))
    }

    @Test
    fun migratesExistingQuarkMountToStreamingWithoutReplacingCredentials() {
        val existing = OpenListApiClient.quarkStoragePayload(9)
        val oldAddition = JSONObject(existing.getString("addition"))
            .put("link_method", "download")
            .put("refresh_token", "existing-refresh-token")
            .put("device_id", "stable-device")
        existing.put("addition", oldAddition.toString())

        val migrated = requireNotNull(OpenListApiClient.quarkStreamingStoragePayload(existing))
        val addition = JSONObject(migrated.getString("addition"))

        assertEquals(9L, migrated.getLong("id"))
        assertEquals("streaming", addition.getString("link_method"))
        assertEquals("existing-refresh-token", addition.getString("refresh_token"))
        assertEquals("stable-device", addition.getString("device_id"))
        assertEquals("download", JSONObject(existing.getString("addition")).getString("link_method"))
    }

    @Test
    fun doesNotRewriteQuarkMountAlreadyUsingStreaming() {
        assertEquals(
            null,
            OpenListApiClient.quarkStreamingStoragePayload(
                OpenListApiClient.quarkStoragePayload(9)
            )
        )
    }

    @Test
    fun extractsQuarkQrImageFromOpenListVerificationMessage() {
        val message = "need verify: <img src=\"data:image/jpeg;base64,YWJjZA==\"/>"

        assertEquals("YWJjZA==", OpenListApiClient.extractQuarkQrImage(message))
    }

    @Test
    fun parsesOnlyHttpsDirectMediaLinksAndPreservesProviderHeaders() {
        val link = OpenListApiClient.parseDirectLink(
            JSONObject()
                .put("raw_url", "https://cdn.example.com/video.mp4?token=fresh")
                .put("thumb", "https://img.example.com/video.jpg")
                .put("header", JSONObject().put("Referer", "https://pan.example.com/"))
        )

        assertEquals("https://cdn.example.com/video.mp4?token=fresh", link.url)
        assertEquals("https://pan.example.com/", link.requestHeaders["Referer"])
        assertEquals("identity", link.requestHeaders["Accept-Encoding"])
        assertEquals("https://img.example.com/video.jpg", link.thumbnailUrl)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInsecureExternalMediaLinks() {
        OpenListApiClient.parseDirectLink(
            JSONObject().put("url", "http://cdn.example.com/video.mp4")
        )
    }

    @Test
    fun createsProviderScopedReadOnlyUser() {
        val payload = OpenListApiClient.readOnlyUserPayload(
            password = "secret",
            id = 11,
            username = "sweetvideo_quark",
            basePath = "/夸克网盘"
        )

        assertEquals("sweetvideo_quark", payload.getString("username"))
        assertEquals("/夸克网盘", payload.getString("base_path"))
        assertEquals(256, payload.getInt("permission"))
    }
}
