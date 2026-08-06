package cn.yebing.sweetvideo.android.cloud.baidu

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BaiduSessionPolicyTest {
    @Test
    fun `stale request cannot clear newly authorized session`() {
        assertFalse(
            shouldClearBaiduSession(
                failedAccessToken = "expired-token",
                currentAccessToken = "new-token"
            )
        )
    }

    @Test
    fun `failed current token is cleared`() {
        assertTrue(
            shouldClearBaiduSession(
                failedAccessToken = "expired-token",
                currentAccessToken = "expired-token"
            )
        )
    }

    @Test
    fun `recognizes Baidu auth failures from API and HTTP`() {
        assertTrue(isBaiduAuthorizationFailure(errno = 111, httpCode = 200))
        assertTrue(isBaiduAuthorizationFailure(errno = 0, httpCode = 401))
        assertFalse(isBaiduAuthorizationFailure(errno = 0, httpCode = 500))
    }
}
