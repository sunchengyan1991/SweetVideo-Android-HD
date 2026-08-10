package cn.yebing.sweetvideo.android.ui

import cn.yebing.sweetvideo.android.model.VideoItem
import cn.yebing.sweetvideo.android.model.VideoSourceType
import cn.yebing.sweetvideo.android.data.OfflineCacheState
import cn.yebing.sweetvideo.android.data.OfflineCacheStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoThumbnailSourceTest {
    @Test
    fun cacheProgressShowsTransferredBytesBelowOnePercent() {
        val status = OfflineCacheStatus(
            videoUri = "webdav://file/1",
            state = OfflineCacheState.DOWNLOADING,
            downloadedBytes = 5L * 1024L * 1024L,
            totalBytes = 2L * 1024L * 1024L * 1024L
        )

        assertEquals("<1% · 5 MB / 2.0 GB", cacheProgressText(status))
    }

    @Test
    fun remoteThumbnailSamplingSkipsPastBlackIntros() {
        val times = thumbnailFrameTimesUs(durationMs = 120_000L)

        assertEquals(9_600_000L, times.first())
        assertTrue(times.contains(5_000_000L))
        assertTrue(times.contains(0L))
    }

    @Test
    fun cachedFileIsPreferredOverAnExpiringRemotePreview() {
        val video = VideoItem(
            uri = "baidupan://file/42",
            title = "lesson.mp4",
            sourceType = VideoSourceType.BAIDU_NETDISK,
            thumbnailSourceUri = "https://d.pcs.baidu.com/file?access_token=temporary"
        )

        assertEquals(
            listOf(
                "file:///cache/lesson.mp4",
                "https://d.pcs.baidu.com/file?access_token=temporary"
            ),
            thumbnailVideoSources(video, "file:///cache/lesson.mp4")
        )
    }

    @Test
    fun virtualBaiduUriIsNeverPassedToMediaMetadataRetriever() {
        val video = VideoItem(
            uri = "baidupan://file/42",
            title = "lesson.mp4",
            sourceType = VideoSourceType.BAIDU_NETDISK
        )

        assertEquals(emptyList<String>(), thumbnailVideoSources(video, null))
    }

    @Test
    fun localVideoFallsBackToItsOwnUri() {
        val video = VideoItem(
            uri = "content://media/external/video/42",
            title = "lesson.mp4"
        )

        assertEquals(listOf(video.uri), thumbnailVideoSources(video, null))
    }

    @Test
    fun quarkThumbnailDoesNotReceiveBaiduReferer() {
        val headers = thumbnailNetworkHeaders(
            "https://image.quark.cn/thumbnail.jpg",
            mapOf("Accept-Encoding" to "identity")
        )

        assertEquals(null, headers["Referer"])
        assertEquals("identity", headers["Accept-Encoding"])
    }

    @Test
    fun baiduThumbnailRetainsRequiredReferer() {
        val headers = thumbnailNetworkHeaders(
            "https://pcs.baidu.com/thumbnail.jpg",
            emptyMap()
        )

        assertEquals("https://pan.baidu.com/", headers["Referer"])
    }
}
