package cn.yebing.sweetvideo.android.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoItemTest {
    @Test
    fun `WebDAV cloud media can infer resolution from filename`() {
        val item = VideoItem(
            uri = "webdav://file/abc",
            title = "lesson_1080p.mp4",
            sourceType = VideoSourceType.ALIYUN_WEBDAV,
            remoteAccountId = "account",
            remotePath = "/lesson_1080p.mp4"
        )

        assertEquals("1080P", item.resolutionTag)
    }

    @Test
    fun standardLandscapeResolutionsUseExpectedLabels() {
        assertEquals("720P", resolutionTagFor(1280, 720))
        assertEquals("1080P", resolutionTagFor(1920, 1080))
        assertEquals("4K Ultra HD", resolutionTagFor(3840, 2160))
    }

    @Test
    fun portraitVideoUsesItsShortEdgeInsteadOfBeingOverstated() {
        assertEquals("720P", resolutionTagFor(720, 1280))
        assertEquals("1080P", resolutionTagFor(1080, 1920))
    }

    @Test
    fun missingDimensionsDoNotCreateAResolutionLabel() {
        assertNull(resolutionTagFor(0, 0))
        assertNull(resolutionTagFor(1920, 0))
    }

    @Test
    fun cloudQualityHintsAreNormalizedWithoutDimensions() {
        assertEquals("720P", normalizeResolutionTag("M3U8_AUTO_720P"))
        assertEquals("1080P", normalizeResolutionTag("1080p"))
        assertEquals("4K Ultra HD", normalizeResolutionTag("4k"))
    }

    @Test
    fun cloudDimensionHintsUseTheSameResolutionRules() {
        assertEquals("720P", normalizeResolutionTag("1280 x 720"))
        assertEquals("1080P", normalizeResolutionTag("1920×1080"))
        assertNull(normalizeResolutionTag(null))
    }

    @Test
    fun cloudVideoCanUseResolutionEmbeddedInItsFileName() {
        val video = VideoItem(
            uri = "baidupan://file/1",
            title = "英语课程_1080P.mp4",
            sourceType = VideoSourceType.BAIDU_NETDISK
        )

        assertEquals("1080P", video.resolutionTag)
    }

    @Test
    fun audioFormatsAreRecognizedWithoutInventingAResolution() {
        val audio = VideoItem(
            uri = "baidupan://file/2",
            title = "听力训练.flac",
            sourceType = VideoSourceType.BAIDU_NETDISK
        )
        val video = audio.copy(title = "听力训练.mp4")

        assertTrue(audio.isAudioItem)
        assertNull(audio.resolutionTag)
        assertFalse(video.isAudioItem)
    }
}
