package cn.yebing.sweetvideo.android.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerSeekRecoveryTest {
    @Test
    fun pendingCloudSeekWinsWhenPlayerFallsBackToZero() {
        assertEquals(
            420_000L,
            cloudPlaybackRecoveryPosition(
                pendingSeekPositionMs = 420_000L,
                uiPositionMs = 0,
                playerPositionMs = 0
            )
        )
    }

    @Test
    fun backwardCloudSeekWinsOverTheStalePlayingPosition() {
        assertEquals(
            120_000L,
            cloudPlaybackRecoveryPosition(
                pendingSeekPositionMs = 120_000L,
                uiPositionMs = 1_200_000L,
                playerPositionMs = 1_200_000L
            )
        )
    }

    @Test
    fun lastUiPositionIsKeptWhenThereIsNoPendingSeek() {
        assertEquals(
            315_000L,
            cloudPlaybackRecoveryPosition(
                pendingSeekPositionMs = -1,
                uiPositionMs = 315_000L,
                playerPositionMs = 0
            )
        )
    }

    @Test
    fun silentFallbackToZeroRequestsACloudUrlRefresh() {
        assertEquals(
            true,
            shouldRetryCloudSeekAfterFallback(
                pendingSeekPositionMs = 420_000L,
                observedPositionMs = 0,
                playbackReady = true,
                elapsedSinceSeekMs = 3_000L
            )
        )
    }

    @Test
    fun cloudSeekIsNotRetriedBeforeTheGracePeriod() {
        assertEquals(
            false,
            shouldRetryCloudSeekAfterFallback(
                pendingSeekPositionMs = 420_000L,
                observedPositionMs = 0,
                playbackReady = true,
                elapsedSinceSeekMs = 1_000L
            )
        )
    }

    @Test
    fun progressingPastTheCloudSeekTargetConfirmsTheSeek() {
        assertEquals(
            true,
            cloudSeekHasSettled(
                pendingSeekPositionMs = 420_000L,
                observedPositionMs = 423_000L,
                playbackReady = true
            )
        )
    }
}
