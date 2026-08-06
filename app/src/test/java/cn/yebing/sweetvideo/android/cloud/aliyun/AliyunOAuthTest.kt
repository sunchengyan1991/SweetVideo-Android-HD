package cn.yebing.sweetvideo.android.cloud.aliyun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class AliyunOAuthTest {
    @Test
    fun parsesOpenListCallbackFragment() {
        val payload = Base64.getEncoder().encodeToString(
            """{"access_token":"access","refresh_token":"refresh"}"""
                .toByteArray(Charsets.UTF_8)
        )

        assertEquals(
            AliyunOAuthResult("access", "refresh"),
            parseAliyunOAuthResult("https://api.oplist.org/#$payload")
        )
    }

    @Test
    fun parsesRawBase64FragmentContainingPlus() {
        val payload = Base64.getEncoder().encodeToString(
            """{"access_token":"access>","refresh_token":"refresh"}"""
                .toByteArray(Charsets.UTF_8)
        )
        assertTrue(payload.contains('+'))

        assertEquals(
            AliyunOAuthResult("access>", "refresh"),
            parseAliyunOAuthResult("https://api.oplist.org/#$payload")
        )
    }

    @Test
    fun rejectsMissingOrIncompleteCallback() {
        assertNull(parseAliyunOAuthResult("https://api.oplist.org/"))
        val payload = Base64.getEncoder().encodeToString(
            """{"access_token":"access"}""".toByteArray(Charsets.UTF_8)
        )
        assertNull(parseAliyunOAuthResult("https://api.oplist.org/#$payload"))
    }

    @Test
    fun parsesAuthorizationEndpointJsonBeforeOpeningWebView() {
        val authorizeUrl = "https://openapi.aliyundrive.com/oauth/authorize?" +
            "client_id=test&redirect_uri=https%3A%2F%2Fapi.oplist.org%2Falicloud%2Fcallback"

        assertEquals(
            authorizeUrl,
            parseAliyunAuthorizationResponse("""{"text":"$authorizeUrl"}""")
        )
    }

    @Test
    fun authorizationSessionKeepsRelayCookiesForCallback() {
        val session = AliyunAuthorizationSession(
            url = "https://openapi.aliyundrive.com/oauth/authorize",
            cookies = listOf("session=secret; Path=/alicloud; Secure; HttpOnly")
        )

        assertEquals(1, session.cookies.size)
        assertTrue(session.cookies.single().startsWith("session="))
    }

    @Test
    fun rejectsUnsafeAuthorizationEndpointUrls() {
        assertNull(
            parseAliyunAuthorizationResponse(
                "{\"text\":\"http://openapi.aliyundrive.com/oauth\"}"
            )
        )
        assertNull(
            parseAliyunAuthorizationResponse("{\"text\":\"https://example.org/oauth\"}")
        )
        assertNull(parseAliyunAuthorizationResponse("{\"text\":\"not-a-url\"}"))
    }

    @Test
    fun onlyAllowsExpectedAuthorizationHosts() {
        assertTrue(isAllowedAliyunAuthHost("api.oplist.org"))
        assertTrue(isAllowedAliyunAuthHost("openapi.aliyundrive.com"))
        assertTrue(isAllowedAliyunAuthHost("passport.alipan.com"))
        assertTrue(isAllowedAliyunAuthHost("login.aliyun.com"))
        assertFalse(isAllowedAliyunAuthHost("aliyundrive.com.example.org"))
        assertFalse(isAllowedAliyunAuthHost("example.org"))
    }
}
