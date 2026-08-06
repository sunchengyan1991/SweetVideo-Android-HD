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
}
