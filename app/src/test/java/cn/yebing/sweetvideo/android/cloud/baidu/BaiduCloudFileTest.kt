package cn.yebing.sweetvideo.android.cloud.baidu

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BaiduCloudFileTest {
    @Test
    fun supportedVideoAndAudioFilesArePlayableMedia() {
        val video = file("lesson.mp4")
        val audio = file("listening.m4a")

        assertTrue(video.isVideo)
        assertTrue(video.isPlayableMedia)
        assertTrue(audio.isAudio)
        assertTrue(audio.isPlayableMedia)
    }

    @Test
    fun unsupportedFilesAndDirectoriesAreNotPlayableMedia() {
        assertFalse(file("subtitle.srt").isPlayableMedia)
        assertFalse(file("music.mp3", isDirectory = true).isPlayableMedia)
    }

    private fun file(name: String, isDirectory: Boolean = false) = BaiduCloudFile(
        fsId = 1,
        path = "/courses/$name",
        name = name,
        isDirectory = isDirectory
    )
}
