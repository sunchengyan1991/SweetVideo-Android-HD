@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package cn.yebing.sweetvideo.android.ui

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.util.Rational
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import cn.yebing.sweetvideo.android.model.VideoItem
import cn.yebing.sweetvideo.android.model.VideoSourceType
import cn.yebing.sweetvideo.android.model.cloudLabel
import cn.yebing.sweetvideo.android.model.isWebDav
import cn.yebing.sweetvideo.android.model.formatDuration
import kotlinx.coroutines.delay
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToLong

@Composable
@androidx.media3.common.util.UnstableApi
fun PlayerScreen(
    video: VideoItem,
    playlist: List<VideoItem>,
    keepScreenOn: Boolean,
    gestureControl: Boolean,
    onBack: () -> Unit,
    onSaveProgress: (uri: String, positionMs: Long, durationMs: Long) -> Unit,
    onFlushProgress: (uri: String, positionMs: Long, durationMs: Long) -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onRetryCloudPlayback: (VideoItem, Long) -> Unit
) {
    val context = LocalContext.current
    val activity = context as Activity
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var activeVideo by remember(video.uri) { mutableStateOf(video) }
    val player = remember(video.sourceType, video.remoteAccountId, video.requestHeaders) {
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .setTsExtractorMode(TsExtractor.MODE_MULTI_PMT)
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
            )
            .setTsExtractorTimestampSearchBytes(32 * 1024 * 1024)
        val networkDispatcher = Dispatcher().apply {
            maxRequests = 12
            maxRequestsPerHost = 6
        }
        val httpClient = OkHttpClient.Builder()
            .dispatcher(networkDispatcher)
            .connectionPool(ConnectionPool(6, 3, TimeUnit.MINUTES))
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
        val httpDataSourceFactory = OkHttpDataSource.Factory(httpClient)
            .setUserAgent(
                if (video.sourceType.isWebDav) {
                    "SweetVideo-Android/1.0 WebDAV"
                } else {
                    "pan.baidu.com"
                }
            )
            .setDefaultRequestProperties(video.requestHeaders)
            .setTransferListener(
                object : TransferListener {
                    override fun onTransferInitializing(
                        source: DataSource,
                        dataSpec: DataSpec,
                        isNetwork: Boolean
                    ) = Unit

                    override fun onTransferStart(
                        source: DataSource,
                        dataSpec: DataSpec,
                        isNetwork: Boolean
                    ) {
                        if (isNetwork) {
                            Log.d(
                                PLAYER_LOG_TAG,
                                "network request bytePosition=${dataSpec.position} " +
                                    "length=${dataSpec.length}"
                            )
                        }
                    }

                    override fun onBytesTransferred(
                        source: DataSource,
                        dataSpec: DataSpec,
                        isNetwork: Boolean,
                        bytesTransferred: Int
                    ) = Unit

                    override fun onTransferEnd(
                        source: DataSource,
                        dataSpec: DataSpec,
                        isNetwork: Boolean
                    ) = Unit
                }
            )
        // Offline files have their own explicit cache. Streaming through
        // SimpleCache here can reuse a stale partial span after a Range seek,
        // which some tablet builds silently resolve by restarting at byte 0.
        val dataSourceFactory = DefaultDataSource.Factory(context, httpDataSourceFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(
            dataSourceFactory,
            extractorsFactory
        )
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                30_000,
                120_000,
                2_000,
                5_000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .setBackBuffer(120_000, true)
            .build()
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .build()
            .apply {
            repeatMode = Player.REPEAT_MODE_OFF
            setSeekParameters(SeekParameters.CLOSEST_SYNC)
        }
    }
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsLocked by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var playRequested by remember { mutableStateOf(true) }
    var playbackState by remember { mutableIntStateOf(Player.STATE_IDLE) }
    var bufferingStartedAt by remember(video.uri) { mutableLongStateOf(0L) }
    var bufferingElapsedMs by remember(video.uri) { mutableLongStateOf(0L) }
    var currentPosition by remember {
        mutableLongStateOf(
            if (usesRemoteCloudStreaming(video)) 0 else video.positionMs
        )
    }
    var duration by remember { mutableLongStateOf(video.durationMs.coerceAtLeast(1)) }
    var speed by remember { mutableFloatStateOf(1f) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var resizeModeBeforeFullscreen by remember {
        mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT)
    }
    var fullscreenFill by remember { mutableStateOf(false) }
    var playerView by remember { mutableStateOf<PlayerView?>(null) }
    var gestureKind by remember { mutableStateOf<GestureKind?>(null) }
    var gestureValue by remember { mutableFloatStateOf(0f) }
    var gestureSeekPosition by remember { mutableLongStateOf(video.positionMs) }
    var gestureSeekDelta by remember { mutableLongStateOf(0L) }
    var cloudRefreshAttempts by remember(video.uri) { mutableIntStateOf(0) }
    var playerSeekEnforcementAttempts by remember(video.uri) { mutableIntStateOf(0) }
    var pendingCloudSeekPosition by remember(video.uri) {
        mutableLongStateOf(initialRemoteSeekPosition(video))
    }
    var pendingCloudSeekStartedAt by remember(video.uri) {
        mutableLongStateOf(
            if (initialRemoteSeekPosition(video) >= 0) {
                SystemClock.elapsedRealtime()
            } else {
                0L
            }
        )
    }
    var lastReliablePosition by remember(video.uri) {
        mutableLongStateOf(video.positionMs.coerceAtLeast(0))
    }
    var startupBufferingStartedAt by remember(video.uri) { mutableLongStateOf(0L) }
    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val latestSaveProgress by rememberUpdatedState(onSaveProgress)
    val latestFlushProgress by rememberUpdatedState(onFlushProgress)

    fun safePosition(): Long =
        player.currentPosition.takeIf { it >= 0 } ?: currentPosition.coerceAtLeast(0)

    fun progressPosition(): Long = playbackPositionForPersistence(
        requiresRemoteSeekConfirmation = usesRemoteCloudStreaming(activeVideo),
        pendingSeekPositionMs = pendingCloudSeekPosition,
        playerPositionMs = player.currentPosition,
        lastReliablePositionMs = lastReliablePosition
    )

    fun knownDuration(): Long = maxOf(
        player.duration.takeIf { it > 1_000 } ?: 0,
        activeVideo.durationMs.takeIf { it > 1_000 } ?: 0,
        duration.takeIf { it > 1_000 } ?: 0
    )

    fun safeDuration(): Long = knownDuration().coerceAtLeast(1)

    fun persistCurrentProgress(synchronous: Boolean = false) {
        val callback = if (synchronous) latestFlushProgress else latestSaveProgress
        callback(activeVideo.uri, progressPosition(), knownDuration())
    }

    fun mediaItemFor(item: VideoItem): MediaItem {
        val subtitle = item.subtitleUri?.let { value ->
            val uri = Uri.parse(value)
            MediaItem.SubtitleConfiguration.Builder(uri)
                .setMimeType(subtitleMimeType(uri))
                .setLanguage("zh")
                .setSelectionFlags(androidx.media3.common.C.SELECTION_FLAG_DEFAULT)
                .build()
        }
        return MediaItem.Builder()
            .setUri(item.playbackUri ?: item.uri)
            .setMimeType(videoMimeType(item))
            .setSubtitleConfigurations(listOfNotNull(subtitle))
            .build()
    }

    fun seekToPosition(positionMs: Long) {
        val target = positionMs.coerceIn(0, safeDuration())
        val remoteStreaming = usesRemoteCloudStreaming(activeVideo)
        if (remoteStreaming) {
            pendingCloudSeekPosition = target
            pendingCloudSeekStartedAt = SystemClock.elapsedRealtime()
            playerSeekEnforcementAttempts = 0
        }
        Log.d(
            PLAYER_LOG_TAG,
            "seek requested target=$target current=${player.currentPosition} " +
                "remote=$remoteStreaming seekable=${player.isCurrentMediaItemSeekable}"
        )
        player.seekTo(target)
    }

    fun retryCloudPlaybackAt(positionMs: Long): Boolean {
        if (
            !usesRemoteCloudStreaming(activeVideo) ||
            cloudRefreshAttempts >= MAX_CLOUD_SEEK_RECOVERY_ATTEMPTS
        ) {
            return false
        }
        val retryPosition = positionMs.coerceIn(0, safeDuration())
        cloudRefreshAttempts++
        playerSeekEnforcementAttempts = 0
        pendingCloudSeekPosition = retryPosition
        pendingCloudSeekStartedAt = SystemClock.elapsedRealtime()
        Log.w(
            PLAYER_LOG_TAG,
            "refreshing remote source target=$retryPosition " +
                "current=${player.currentPosition} attempt=$cloudRefreshAttempts"
        )
        onRetryCloudPlayback(activeVideo, retryPosition)
        return true
    }

    fun enforcePendingCloudSeek() {
        val target = pendingCloudSeekPosition
        if (
            target < 0 ||
            !player.isCurrentMediaItemSeekable ||
            abs(player.currentPosition - target) <= CLOUD_SEEK_CONFIRM_TOLERANCE_MS ||
            playerSeekEnforcementAttempts >= MAX_PLAYER_SEEK_ENFORCEMENT_ATTEMPTS
        ) {
            return
        }
        playerSeekEnforcementAttempts++
        player.seekTo(target)
    }

    fun seekBy(deltaMs: Long) {
        seekToPosition(safePosition() + deltaMs)
    }

    fun selectVideo(item: VideoItem) {
        persistCurrentProgress()
        onPlayVideo(item)
    }

    val subtitlePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { subtitleUri ->
        subtitleUri ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                subtitleUri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val extension = subtitleUri.lastPathSegment?.substringAfterLast('.', "")?.lowercase()
        val mime = when (extension) {
            "srt" -> MimeTypes.APPLICATION_SUBRIP
            "vtt" -> MimeTypes.TEXT_VTT
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            else -> MimeTypes.APPLICATION_SUBRIP
        }
        val subtitle = MediaItem.SubtitleConfiguration.Builder(subtitleUri)
            .setMimeType(mime)
            .setLanguage("zh")
            .setSelectionFlags(androidx.media3.common.C.SELECTION_FLAG_DEFAULT)
            .build()
        val mediaItem = MediaItem.Builder()
            .setUri(activeVideo.playbackUri ?: activeVideo.uri)
            .setMimeType(videoMimeType(activeVideo))
            .setSubtitleConfigurations(listOf(subtitle))
            .build()
        val resumeAt = player.currentPosition
        val resumePlaying = player.playWhenReady
        player.setMediaItem(mediaItem, resumeAt)
        player.prepare()
        player.playWhenReady = resumePlaying
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                playRequested = playWhenReady
            }

            override fun onPlaybackStateChanged(stateValue: Int) {
                playbackState = stateValue
                if (stateValue == Player.STATE_BUFFERING) {
                    if (bufferingStartedAt == 0L) {
                        bufferingStartedAt = SystemClock.elapsedRealtime()
                    }
                } else {
                    bufferingStartedAt = 0L
                    bufferingElapsedMs = 0L
                }
                if (
                    stateValue == Player.STATE_BUFFERING &&
                    player.currentPosition.coerceAtLeast(0) <= CLOUD_STARTUP_POSITION_LIMIT_MS
                ) {
                    if (startupBufferingStartedAt == 0L) {
                        startupBufferingStartedAt = SystemClock.elapsedRealtime()
                    }
                } else if (stateValue == Player.STATE_READY) {
                    startupBufferingStartedAt = 0L
                }
                duration = maxOf(
                    player.duration.takeIf { it > 1_000 } ?: 0,
                    activeVideo.durationMs,
                    1
                )
                if (
                    stateValue == Player.STATE_READY &&
                    pendingCloudSeekPosition < 0
                ) {
                    cloudRefreshAttempts = 0
                }
                if (stateValue == Player.STATE_READY) {
                    Log.d(
                        PLAYER_LOG_TAG,
                        "ready position=${player.currentPosition} " +
                            "pending=$pendingCloudSeekPosition " +
                            "seekable=${player.isCurrentMediaItemSeekable}"
                    )
                    enforcePendingCloudSeek()
                }
                if (stateValue == Player.STATE_ENDED) {
                    val index = playlist.indexOfFirst { it.uri == activeVideo.uri }
                    if (index >= 0 && index < playlist.lastIndex) {
                        selectVideo(playlist[index + 1])
                    }
                }
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                Log.d(
                    PLAYER_LOG_TAG,
                    "timeline reason=$reason position=${player.currentPosition} " +
                        "pending=$pendingCloudSeekPosition " +
                        "seekable=${player.isCurrentMediaItemSeekable}"
                )
                enforcePendingCloudSeek()
            }

            override fun onPlayerError(error: PlaybackException) {
                if (
                    usesRemoteCloudStreaming(activeVideo) &&
                    cloudRefreshAttempts < MAX_CLOUD_SEEK_RECOVERY_ATTEMPTS
                ) {
                    val retryPosition = cloudPlaybackRecoveryPosition(
                        pendingSeekPositionMs = pendingCloudSeekPosition,
                        uiPositionMs = currentPosition,
                        playerPositionMs = player.currentPosition
                    )
                    retryCloudPlaybackAt(retryPosition)
                }
                Log.e(
                    PLAYER_LOG_TAG,
                    "player error code=${error.errorCode} " +
                        "position=${player.currentPosition} " +
                        "remote=${usesRemoteCloudStreaming(activeVideo)}",
                    error
                )
            }
        }
        player.addListener(listener)
        player.setMediaItem(mediaItemFor(activeVideo), activeVideo.positionMs)
        player.prepare()
        player.playWhenReady = true
        view.keepScreenOn = keepScreenOn
        val controller = WindowCompat.getInsetsController(activity.window, view)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        onDispose {
            persistCurrentProgress(synchronous = true)
            player.removeListener(listener)
            player.release()
            view.keepScreenOn = false
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    activity.setPictureInPictureParams(
                        PictureInPictureParams.Builder()
                            .setAutoEnterEnabled(false)
                            .build()
                    )
                }
            }
        }
    }

    LaunchedEffect(video.playbackUri, video.positionMs, video.playbackRequestId) {
        if (
            video.uri == activeVideo.uri &&
            shouldApplyCloudPlaybackUpdate(
                activePlaybackUri = activeVideo.playbackUri,
                activePositionMs = activeVideo.positionMs,
                activeRequestId = activeVideo.playbackRequestId,
                incomingPlaybackUri = video.playbackUri,
                incomingPositionMs = video.positionMs,
                incomingRequestId = video.playbackRequestId,
                pendingSeekPositionMs = pendingCloudSeekPosition
            )
        ) {
            val resumeAt = cloudPlaybackRecoveryPosition(
                pendingSeekPositionMs = pendingCloudSeekPosition,
                uiPositionMs = video.positionMs,
                playerPositionMs = safePosition()
            )
            activeVideo = video.copy(positionMs = resumeAt)
            playerSeekEnforcementAttempts = 0
            pendingCloudSeekStartedAt = SystemClock.elapsedRealtime()
            startupBufferingStartedAt = SystemClock.elapsedRealtime()
            player.setMediaItem(mediaItemFor(activeVideo), resumeAt)
            player.prepare()
            player.playWhenReady = true
        }
    }

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                persistCurrentProgress(synchronous = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(player, activeVideo.uri) {
        while (true) {
            player.currentPosition.takeIf { it >= 0 }?.let { observedPosition ->
                currentPosition = observedPosition
                val playbackReady = player.playbackState == Player.STATE_READY
                if (
                    cloudSeekHasSettled(
                        pendingSeekPositionMs = pendingCloudSeekPosition,
                        observedPositionMs = observedPosition,
                        playbackReady = playbackReady
                    )
                ) {
                    pendingCloudSeekPosition = NO_PENDING_CLOUD_SEEK
                    pendingCloudSeekStartedAt = 0
                    cloudRefreshAttempts = 0
                    playerSeekEnforcementAttempts = 0
                    lastReliablePosition = observedPosition
                } else if (
                    shouldRetryCloudSeekAfterFallback(
                        pendingSeekPositionMs = pendingCloudSeekPosition,
                        observedPositionMs = observedPosition,
                        playbackReady = playbackReady,
                        elapsedSinceSeekMs = SystemClock.elapsedRealtime() -
                            pendingCloudSeekStartedAt
                    )
                ) {
                    retryCloudPlaybackAt(pendingCloudSeekPosition)
                } else if (
                    pendingCloudSeekPosition < 0 ||
                    abs(observedPosition - pendingCloudSeekPosition) <=
                    CLOUD_SEEK_CONFIRM_TOLERANCE_MS
                ) {
                    lastReliablePosition = observedPosition
                }
                if (
                    shouldRetryCloudStartup(
                        remoteStreaming = usesRemoteCloudStreaming(activeVideo),
                        playbackState = player.playbackState,
                        observedPositionMs = observedPosition,
                        elapsedBufferingMs = if (startupBufferingStartedAt > 0) {
                            SystemClock.elapsedRealtime() - startupBufferingStartedAt
                        } else {
                            0L
                        }
                    )
                ) {
                    startupBufferingStartedAt = SystemClock.elapsedRealtime()
                    retryCloudPlaybackAt(
                        cloudPlaybackRecoveryPosition(
                            pendingSeekPositionMs = pendingCloudSeekPosition,
                            uiPositionMs = currentPosition,
                            playerPositionMs = observedPosition
                        )
                    )
                }
            }
            duration = maxOf(
                player.duration.takeIf { it > 1_000 } ?: 0,
                activeVideo.durationMs,
                1
            )
            delay(350)
            bufferingElapsedMs = if (bufferingStartedAt > 0L) {
                SystemClock.elapsedRealtime() - bufferingStartedAt
            } else {
                0L
            }
            if (
                shouldRetryCloudRebuffer(
                    remoteStreaming = usesRemoteCloudStreaming(activeVideo),
                    playbackState = player.playbackState,
                    playWhenReady = player.playWhenReady,
                    elapsedBufferingMs = bufferingElapsedMs,
                    positionMs = safePosition()
                )
            ) {
                bufferingStartedAt = SystemClock.elapsedRealtime()
                retryCloudPlaybackAt(
                    cloudPlaybackRecoveryPosition(
                        pendingSeekPositionMs = pendingCloudSeekPosition,
                        uiPositionMs = currentPosition,
                        playerPositionMs = safePosition()
                    )
                )
            }
        }
    }

    LaunchedEffect(player, activeVideo.uri) {
        while (true) {
            delay(3_000)
            if (safePosition() > 0) persistCurrentProgress()
        }
    }

    LaunchedEffect(controlsVisible, playing, controlsLocked) {
        if (controlsVisible && playing && !controlsLocked) {
            delay(4_000)
            controlsVisible = false
        }
    }

    BackHandler {
        persistCurrentProgress(synchronous = true)
        onBack()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    this.player = player
                    useController = false
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    playerView = this
                }
            },
            update = {
                it.player = player
                it.resizeMode = resizeMode
            },
            modifier = Modifier.fillMaxSize()
        )

        Box(
            Modifier.fillMaxSize()
                .pointerInput(controlsLocked, activeVideo.uri) {
                detectTapGestures(
                    onTap = {
                        controlsVisible = if (controlsLocked) false else !controlsVisible
                    },
                    onDoubleTap = { offset ->
                        if (!controlsLocked) {
                            when {
                                offset.x < size.width * 0.42f ->
                                    seekBy(-10_000)
                                offset.x > size.width * 0.58f ->
                                    seekBy(10_000)
                                player.isPlaying -> player.pause()
                                else -> player.play()
                            }
                        }
                    }
                )
            }
            .pointerInput(controlsLocked, gestureControl, activeVideo.uri) {
                if (controlsLocked || !gestureControl) return@pointerInput
                var startX = 0f
                var startY = 0f
                var totalDragX = 0f
                var totalDragY = 0f
                var startValue = 0f
                var startPosition = 0L
                var resolvedKind: GestureKind? = null
                detectDragGestures(
                    onDragStart = { point ->
                        startX = point.x
                        startY = point.y
                        totalDragX = 0f
                        totalDragY = 0f
                        startPosition = safePosition()
                        gestureSeekPosition = startPosition
                        gestureSeekDelta = 0
                        resolvedKind = null
                        gestureKind = null
                    },
                    onDrag = { change, dragAmount ->
                        totalDragX += dragAmount.x
                        totalDragY += dragAmount.y
                        if (resolvedKind == null) {
                            resolvedKind = classifyPlayerGesture(
                                startX = startX,
                                startY = startY,
                                screenWidth = size.width.toFloat(),
                                screenHeight = size.height.toFloat(),
                                totalDragX = totalDragX,
                                totalDragY = totalDragY
                            )
                            resolvedKind?.let { kind ->
                                startValue = when (kind) {
                                    GestureKind.BRIGHTNESS ->
                                        activity.window.attributes.screenBrightness
                                            .takeIf { it >= 0f } ?: 0.5f
                                    GestureKind.VOLUME ->
                                        audioManager.getStreamVolume(
                                            AudioManager.STREAM_MUSIC
                                        ).toFloat() /
                                            audioManager.getStreamMaxVolume(
                                                AudioManager.STREAM_MUSIC
                                            ).coerceAtLeast(1)
                                    GestureKind.SEEK ->
                                        startPosition.toFloat() /
                                            safeDuration().coerceAtLeast(1).toFloat()
                                }
                                gestureKind = kind
                                gestureValue = startValue
                            }
                        }
                        val kind = resolvedKind ?: return@detectDragGestures
                        change.consume()
                        when (kind) {
                            GestureKind.SEEK -> {
                                val target = gestureSeekTarget(
                                    startPositionMs = startPosition,
                                    totalDragX = totalDragX,
                                    screenWidth = size.width.toFloat(),
                                    durationMs = safeDuration()
                                )
                                gestureSeekPosition = target
                                gestureSeekDelta = target - startPosition
                                gestureValue = target.toFloat() /
                                    safeDuration().coerceAtLeast(1).toFloat()
                            }
                            GestureKind.BRIGHTNESS, GestureKind.VOLUME -> {
                                val next = verticalGestureValue(
                                    startValue = startValue,
                                    totalDragY = totalDragY,
                                    screenHeight = size.height.toFloat()
                                )
                                gestureValue = next
                                if (kind == GestureKind.BRIGHTNESS) {
                                    val params = activity.window.attributes
                                    params.screenBrightness = next.coerceAtLeast(0.02f)
                                    activity.window.attributes = params
                                } else {
                                    val max = audioManager.getStreamMaxVolume(
                                        AudioManager.STREAM_MUSIC
                                    )
                                    audioManager.setStreamVolume(
                                        AudioManager.STREAM_MUSIC,
                                        (max * next).toInt(),
                                        0
                                    )
                                }
                            }
                        }
                    },
                    onDragEnd = {
                        if (resolvedKind == GestureKind.SEEK) {
                            seekToPosition(gestureSeekPosition)
                        }
                        resolvedKind = null
                        gestureKind = null
                    },
                    onDragCancel = {
                        resolvedKind = null
                        gestureKind = null
                    }
                )
            }
        )

        AnimatedVisibility(
            visible = playbackState == Player.STATE_BUFFERING && playRequested,
            enter = fadeIn(tween(180)) + scaleIn(
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 430f),
                initialScale = 0.96f
            ),
            exit = fadeOut(tween(140)) + scaleOut(tween(160), targetScale = 0.97f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.68f),
                contentColor = Color.White,
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 15.dp)
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.22f),
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text(
                            when {
                                currentPosition <= CLOUD_STARTUP_POSITION_LIMIT_MS ->
                                    "正在连接${activeVideo.sourceType.cloudLabel}"
                                bufferingElapsedMs >= 6_000L -> "网络较慢，正在自动优化线路"
                                else -> "正在缓冲，马上继续播放"
                            },
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            if (bufferingElapsedMs >= 1_000L) {
                                "已等待 ${bufferingElapsedMs / 1_000} 秒"
                            } else {
                                "正在准备视频数据"
                            },
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = gestureKind != null,
            enter = fadeIn(tween(160)) + scaleIn(
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
                initialScale = 0.9f
            ),
            exit = fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.94f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.66f),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.width(210.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(20.dp)
                ) {
                    Icon(
                        when (gestureKind) {
                            GestureKind.BRIGHTNESS -> Icons.Rounded.Brightness6
                            GestureKind.VOLUME -> Icons.AutoMirrored.Rounded.VolumeUp
                            GestureKind.SEEK -> if (gestureSeekDelta >= 0) {
                                Icons.Rounded.FastForward
                            } else {
                                Icons.Rounded.FastRewind
                            }
                            null -> Icons.Rounded.PlayArrow
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        if (gestureKind == GestureKind.SEEK) {
                            "${formatDuration(gestureSeekPosition)} / ${formatDuration(duration)}"
                        } else {
                            "${(gestureValue * 100).toInt()}%"
                        },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (gestureKind == GestureKind.SEEK) 18.sp else 20.sp,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    if (gestureKind == GestureKind.SEEK) {
                        Text(
                            gestureSeekDeltaLabel(gestureSeekDelta),
                            color = Color.White.copy(alpha = 0.76f),
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                    Box(
                        Modifier.fillMaxWidth().height(6.dp).padding(top = 2.dp)
                            .clip(CircleShape).background(Color.White.copy(alpha = 0.25f))
                    ) {
                        Box(
                            Modifier.fillMaxWidth(gestureValue).fillMaxHeight()
                                .background(Color.White)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible && !controlsLocked,
            enter = fadeIn(tween(200)) +
                slideInVertically(
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = 470f)
                ) { -it / 2 },
            exit = fadeOut(tween(140)) + slideOutVertically(tween(180)) { -it / 2 },
            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)
        ) {
            Box(
                Modifier.fillMaxWidth().height(128.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
            ) {
                PlayerTopBar(
                    title = activeVideo.title,
                    onBack = {
                        persistCurrentProgress(synchronous = true)
                        onBack()
                    },
                    onPictureInPicture = {
                        if (
                            Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                        ) {
                            Toast.makeText(context, "当前设备不支持画中画", Toast.LENGTH_SHORT).show()
                        } else {
                            val width = activeVideo.width.takeIf { it > 0 } ?: 16
                            val height = activeVideo.height.takeIf { it > 0 } ?: 9
                            val ratio = width.toFloat() / height.coerceAtLeast(1)
                            val aspectRatio = if (ratio in (1f / 2.39f)..2.39f) {
                                Rational(width, height)
                            } else {
                                Rational(16, 9)
                            }
                            val builder = PictureInPictureParams.Builder()
                                .setAspectRatio(aspectRatio)
                            val sourceRect = Rect()
                            if (playerView?.getGlobalVisibleRect(sourceRect) == true) {
                                builder.setSourceRectHint(sourceRect)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                builder.setSeamlessResizeEnabled(true)
                                builder.setAutoEnterEnabled(true)
                            }
                            val params = builder.build()
                            val entered = runCatching {
                                activity.setPictureInPictureParams(params)
                                controlsVisible = false
                                activity.enterPictureInPictureMode(params)
                            }.getOrDefault(false)
                            if (!entered) {
                                controlsVisible = true
                                Toast.makeText(
                                    context,
                                    "画中画权限未开启，即将打开系统设置",
                                    Toast.LENGTH_LONG
                                ).show()
                                val packageUri = Uri.parse("package:${context.packageName}")
                                val opened = runCatching {
                                    activity.startActivity(
                                        Intent(
                                            "android.settings.PICTURE_IN_PICTURE_SETTINGS",
                                            packageUri
                                        )
                                    )
                                    true
                                }.getOrDefault(false)
                                if (!opened) {
                                    runCatching {
                                        activity.startActivity(
                                            Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                packageUri
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    },
                    onLock = {
                        controlsLocked = true
                        controlsVisible = false
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = controlsVisible && !controlsLocked,
            enter = fadeIn(tween(200)) +
                slideInVertically(
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = 470f)
                ) { it / 2 },
            exit = fadeOut(tween(140)) + slideOutVertically(tween(180)) { it / 2 },
            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)
        ) {
            PlayerBottomControls(
                currentPosition = currentPosition,
                duration = duration,
                playing = playing,
                playRequested = playRequested,
                buffering = playbackState == Player.STATE_BUFFERING,
                speed = speed,
                resizeMode = resizeMode,
                fullscreenFill = fullscreenFill,
                hasPrevious = playlist.indexOfFirst { it.uri == activeVideo.uri } > 0,
                hasNext = playlist.indexOfFirst { it.uri == activeVideo.uri } in
                    0 until playlist.lastIndex,
                onSeek = ::seekToPosition,
                onPlayPause = {
                    if (player.playWhenReady) player.pause() else player.play()
                },
                onPrevious = {
                    val index = playlist.indexOfFirst { it.uri == activeVideo.uri }
                    if (index > 0) selectVideo(playlist[index - 1])
                },
                onNext = {
                    val index = playlist.indexOfFirst { it.uri == activeVideo.uri }
                    if (index in 0 until playlist.lastIndex) selectVideo(playlist[index + 1])
                },
                onRewind = { seekBy(-10_000) },
                onForward = { seekBy(10_000) },
                onSettings = { settingsOpen = true },
                onFullscreen = {
                    if (fullscreenFill) {
                        resizeMode = resizeModeBeforeFullscreen
                        fullscreenFill = false
                        if (
                            activity.resources.configuration.orientation ==
                            Configuration.ORIENTATION_LANDSCAPE &&
                            activity.resources.configuration.smallestScreenWidthDp < 600
                        ) {
                            activity.requestedOrientation =
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                        } else {
                            activity.requestedOrientation =
                                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        }
                        Toast.makeText(context, "已恢复画面比例", Toast.LENGTH_SHORT).show()
                    } else {
                        resizeModeBeforeFullscreen = resizeMode
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        fullscreenFill = true
                        if (
                            activity.resources.configuration.orientation ==
                            Configuration.ORIENTATION_PORTRAIT
                        ) {
                            activity.requestedOrientation =
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        }
                        Toast.makeText(context, "已铺满全屏", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = controlsLocked,
            enter = fadeIn(tween(180)) +
                androidx.compose.animation.slideInHorizontally(tween(240)) { -it },
            exit = fadeOut(tween(130)) +
                androidx.compose.animation.slideOutHorizontally(tween(180)) { -it },
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            FilledIconButton(
                onClick = {
                    controlsLocked = false
                    controlsVisible = true
                },
                colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.55f),
                    contentColor = Color.White
                ),
                modifier = Modifier.padding(20.dp).size(52.dp)
            ) {
                Icon(Icons.Rounded.LockOpen, contentDescription = "解锁")
            }
        }
    }

    if (settingsOpen) {
        PlayerSettingsSheet(
            speed = speed,
            resizeMode = resizeMode,
            repeatMode = player.repeatMode,
            onDismiss = { settingsOpen = false },
            onSpeed = {
                speed = it
                player.setPlaybackSpeed(it)
            },
            onResizeMode = { resizeMode = it },
            onRepeat = {
                player.repeatMode = if (player.repeatMode == Player.REPEAT_MODE_ONE) {
                    Player.REPEAT_MODE_OFF
                } else {
                    Player.REPEAT_MODE_ONE
                }
            },
            onSubtitle = {
                settingsOpen = false
                subtitlePicker.launch(arrayOf("application/x-subrip", "text/vtt", "text/plain", "*/*"))
            }
        )
    }
}

@Composable
private fun PlayerTopBar(
    title: String,
    onBack: () -> Unit,
    onPictureInPicture: () -> Unit,
    onLock: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        PlayerIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "返回", onBack)
        Text(
            title,
            color = Color.White,
            fontWeight = FontWeight.Medium,
            fontSize = 17.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
        )
        PlayerIconButton(Icons.Rounded.PictureInPictureAlt, "画中画", onPictureInPicture)
        PlayerIconButton(Icons.Rounded.Lock, "锁定", onLock)
    }
}

@Composable
@androidx.media3.common.util.UnstableApi
private fun PlayerBottomControls(
    currentPosition: Long,
    duration: Long,
    playing: Boolean,
    playRequested: Boolean,
    buffering: Boolean,
    speed: Float,
    resizeMode: Int,
    fullscreenFill: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onSeek: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRewind: () -> Unit,
    onForward: () -> Unit,
    onSettings: () -> Unit,
    onFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    var dragging by remember { mutableStateOf(false) }
    var sliderPosition by remember { mutableFloatStateOf(currentPosition.toFloat()) }
    LaunchedEffect(currentPosition, duration, dragging) {
        if (!dragging) {
            sliderPosition = currentPosition.coerceIn(0, duration.coerceAtLeast(1)).toFloat()
        }
    }
    Column(
        modifier = modifier.fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                )
            )
            .padding(horizontal = 5.dp, vertical = 20.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp)
        ) {
            Text(
                "${formatDuration(if (dragging) sliderPosition.toLong() else currentPosition)} / " +
                    formatDuration(duration),
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.weight(1f))
            Text(
                "Android HD",
                color = Color.White.copy(alpha = 0.76f),
                fontSize = 13.sp
            )
        }
        Slider(
            value = sliderPosition.coerceIn(0f, duration.coerceAtLeast(1).toFloat()),
            onValueChange = {
                dragging = true
                sliderPosition = it
            },
            onValueChangeFinished = {
                onSeek(sliderPosition.toLong())
                dragging = false
            },
            valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
            modifier = Modifier.fillMaxWidth()
                .heightIn(min = 54.dp)
                .padding(horizontal = 18.dp)
        )
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
        ) {
            PlayerIconButton(Icons.Rounded.SkipPrevious, "上一个", onPrevious, hasPrevious)
            PlayerIconButton(Icons.Rounded.FastRewind, "快退 10 秒", onRewind)
            FilledIconButton(
                onClick = onPlayPause,
                colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black
                ),
                modifier = Modifier.size(58.dp)
            ) {
                if (buffering && playRequested) {
                    CircularProgressIndicator(
                        color = Color.Black,
                        trackColor = Color.Black.copy(alpha = 0.18f),
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(27.dp)
                    )
                } else {
                    Icon(
                        if (playing || playRequested) Icons.Rounded.Pause
                        else Icons.Rounded.PlayArrow,
                        contentDescription = if (playing || playRequested) "暂停" else "播放",
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            PlayerIconButton(Icons.Rounded.FastForward, "快进 10 秒", onForward)
            PlayerIconButton(Icons.Rounded.SkipNext, "下一个", onNext, hasNext)
            PlayerIconButton(Icons.Rounded.Settings, "播放设置", onSettings)
            PlayerIconButton(
                if (fullscreenFill) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                if (fullscreenFill) "退出全屏" else "全屏",
                onFullscreen
            )
        }
        Row(
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 7.dp)
        ) {
            Text(
                "${speed.clean()}x",
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 12.sp
            )
            Text(
                "  ·  ${resizeModeLabel(resizeMode)}  ·  双击快进/快退  ·  上下滑动亮度/音量",
                color = Color.White.copy(alpha = 0.56f),
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun PlayerIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            icon,
            contentDescription = description,
            tint = Color.White.copy(alpha = if (enabled) 0.96f else 0.35f),
            modifier = Modifier.size(25.dp)
        )
    }
}

@Composable
@androidx.media3.common.util.UnstableApi
private fun PlayerSettingsSheet(
    speed: Float,
    resizeMode: Int,
    repeatMode: Int,
    onDismiss: () -> Unit,
    onSpeed: (Float) -> Unit,
    onResizeMode: (Int) -> Unit,
    onRepeat: () -> Unit,
    onSubtitle: () -> Unit
) {
    GlassDialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 22.dp)
        ) {
            Text("播放设置", style = MaterialTheme.typography.titleLarge)
            Text(
                "倍速",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 22.dp, bottom = 10.dp)
            )
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
                val rows = if (maxWidth < 500.dp) speeds.chunked(3) else listOf(speeds)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { speedRow ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            speedRow.forEach { value ->
                                val selected = abs(speed - value) < 0.01f
                                FilledTonalButton(
                                    onClick = { onSpeed(value) },
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        },
                                        contentColor = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        }
                                    ),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                                ) {
                                    Text(
                                        "${value.clean()}x",
                                        maxLines = 1,
                                        softWrap = false,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Medium
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Text(
                "画面比例",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 22.dp, bottom = 6.dp)
            )
            listOf(
                AspectRatioFrameLayout.RESIZE_MODE_FIT to "适应屏幕",
                AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "铺满屏幕",
                AspectRatioFrameLayout.RESIZE_MODE_FILL to "拉伸填充",
                AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH to "固定宽度"
            ).forEach { (mode, label) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    RadioButton(selected = resizeMode == mode, onClick = { onResizeMode(mode) })
                    Text(label, maxLines = 1, softWrap = false)
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                val repeatLabel =
                    if (repeatMode == Player.REPEAT_MODE_ONE) "单曲循环" else "顺序播放"
                if (maxWidth < 420.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlayerSettingsAction(
                            icon = Icons.Rounded.Subtitles,
                            label = "外挂字幕",
                            onClick = onSubtitle,
                            modifier = Modifier.fillMaxWidth()
                        )
                        PlayerSettingsAction(
                            icon = Icons.Rounded.Replay,
                            label = repeatLabel,
                            onClick = onRepeat,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        PlayerSettingsAction(
                            icon = Icons.Rounded.Subtitles,
                            label = "外挂字幕",
                            onClick = onSubtitle,
                            modifier = Modifier.weight(1f)
                        )
                        PlayerSettingsAction(
                            icon = Icons.Rounded.Replay,
                            label = repeatLabel,
                            onClick = onRepeat,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text("完成", maxLines = 1)
            }
        }
    }
}

@Composable
private fun PlayerSettingsAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledTonalButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 14.dp),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Icon(icon, contentDescription = null)
        Text(
            label,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

@androidx.media3.common.util.UnstableApi
private fun resizeModeLabel(mode: Int): String = when (mode) {
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "铺满"
    AspectRatioFrameLayout.RESIZE_MODE_FILL -> "拉伸"
    AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH -> "固定宽度"
    else -> "原始比例"
}

private fun Float.clean(): String =
    if (this == toInt().toFloat()) toInt().toString() else toString()

internal fun cloudPlaybackRecoveryPosition(
    pendingSeekPositionMs: Long,
    uiPositionMs: Long,
    playerPositionMs: Long
): Long = if (pendingSeekPositionMs >= 0) {
    pendingSeekPositionMs
} else {
    maxOf(uiPositionMs, playerPositionMs, 0)
}

internal fun usesRemoteCloudStreaming(video: VideoItem): Boolean {
    if (video.sourceType == VideoSourceType.LOCAL) return false
    val playbackUri = video.playbackUri?.trim().orEmpty()
    return playbackUri.startsWith("http://", ignoreCase = true) ||
        playbackUri.startsWith("https://", ignoreCase = true)
}

internal fun initialRemoteSeekPosition(video: VideoItem): Long =
    if (
        usesRemoteCloudStreaming(video) &&
        video.positionMs > 0
    ) {
        video.positionMs
    } else {
        NO_PENDING_CLOUD_SEEK
    }

internal fun playbackPositionForPersistence(
    requiresRemoteSeekConfirmation: Boolean,
    pendingSeekPositionMs: Long,
    playerPositionMs: Long,
    lastReliablePositionMs: Long
): Long {
    val observedPosition = playerPositionMs
        .takeIf { it >= 0 }
        ?: lastReliablePositionMs.coerceAtLeast(0)
    if (!requiresRemoteSeekConfirmation || pendingSeekPositionMs < 0) {
        return observedPosition
    }
    return if (
        abs(observedPosition - pendingSeekPositionMs) >
        CLOUD_SEEK_CONFIRM_TOLERANCE_MS
    ) {
        lastReliablePositionMs.coerceAtLeast(0)
    } else {
        observedPosition
    }
}

internal fun cloudSeekHasSettled(
    pendingSeekPositionMs: Long,
    observedPositionMs: Long,
    playbackReady: Boolean
): Boolean {
    if (pendingSeekPositionMs < 0 || !playbackReady) return false
    val advance = observedPositionMs - pendingSeekPositionMs
    return advance in CLOUD_SEEK_CONFIRM_ADVANCE_MS..CLOUD_SEEK_CONFIRM_WINDOW_MS
}

internal fun shouldApplyCloudPlaybackUpdate(
    activePlaybackUri: String?,
    activePositionMs: Long,
    activeRequestId: Long,
    incomingPlaybackUri: String?,
    incomingPositionMs: Long,
    incomingRequestId: Long,
    pendingSeekPositionMs: Long
): Boolean {
    if (incomingPlaybackUri.isNullOrBlank()) return false
    if (incomingPlaybackUri != activePlaybackUri) return true
    return pendingSeekPositionMs >= 0 &&
        incomingPositionMs == pendingSeekPositionMs &&
        (
            incomingRequestId != activeRequestId ||
                incomingPositionMs != activePositionMs
        )
}

internal fun shouldRetryCloudSeekAfterFallback(
    pendingSeekPositionMs: Long,
    observedPositionMs: Long,
    playbackReady: Boolean,
    elapsedSinceSeekMs: Long
): Boolean = pendingSeekPositionMs >= 0 &&
    playbackReady &&
    elapsedSinceSeekMs >= CLOUD_SEEK_FALLBACK_GRACE_MS &&
    abs(observedPositionMs - pendingSeekPositionMs) >
    CLOUD_SEEK_CONFIRM_TOLERANCE_MS

internal fun shouldRetryCloudStartup(
    remoteStreaming: Boolean,
    playbackState: Int,
    observedPositionMs: Long,
    elapsedBufferingMs: Long
): Boolean = remoteStreaming &&
    playbackState == Player.STATE_BUFFERING &&
    observedPositionMs <= CLOUD_STARTUP_POSITION_LIMIT_MS &&
    elapsedBufferingMs >= CLOUD_STARTUP_RETRY_MS

internal fun shouldRetryCloudRebuffer(
    remoteStreaming: Boolean,
    playbackState: Int,
    playWhenReady: Boolean,
    elapsedBufferingMs: Long,
    positionMs: Long
): Boolean = remoteStreaming &&
    playWhenReady &&
    playbackState == Player.STATE_BUFFERING &&
    positionMs > CLOUD_STARTUP_POSITION_LIMIT_MS &&
    elapsedBufferingMs >= CLOUD_REBUFFER_RETRY_MS

internal fun classifyPlayerGesture(
    startX: Float,
    startY: Float,
    screenWidth: Float,
    screenHeight: Float,
    totalDragX: Float,
    totalDragY: Float
): GestureKind? {
    if (screenWidth <= 0f || screenHeight <= 0f) return null
    val horizontal = abs(totalDragX)
    val vertical = abs(totalDragY)
    if (
        startY >= screenHeight * SEEK_GESTURE_START_Y_FRACTION &&
        horizontal > vertical * GESTURE_DIRECTION_LOCK_RATIO
    ) {
        return GestureKind.SEEK
    }
    if (vertical > horizontal * GESTURE_DIRECTION_LOCK_RATIO) {
        return if (startX < screenWidth / 2f) {
            GestureKind.BRIGHTNESS
        } else {
            GestureKind.VOLUME
        }
    }
    return null
}

internal fun gestureSeekTarget(
    startPositionMs: Long,
    totalDragX: Float,
    screenWidth: Float,
    durationMs: Long
): Long {
    if (durationMs <= 0 || screenWidth <= 0f) return startPositionMs.coerceAtLeast(0)
    val delta = durationMs.toDouble() * totalDragX.toDouble() / screenWidth.toDouble()
    return (startPositionMs + delta.roundToLong()).coerceIn(0, durationMs)
}

internal fun verticalGestureValue(
    startValue: Float,
    totalDragY: Float,
    screenHeight: Float
): Float {
    if (screenHeight <= 0f) return startValue.coerceIn(0f, 1f)
    return (startValue - totalDragY / screenHeight * VERTICAL_GESTURE_SENSITIVITY)
        .coerceIn(0f, 1f)
}

private fun gestureSeekDeltaLabel(deltaMs: Long): String = when {
    deltaMs > 0 -> "快进 +${formatDuration(deltaMs)}"
    deltaMs < 0 -> "快退 -${formatDuration(abs(deltaMs))}"
    else -> "保持当前位置"
}

private fun videoMimeType(video: VideoItem): String? =
    if (video.title.substringAfterLast('.', "").equals("ts", ignoreCase = true) ||
        video.remotePath
            ?.substringAfterLast('.', "")
            ?.equals("ts", ignoreCase = true) == true ||
        Uri.parse(video.uri).lastPathSegment
            ?.substringAfterLast('.', "")
            ?.equals("ts", ignoreCase = true) == true
    ) {
        MimeTypes.VIDEO_MP2T
    } else {
        null
    }

private fun subtitleMimeType(uri: Uri): String = when (
    uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase()
) {
    "vtt" -> MimeTypes.TEXT_VTT
    "ass", "ssa" -> MimeTypes.TEXT_SSA
    else -> MimeTypes.APPLICATION_SUBRIP
}

private const val NO_PENDING_CLOUD_SEEK = -1L
private const val CLOUD_SEEK_CONFIRM_TOLERANCE_MS = 4_000L
private const val CLOUD_SEEK_CONFIRM_ADVANCE_MS = 2_000L
private const val CLOUD_SEEK_CONFIRM_WINDOW_MS = 10_000L
private const val CLOUD_SEEK_FALLBACK_GRACE_MS = 2_500L
private const val MAX_CLOUD_SEEK_RECOVERY_ATTEMPTS = 2
private const val MAX_PLAYER_SEEK_ENFORCEMENT_ATTEMPTS = 3
private const val CLOUD_STARTUP_POSITION_LIMIT_MS = 500L
private const val CLOUD_STARTUP_RETRY_MS = 12_000L
private const val CLOUD_REBUFFER_RETRY_MS = 10_000L
private const val SEEK_GESTURE_START_Y_FRACTION = 0.5f
private const val GESTURE_DIRECTION_LOCK_RATIO = 1.2f
private const val VERTICAL_GESTURE_SENSITIVITY = 1.8f
private const val PLAYER_LOG_TAG = "SweetVideoPlayer"

internal enum class GestureKind { BRIGHTNESS, VOLUME, SEEK }
