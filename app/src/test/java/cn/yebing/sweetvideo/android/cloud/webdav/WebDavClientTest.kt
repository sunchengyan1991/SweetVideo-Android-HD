package cn.yebing.sweetvideo.android.cloud.webdav

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavClientTest {
    @Test
    fun `download resolver retries with ranged GET when HEAD hides redirect`() = runBlocking {
        val requests = mutableListOf<Pair<String, String?>>()
        val httpClient = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request.method to request.header("Range")
            val rangedGet = request.method == "GET"
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(if (rangedGet) 302 else 200)
                .message(if (rangedGet) "Found" else "OK")
                .apply {
                    if (rangedGet) header(
                        "Location",
                        "https://cdn.aliyundrive.com/video.mp4?token=direct"
                    )
                }
                .body("".toResponseBody())
                .build()
        }.build()
        val account = WebDavAccount(
            id = "account",
            name = "阿里云盘",
            baseUrl = "https://example.com/dav/",
            username = "reader",
            password = "secret"
        )

        val location = WebDavClient(httpClient).resolveDownloadLocation(
            account,
            "/lesson.mp4"
        )

        assertEquals(listOf("HEAD" to null, "GET" to "bytes=0-0"), requests)
        assertTrue(location.isDirect)
        assertEquals(
            "https://cdn.aliyundrive.com/video.mp4?token=direct",
            location.url
        )
    }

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
    fun `directory requests prefer collection slash and retain compatibility fallback`() {
        val account = WebDavAccount(
            id = "account",
            name = "阿里云盘",
            baseUrl = "https://example.com/dav/",
            username = "reader",
            password = "secret"
        )

        assertEquals(
            listOf(
                "https://example.com/dav/%E8%AF%BE%E7%A8%8B/",
                "https://example.com/dav/%E8%AF%BE%E7%A8%8B"
            ),
            WebDavClient().directoryRequestUrls(account, "/课程")
        )
    }

    @Test
    fun `directory request retries legacy url after collection slash 404`() = runBlocking {
        val requestedUrls = mutableListOf<String>()
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <d:multistatus xmlns:d="DAV:">
              <d:response>
                <d:href>/dav/C%2B%2B</d:href>
                <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/C%2B%2B/Lesson%2B1.mp4</d:href>
                <d:propstat><d:prop>
                  <d:resourcetype/>
                  <d:getcontenttype>video/mp4</d:getcontenttype>
                </d:prop></d:propstat>
              </d:response>
            </d:multistatus>
        """.trimIndent()
        val httpClient = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requestedUrls += request.url.toString()
            val code = if (requestedUrls.size == 1) 404 else 207
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code == 404) "Not Found" else "Multi-Status")
                .body(
                    (if (code == 207) xml else "").toResponseBody(
                        "application/xml".toMediaType()
                    )
                )
                .build()
        }.build()
        val account = WebDavAccount(
            id = "account",
            name = "阿里云盘",
            baseUrl = "https://example.com/dav/",
            username = "reader",
            password = "secret"
        )

        val files = WebDavClient(httpClient).listDirectory(account, "/C++")

        assertEquals(
            listOf(
                "https://example.com/dav/C%2B%2B/",
                "https://example.com/dav/C%2B%2B"
            ),
            requestedUrls
        )
        assertEquals(listOf("/C++/Lesson+1.mp4"), files.map(WebDavCloudFile::path))
    }

    @Test
    fun `decodes WebDAV href without treating plus as space`() {
        val client = WebDavClient()

        assertEquals(
            "/dav/C++/Lesson+1.mp4",
            client.decodeHrefPath("/dav/C++/Lesson+1.mp4")
        )
        assertEquals(
            "/dav/C++/Lesson+1.mp4",
            client.decodeHrefPath("/dav/C%2B%2B/Lesson%2B1.mp4")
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

    @Test
    fun `collapses overlapping WebDAV directory selections`() {
        assertEquals(
            listOf("/课程", "/资料"),
            collapseWebDavDirectoryRoots(
                listOf("/课程/第一章", "/资料", "/课程", "/课程/第二章")
            )
        )
        assertEquals(
            listOf("/"),
            collapseWebDavDirectoryRoots(listOf("/课程", "/"))
        )
    }
}
