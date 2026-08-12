package cn.yebing.sweetvideo.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuarkRangePlanTest {
    @Test
    fun threeRangesCoverTheWholeFileWithoutOverlap() {
        val ranges = QuarkRangePlan.create(totalBytes = 49L * 1024 * 1024, requestedSegments = 3)

        assertEquals(3, ranges.size)
        assertEquals(0L, ranges.first().start)
        assertEquals(49L * 1024 * 1024 - 1, ranges.last().endInclusive)
        assertEquals(49L * 1024 * 1024, ranges.sumOf(HttpByteRange::length))
        ranges.zipWithNext().forEach { (left, right) ->
            assertEquals(left.endInclusive + 1, right.start)
        }
    }

    @Test
    fun unevenFilesDistributeTheRemainderAcrossEarlyRanges() {
        assertEquals(
            listOf(
                HttpByteRange(0, 3),
                HttpByteRange(4, 6),
                HttpByteRange(7, 9)
            ),
            QuarkRangePlan.create(totalBytes = 10, requestedSegments = 3)
        )
    }

    @Test
    fun contentRangeParserRequiresAKnownPositiveTotal() {
        assertEquals(51_380_224L, QuarkRangePlan.totalFromContentRange("bytes 0-0/51380224"))
        assertNull(QuarkRangePlan.totalFromContentRange("bytes 0-0/*"))
        assertNull(QuarkRangePlan.totalFromContentRange(null))
    }

    @Test
    fun hlsRoutesAreNeverTreatedAsParallelFileDownloads() {
        assertTrue(QuarkRangePlan.isHlsUrl("https://cdn.example.com/media.m3u8?token=secret"))
        assertTrue(QuarkRangePlan.isHlsUrl("https://cdn.example.com/MEDIA.M3U8#video"))
        assertFalse(QuarkRangePlan.isHlsUrl("https://cdn.example.com/video.mp4?token=secret"))
    }

    @Test
    fun hlsPlaylistKeepsSegmentOrder() {
        val playlist = QuarkHlsPlaylist.parse(
            """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXTINF:5.0,
            segment-0.ts
            #EXTINF:5.0,
            https://cdn.example.com/segment-1.ts?token=abc
            #EXT-X-ENDLIST
            """.trimIndent()
        )

        assertEquals(
            listOf("segment-0.ts", "https://cdn.example.com/segment-1.ts?token=abc"),
            playlist.segmentUris
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun encryptedHlsPlaylistIsRejectedInsteadOfProducingCorruptCache() {
        QuarkHlsPlaylist.parse(
            """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="key.bin"
            #EXTINF:5.0,
            segment-0.ts
            """.trimIndent()
        )
    }
}
