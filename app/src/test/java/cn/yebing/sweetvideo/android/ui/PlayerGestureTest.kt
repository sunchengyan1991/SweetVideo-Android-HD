package cn.yebing.sweetvideo.android.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerGestureTest {
    @Test
    fun horizontalDragInLowerHalfControlsPlaybackProgress() {
        assertEquals(
            GestureKind.SEEK,
            classifyPlayerGesture(
                startX = 500f,
                startY = 700f,
                screenWidth = 1_000f,
                screenHeight = 1_000f,
                totalDragX = 240f,
                totalDragY = 30f
            )
        )
    }

    @Test
    fun horizontalDragInUpperHalfDoesNotSeek() {
        assertNull(
            classifyPlayerGesture(
                startX = 500f,
                startY = 300f,
                screenWidth = 1_000f,
                screenHeight = 1_000f,
                totalDragX = 240f,
                totalDragY = 30f
            )
        )
    }

    @Test
    fun verticalDragUsesTheLeftOrRightSideEvenInTheLowerHalf() {
        assertEquals(
            GestureKind.BRIGHTNESS,
            classifyPlayerGesture(
                startX = 200f,
                startY = 700f,
                screenWidth = 1_000f,
                screenHeight = 1_000f,
                totalDragX = 20f,
                totalDragY = -180f
            )
        )
        assertEquals(
            GestureKind.VOLUME,
            classifyPlayerGesture(
                startX = 800f,
                startY = 700f,
                screenWidth = 1_000f,
                screenHeight = 1_000f,
                totalDragX = 20f,
                totalDragY = -180f
            )
        )
    }

    @Test
    fun diagonalMovementWaitsUntilOneDirectionClearlyWins() {
        assertNull(
            classifyPlayerGesture(
                startX = 200f,
                startY = 700f,
                screenWidth = 1_000f,
                screenHeight = 1_000f,
                totalDragX = 100f,
                totalDragY = 100f
            )
        )
    }

    @Test
    fun seekDistanceIsRelativeToTheVideoDurationAndClamped() {
        assertEquals(
            450_000L,
            gestureSeekTarget(
                startPositionMs = 300_000L,
                totalDragX = 250f,
                screenWidth = 1_000f,
                durationMs = 600_000L
            )
        )
        assertEquals(
            0L,
            gestureSeekTarget(
                startPositionMs = 30_000L,
                totalDragX = -1_000f,
                screenWidth = 1_000f,
                durationMs = 600_000L
            )
        )
        assertEquals(
            600_000L,
            gestureSeekTarget(
                startPositionMs = 590_000L,
                totalDragX = 1_000f,
                screenWidth = 1_000f,
                durationMs = 600_000L
            )
        )
    }

    @Test
    fun upwardVerticalDragRaisesTheSettingAndClampsIt() {
        assertEquals(
            0.86f,
            verticalGestureValue(
                startValue = 0.5f,
                totalDragY = -200f,
                screenHeight = 1_000f
            ),
            0.0001f
        )
        assertEquals(
            1f,
            verticalGestureValue(
                startValue = 0.9f,
                totalDragY = -200f,
                screenHeight = 1_000f
            ),
            0.0001f
        )
    }
}
