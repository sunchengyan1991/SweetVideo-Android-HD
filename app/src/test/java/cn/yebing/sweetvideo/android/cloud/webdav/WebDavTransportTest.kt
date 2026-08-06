package cn.yebing.sweetvideo.android.cloud.webdav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavTransportTest {
    @Test
    fun recognizesOnlyLoopbackHosts() {
        assertTrue(isLoopbackHost("127.0.0.1"))
        assertTrue(isLoopbackHost("localhost"))
        assertTrue(isLoopbackHost("::1"))
        assertFalse(isLoopbackHost("192.168.1.2"))
        assertFalse(isLoopbackHost("example.org"))
        assertFalse(isLoopbackHost(null))
    }

    @Test
    fun selectsHttpsRedirectForDirectOfflineCache() {
        val result = selectWebDavDownloadLocation(
            sourceUrl = "http://127.0.0.1:5244/dav/lesson.mp4",
            sourceHeaders = mapOf("Authorization" to "Basic secret"),
            responseCode = 302,
            redirectLocation = "https://cdn.aliyundrive.com/file?token=value"
        )

        assertTrue(result.isDirect)
        assertEquals("https://cdn.aliyundrive.com/file?token=value", result.url)
        assertFalse("Authorization" in result.requestHeaders)
        assertEquals("identity", result.requestHeaders["Accept-Encoding"])
    }

    @Test
    fun keepsAuthenticatedWebDavUrlWhenThereIsNoSafeRedirect() {
        val result = selectWebDavDownloadLocation(
            sourceUrl = "http://127.0.0.1:5244/dav/lesson.mp4",
            sourceHeaders = mapOf("Authorization" to "Basic secret"),
            responseCode = 200,
            redirectLocation = null
        )

        assertFalse(result.isDirect)
        assertEquals("Basic secret", result.requestHeaders["Authorization"])
        assertEquals("identity", result.requestHeaders["Accept-Encoding"])
    }

    @Test
    fun rejectsInsecureExternalRedirectForOfflineCache() {
        val result = selectWebDavDownloadLocation(
            sourceUrl = "http://127.0.0.1:5244/dav/lesson.mp4",
            sourceHeaders = mapOf("Authorization" to "Basic secret"),
            responseCode = 302,
            redirectLocation = "http://example.org/file"
        )

        assertFalse(result.isDirect)
        assertEquals("http://127.0.0.1:5244/dav/lesson.mp4", result.url)
    }
}
