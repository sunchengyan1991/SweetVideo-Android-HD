package cn.yebing.sweetvideo.android.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoSnapshotMigrationTest {
    @Test
    fun legacySnapshotWithoutAVersionIsRebuilt() {
        assertFalse(isCompatibleVideoSnapshotVersion(0))
    }

    @Test
    fun previousSnapshotVersionIsRebuilt() {
        assertFalse(
            isCompatibleVideoSnapshotVersion(CURRENT_VIDEO_SNAPSHOT_VERSION - 1)
        )
    }

    @Test
    fun currentSnapshotVersionCanBeReused() {
        assertTrue(
            isCompatibleVideoSnapshotVersion(CURRENT_VIDEO_SNAPSHOT_VERSION)
        )
    }
}
