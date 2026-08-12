package cn.yebing.sweetvideo.android.ui

import cn.yebing.sweetvideo.android.model.VideoItem
import cn.yebing.sweetvideo.android.model.VideoSourceType
import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerSeekRecoveryTest {
    @Test
    fun stalledCloudStartupRequestsFreshDirectUrl() {
        assertEquals(
            true,
            shouldRetryCloudStartup(
                remoteStreaming = true,
                playbackState = Player.STATE_BUFFERING,
                observedPositionMs = 0,
                elapsedBufferingMs = 12_500
            )
        )
    }

    @Test
    fun localOrShortBufferingDoesNotRefreshCloudUrl() {
        assertEquals(
            false,
            shouldRetryCloudStartup(
                remoteStreaming = false,
                playbackState = Player.STATE_BUFFERING,
                observedPositionMs = 0,
                elapsedBufferingMs = 30_000
            )
        )
        assertEquals(
            false,
            shouldRetryCloudStartup(
                remoteStreaming = true,
                playbackState = Player.STATE_BUFFERING,
                observedPositionMs = 0,
                elapsedBufferingMs = 5_000
            )
        )
    }

    @Test
    fun longMidStreamCloudBufferingRequestsFreshDirectUrl() {
        assertEquals(
            true,
            shouldRetryCloudRebuffer(
                remoteStreaming = true,
                playbackState = Player.STATE_BUFFERING,
                playWhenReady = true,
                elapsedBufferingMs = 10_500,
                positionMs = 30_000
            )
        )
    }

    @Test
    fun pausedOrStartupBufferingDoesNotTriggerMidStreamRefresh() {
        assertEquals(
            false,
            shouldRetryCloudRebuffer(
                remoteStreaming = true,
                playbackState = Player.STATE_BUFFERING,
                playWhenReady = false,
                elapsedBufferingMs = 30_000,
                positionMs = 30_000
            )
        )
        assertEquals(
            false,
            shouldRetryCloudRebuffer(
                remoteStreaming = true,
                playbackState = Player.STATE_BUFFERING,
                playWhenReady = true,
                elapsedBufferingMs = 30_000,
                positionMs = 0
            )
        )
    }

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

    @Test
    fun sameRemoteUrlIsReloadedWhenItCarriesThePendingSeekPosition() {
        assertEquals(
            true,
            shouldApplyCloudPlaybackUpdate(
                activePlaybackUri = "https://d.pcs.baidu.com/file/42",
                activePositionMs = 0,
                activeRequestId = 0,
                incomingPlaybackUri = "https://d.pcs.baidu.com/file/42",
                incomingPositionMs = 420_000L,
                incomingRequestId = 1,
                pendingSeekPositionMs = 420_000L
            )
        )
    }

    @Test
    fun sameCachedUriIsReloadedWhenItCarriesThePendingSeekPosition() {
        assertEquals(
            true,
            shouldApplyCloudPlaybackUpdate(
                activePlaybackUri = "file:///data/user/0/cache/lesson.mp4",
                activePositionMs = 0,
                activeRequestId = 0,
                incomingPlaybackUri = "file:///data/user/0/cache/lesson.mp4",
                incomingPositionMs = 120_000L,
                incomingRequestId = 1,
                pendingSeekPositionMs = 120_000L
            )
        )
    }

    @Test
    fun retryRequestReloadsEvenWhenUriAndSavedPositionAreUnchanged() {
        assertEquals(
            true,
            shouldApplyCloudPlaybackUpdate(
                activePlaybackUri = "https://d.pcs.baidu.com/file/42",
                activePositionMs = 420_000L,
                activeRequestId = 0,
                incomingPlaybackUri = "https://d.pcs.baidu.com/file/42",
                incomingPositionMs = 420_000L,
                incomingRequestId = 1,
                pendingSeekPositionMs = 420_000L
            )
        )
    }

    @Test
    fun unchangedPlaybackSourceDoesNotReloadWithoutPendingSeek() {
        assertEquals(
            false,
            shouldApplyCloudPlaybackUpdate(
                activePlaybackUri = "https://d.pcs.baidu.com/file/42",
                activePositionMs = 0,
                activeRequestId = 0,
                incomingPlaybackUri = "https://d.pcs.baidu.com/file/42",
                incomingPositionMs = 0,
                incomingRequestId = 0,
                pendingSeekPositionMs = -1L
            )
        )
    }

    @Test
    fun savedCloudProgressStartsAsAPendingRecoveryTarget() {
        assertEquals(
            315_000L,
            initialRemoteSeekPosition(
                VideoItem(
                    uri = "baidupan://file/42",
                    title = "lesson.mp4",
                    positionMs = 315_000L,
                    sourceType = VideoSourceType.BAIDU_NETDISK,
                    playbackUri = "https://d.pcs.baidu.com/file/42"
                )
            )
        )
    }

    @Test
    fun localVideoDoesNotCreateACloudRecoveryTarget() {
        assertEquals(
            -1L,
            initialRemoteSeekPosition(
                VideoItem(
                    uri = "file:///lesson.mp4",
                    title = "lesson.mp4",
                    positionMs = 315_000L
                )
            )
        )
    }

    @Test
    fun cachedCloudVideoUsesTheLocalSeekPath() {
        val cachedVideo = VideoItem(
            uri = "baidupan://file/42",
            title = "lesson.mp4",
            positionMs = 315_000L,
            sourceType = VideoSourceType.BAIDU_NETDISK,
            playbackUri = "file:///data/user/0/cache/lesson.mp4"
        )

        assertEquals(false, usesRemoteCloudStreaming(cachedVideo))
        assertEquals(-1L, initialRemoteSeekPosition(cachedVideo))
    }

    @Test
    fun uncachedCloudVideoUsesTheRemoteSeekRecoveryPath() {
        assertEquals(
            true,
            usesRemoteCloudStreaming(
                VideoItem(
                    uri = "baidupan://file/42",
                    title = "lesson.mp4",
                    sourceType = VideoSourceType.BAIDU_NETDISK,
                    playbackUri = "https://d.pcs.baidu.com/file/42"
                )
            )
        )
    }

    @Test
    fun unresolvedCloudSeekPersistsOnlyTheLastRealPosition() {
        assertEquals(
            30_000L,
            playbackPositionForPersistence(
                requiresRemoteSeekConfirmation = true,
                pendingSeekPositionMs = 420_000L,
                playerPositionMs = 0,
                lastReliablePositionMs = 30_000L
            )
        )
    }

    @Test
    fun localPlaybackStillUsesThePlayersRealPosition() {
        assertEquals(
            0L,
            playbackPositionForPersistence(
                requiresRemoteSeekConfirmation = false,
                pendingSeekPositionMs = -1L,
                playerPositionMs = 0,
                lastReliablePositionMs = 420_000L
            )
        )
    }

    @Test
    fun cloudPlaybackUsesTheRealPositionAfterReachingTheTarget() {
        assertEquals(
            422_000L,
            playbackPositionForPersistence(
                requiresRemoteSeekConfirmation = true,
                pendingSeekPositionMs = 420_000L,
                playerPositionMs = 422_000L,
                lastReliablePositionMs = 30_000L
            )
        )
    }
}
