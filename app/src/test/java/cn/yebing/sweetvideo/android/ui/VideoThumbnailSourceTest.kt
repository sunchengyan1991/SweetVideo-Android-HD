package cn.yebing.sweetvideo.android.ui

import cn.yebing.sweetvideo.android.model.VideoItem
import cn.yebing.sweetvideo.android.model.VideoSourceType
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoThumbnailSourceTest {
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
}
