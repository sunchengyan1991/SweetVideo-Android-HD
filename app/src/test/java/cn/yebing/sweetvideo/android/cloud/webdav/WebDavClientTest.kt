package cn.yebing.sweetvideo.android.cloud.webdav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavClientTest {
    @Test
    fun `normalizes OpenList root to dav endpoint`() {
        assertEquals("https://example.com/dav/", normalizeWebDavBaseUrl("example.com"))
        assertEquals(
            "https://example.com/dav/",
            normalizeWebDavBaseUrl("https://example.com/dav")
        )
    }

    @Test
    fun `preserves custom WebDAV subpath`() {
        assertEquals(
            "https://example.com/cloud/webdav/",
            normalizeWebDavBaseUrl("https://example.com/cloud/webdav")
        )
    }

    @Test
    fun `builds encoded playback url`() {
        val account = WebDavAccount(
            id = "account",
            name = "阿里云盘",
            baseUrl = "https://example.com/dav/",
            username = "reader",
            password = "secret"
        )
        assertEquals(
            "https://example.com/dav/%E8%AF%BE%E7%A8%8B/Lesson%201.mp4",
            WebDavClient().playbackUrl(account, "/课程/Lesson 1.mp4")
        )
    }

    @Test
    fun `basic authorization uses UTF-8 credentials`() {
        assertEquals(
            "Basic dXNlcjpwYXNz",
            basicAuthHeaders("user", "pass")["Authorization"]
        )
    }

    @Test
    fun `parses OpenList multistatus and skips requested directory`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <d:multistatus xmlns:d="DAV:">
              <d:response>
                <d:href>/dav/%E8%AF%BE%E7%A8%8B/</d:href>
                <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/%E8%AF%BE%E7%A8%8B/%E7%AC%AC%E4%B8%80%E8%AF%BE.mp4</d:href>
                <d:propstat><d:prop>
                  <d:resourcetype/>
                  <d:getcontentlength>1048576</d:getcontentlength>
                  <d:getcontenttype>video/mp4</d:getcontenttype>
                </d:prop></d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/%E8%AF%BE%E7%A8%8B/%E9%9F%B3%E9%A2%91/</d:href>
                <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat>
              </d:response>
            </d:multistatus>
        """.trimIndent().toByteArray()

        val files = WebDavClient().parseMultiStatus(xml, "account", "/课程")

        assertEquals(2, files.size)
        assertTrue(files.first().isDirectory)
        assertEquals("/课程/音频", files.first().path)
        assertEquals("第一课.mp4", files.last().name)
        assertEquals(1_048_576L, files.last().sizeBytes)
        assertTrue(files.last().isPlayableMedia)
    }

    @Test
    fun `recognizes cloud audio extensions`() {
        val audio = WebDavCloudFile(
            accountId = "account",
            path = "/music/lesson.flac",
            name = "lesson.flac",
            isDirectory = false
        )
        assertTrue(audio.isAudio)
        assertTrue(audio.isPlayableMedia)
        assertFalse(audio.isVideo)
    }

    @Test
    fun `stable uri is account and path specific`() {
        val first = WebDavCloudFile("a", "/one.mp4", "one.mp4", false)
        val same = WebDavCloudFile("a", "/one.mp4", "renamed.mp4", false)
        val other = WebDavCloudFile("b", "/one.mp4", "one.mp4", false)
        assertEquals(first.stableUri, same.stableUri)
        assertTrue(first.stableUri != other.stableUri)
    }
}
