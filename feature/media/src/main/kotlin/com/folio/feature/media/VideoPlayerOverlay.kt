package com.folio.feature.media

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.os.SystemClock
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.folio.core.ui.FolioModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.folio.core.network.VideoQualityOption
import com.folio.core.network.VideoSubtitleTrack
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioMotion
import com.folio.core.ui.FolioPageTransitionMath
import com.folio.core.ui.FolioPredictiveBackEffect
import com.folio.core.ui.applyDragToBounds
import com.folio.core.ui.FolioSheetHandle
import com.folio.core.ui.LocalMediaTransitionRegistry
import com.folio.core.ui.MediaSourceBounds
import com.folio.core.ui.computeClosingBackdropAlpha
import com.folio.core.ui.computeFittedRect
import com.folio.core.ui.lerpBounds
import com.folio.core.ui.rememberFolioHaptics
import com.folio.core.ui.resolveVideoAspectRatio
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.Locale
import kotlin.math.roundToInt

private enum class VideoTransitionPhase {
    OPENING,
    OPEN,
    CLOSING,
}

/**
 * Fullscreen Media3 ExoPlayer video player supporting:
 * - Left-half vertical drag for screen brightness
 * - Right-half vertical drag for media volume
 * - Horizontal drag for seek time preview & scrub
 * - Long-press to boost 2x relative to current playback speed (restores on release)
 * - Bottom toolbar below progress bar (Mute / Speed / Quality / Save / PiP)
 * - Physical volume key unmute & Native Android Picture-in-Picture (PiP)
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerOverlay(
    videoUrl: String,
    videoQualities: List<VideoQualityOption> = emptyList(),
    videoSubtitles: List<VideoSubtitleTrack> = emptyList(),
    videoKey: String = videoUrl,
    posterUrl: String = "",
    initialAspectRatio: Float = 0f,
    skipOpenTransition: Boolean = false,
    preferHighQuality: Boolean = true,
    title: String = "",
    okHttpClient: OkHttpClient,
    videoPipBridge: VideoPipBridge,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val scope = rememberCoroutineScope()
    val haptics = rememberFolioHaptics()
    val registry = LocalMediaTransitionRegistry.current
    val snackbarHostState = remember { SnackbarHostState() }
    val isInPipMode by videoPipBridge.isInPipMode.collectAsStateWithLifecycle()
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var transitionPhase by remember(videoKey) {
        mutableStateOf(if (skipOpenTransition) VideoTransitionPhase.OPEN else VideoTransitionPhase.OPENING)
    }
    val openProgress = remember(videoKey) { Animatable(if (skipOpenTransition) 1f else 0f) }
    val closeProgress = remember(videoKey) { Animatable(0f) }
    val predictiveBackReturnAnim = remember(videoKey) { Animatable(0f) }
    var isDraggingPredictiveBack by remember(videoKey) { mutableStateOf(false) }
    var livePredictiveProgress by remember(videoKey) { mutableFloatStateOf(0f) }
    var predictiveBackReturnJob by remember(videoKey) { mutableStateOf<Job?>(null) }
    var recentCancelledBackProgress by remember(videoKey) { mutableFloatStateOf(0f) }
    var recentCancelledBackFromRight by remember(videoKey) { mutableStateOf(false) }
    var recentCancelledBackAtMs by remember(videoKey) { mutableLongStateOf(0L) }
    var predictiveSwipeFromRight by remember(videoKey) { mutableStateOf(false) }
    var closeStartScale by remember(videoKey) { mutableFloatStateOf(1f) }
    var closeStartTx by remember(videoKey) { mutableFloatStateOf(0f) }
    var closeStartCornerDp by remember(videoKey) { mutableFloatStateOf(0f) }
    var closeStartShowControls by remember(videoKey) { mutableStateOf(true) }
    var openSourceBounds by remember(videoKey) { mutableStateOf<MediaSourceBounds?>(null) }
    var closeStartBounds by remember(videoKey) { mutableStateOf<MediaSourceBounds?>(null) }
    var closeTargetBounds by remember(videoKey) { mutableStateOf<MediaSourceBounds?>(null) }
    var closeStartBackdropAlpha by remember(videoKey) { mutableFloatStateOf(1f) }
    var rootOffset by remember { mutableStateOf(Offset.Zero) }
    var viewportWidthPx by remember { mutableFloatStateOf(0f) }
    var viewportHeightPx by remember { mutableFloatStateOf(0f) }
    var hasRenderedFirstFrame by remember(videoKey) { mutableStateOf(false) }
    var isBuffering by remember(videoKey) { mutableStateOf(true) }
    var showBufferingSpinner by remember(videoKey) { mutableStateOf(false) }

    val effectiveQualities = remember(videoUrl, videoQualities) {
        if (videoQualities.isNotEmpty()) {
            videoQualities
        } else if (videoUrl.isNotBlank()) {
            listOf(VideoQualityOption(label = inferQualityLabelFromUrl(videoUrl) ?: "默认", url = videoUrl))
        } else {
            emptyList()
        }
    }
    var currentPlayingUrl by remember(videoKey) {
        val initial = selectPreferredInitialQualityUrl(effectiveQualities, videoUrl, preferHighQuality)
        mutableStateOf(initial)
    }
    var userManuallySelectedQuality by remember(videoKey) { mutableStateOf(false) }
    val selectedQualityIdx = remember(effectiveQualities, currentPlayingUrl) {
        resolveMatchedQualityIndex(effectiveQualities, currentPlayingUrl)
    }
    val activeVideoUrl = currentPlayingUrl.ifBlank {
        effectiveQualities.getOrNull(selectedQualityIdx.coerceAtLeast(0))?.url ?: videoUrl
    }

    var showControls by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var isLongPressBoosting by remember { mutableStateOf(false) }
    var boostSpeedLabel by remember { mutableStateOf("2.0") }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var selectedSubtitleKey by remember(videoKey) { mutableStateOf<String?>(null) }
    var subtitleDisabledByUser by remember(videoKey) { mutableStateOf(false) }
    var showSubtitleMenu by remember { mutableStateOf(false) }
    val loadedSubtitleCuesByKey = remember(videoKey) { mutableStateMapOf<String, List<SubtitleCue>>() }
    var resolvedSubtitles by remember(videoKey) { mutableStateOf(videoSubtitles) }
    var autoUpgradeFallbackUrl by remember(videoKey) { mutableStateOf<String?>(null) }
    var didFallbackForMissingAudio by remember(videoKey) { mutableStateOf(false) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var decodedVideoWidth by remember(videoKey) { mutableIntStateOf(0) }
    var decodedVideoHeight by remember(videoKey) { mutableIntStateOf(0) }
    val previewBmp = remember(videoKey) { registry?.lookupPreviewBitmap(videoKey) }

    fun currentVideoAspectRatio(boundsOverride: MediaSourceBounds? = openSourceBounds): Float {
        val livePreview = previewBmp?.takeUnless { it.isRecycled }
        return resolveVideoAspectRatio(
            videoWidth = decodedVideoWidth,
            videoHeight = decodedVideoHeight,
            initialAspectRatio = initialAspectRatio,
            recordedAspectRatio = registry?.lookupAspectRatio(videoKey),
            previewBitmapWidth = livePreview?.width ?: 0,
            previewBitmapHeight = livePreview?.height ?: 0,
            sourceBounds = boundsOverride,
        )
    }

    var hudLabel by remember { mutableStateOf<String?>(null) }
    var hudIcon by remember { mutableStateOf<ImageVector>(Icons.Rounded.BrightnessMedium) }
    var seekPreviewMs by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(videoKey, videoSubtitles) {
        resolvedSubtitles = resolveVerifiedSubtitleTracks(videoSubtitles, loadedSubtitleCuesByKey.toMap())
        if (videoSubtitles.isEmpty()) return@LaunchedEffect

        val missingTracks = videoSubtitles.filter { track ->
            loadedSubtitleCuesByKey[canonicalSubtitleKey(track.url)].isNullOrEmpty()
        }
        if (missingTracks.isEmpty()) return@LaunchedEffect

        val fetched = coroutineScope {
            missingTracks.map { track ->
                val key = canonicalSubtitleKey(track.url)
                async {
                    val cues = ExternalSubtitleLoader.loadFromUrl(okHttpClient, track.url)
                    key to cues
                }
            }.awaitAll()
        }
        var updated = false
        for ((key, cues) in fetched) {
            if (cues.isNotEmpty()) {
                loadedSubtitleCuesByKey[key] = cues
                updated = true
            }
        }
        if (updated) {
            val verified = resolveVerifiedSubtitleTracks(videoSubtitles, loadedSubtitleCuesByKey.toMap())
            resolvedSubtitles = verified
            val rawSummary = videoSubtitles.joinToString { "${it.language}:${it.label}" }
            val verifiedSummary = verified.joinToString {
                val count = loadedSubtitleCuesByKey[canonicalSubtitleKey(it.url)]?.size ?: 0
                "${it.language}:${it.label}($count)"
            }
            Log.d("FolioSubtitle", "video=$videoKey raw=[$rawSummary] verified=[$verifiedSummary]")
        }
    }

    val activeSubtitleTrack = remember(resolvedSubtitles, selectedSubtitleKey, subtitleDisabledByUser) {
        resolveActiveSubtitleTrack(
            tracks = resolvedSubtitles,
            selectedKey = selectedSubtitleKey,
            disabledByUser = subtitleDisabledByUser,
        )
    }
    val activeSubtitleUrl = activeSubtitleTrack?.url
    val activeSubtitleCues = activeSubtitleUrl?.let { url ->
        loadedSubtitleCuesByKey[canonicalSubtitleKey(url)]
    }.orEmpty()

    LaunchedEffect(activeSubtitleUrl) {
        val url = activeSubtitleUrl ?: return@LaunchedEffect
        val key = canonicalSubtitleKey(url)
        if (loadedSubtitleCuesByKey[key].isNullOrEmpty()) {
            val cues = ExternalSubtitleLoader.loadFromUrl(okHttpClient, url)
            if (cues.isNotEmpty()) {
                loadedSubtitleCuesByKey[key] = cues
                resolvedSubtitles = resolveVerifiedSubtitleTracks(videoSubtitles, loadedSubtitleCuesByKey.toMap())
            }
        }
    }

    val exoPlayer = remember(videoKey) {
        val dsFactory = OkHttpDataSource.Factory(okHttpClient)
        val renderersFactory = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dsFactory))
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
                volume = 1f
                setMediaItem(MediaItem.fromUri(activeVideoUrl))
                prepare()
                playWhenReady = true
                VideoAudioDiagnostics.record(
                    tag = "SessionStart",
                    message = "url=${VideoAudioDiagnostics.sanitizeUrlForLog(activeVideoUrl)} " +
                        "preferHigh=$preferHighQuality qualities=${effectiveQualities.size} " +
                        "isMuted=$isMuted vol=$volume sessionId=$audioSessionId " +
                        "env=[${VideoAudioDiagnostics.snapshotAudioEnvironment(context)}]",
                )
            }
    }

    LaunchedEffect(exoPlayer, isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    LaunchedEffect(effectiveQualities, videoKey, preferHighQuality) {
        if (!userManuallySelectedQuality && !didFallbackForMissingAudio) {
            val upgrade = selectAutoUpgradeQuality(effectiveQualities, currentPlayingUrl, preferHighQuality)
            if (upgrade != null && upgrade.url != currentPlayingUrl) {
                autoUpgradeFallbackUrl = currentPlayingUrl.takeIf { it.isNotBlank() }
                VideoAudioDiagnostics.record(
                    tag = "QualityAutoUpgrade",
                    message = "from=${VideoAudioDiagnostics.sanitizeUrlForLog(currentPlayingUrl)} " +
                        "to=${VideoAudioDiagnostics.sanitizeUrlForLog(upgrade.url)} label=${upgrade.label}",
                )
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val wasPlaying = exoPlayer.playWhenReady || exoPlayer.isPlaying
                currentPlayingUrl = upgrade.url
                exoPlayer.setMediaItem(MediaItem.fromUri(upgrade.url))
                exoPlayer.prepare()
                if (pos > 0L) exoPlayer.seekTo(pos)
                exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
                exoPlayer.volume = if (isMuted) 0f else 1f
                exoPlayer.playWhenReady = wasPlaying
            }
        }
    }

    LaunchedEffect(isLandscape, isInPipMode, activity) {
        val win = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(win, win.decorView)
        if (isLandscape && !isInPipMode) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(isInPipMode, activity) {
        if (isInPipMode) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(activity) {
        val previousVolumeControlStream = activity?.volumeControlStream
        activity?.volumeControlStream = AudioManager.STREAM_MUSIC
        onDispose {
            if (previousVolumeControlStream != null) {
                activity.volumeControlStream = previousVolumeControlStream
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.window?.let { win ->
                WindowCompat.getInsetsController(win, win.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                videoPipBridge.setVideoSession(active = true, playing = playing)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                durationMs = exoPlayer.duration.coerceAtLeast(0L)
                isBuffering = playbackState == Player.STATE_BUFFERING
                val stateLabel = when (playbackState) {
                    Player.STATE_IDLE -> "IDLE"
                    Player.STATE_BUFFERING -> "BUFFERING"
                    Player.STATE_READY -> "READY"
                    Player.STATE_ENDED -> "ENDED"
                    else -> playbackState.toString()
                }
                VideoAudioDiagnostics.record(
                    tag = "State",
                    message = "state=$stateLabel playWhenReady=${exoPlayer.playWhenReady} " +
                        "isPlaying=${exoPlayer.isPlaying} posMs=${exoPlayer.currentPosition} durMs=$durationMs",
                )
            }

            override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                VideoAudioDiagnostics.record(
                    tag = "Suppression",
                    message = "reason=$playbackSuppressionReason",
                    level = if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) 'W' else 'I',
                )
            }

            override fun onVolumeChanged(volume: Float) {
                VideoAudioDiagnostics.record(
                    tag = "Volume",
                    message = "playerVolume=$volume isMuted=$isMuted",
                )
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    decodedVideoWidth = videoSize.width
                    decodedVideoHeight = videoSize.height
                }
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
                isBuffering = false
            }

            override fun onTracksChanged(tracks: Tracks) {
                val trackSummary = tracks.groups.joinToString("; ") { grp ->
                    val typeLabel = when (grp.type) {
                        C.TRACK_TYPE_VIDEO -> "V"
                        C.TRACK_TYPE_AUDIO -> "A"
                        C.TRACK_TYPE_TEXT -> "T"
                        else -> "O(${grp.type})"
                    }
                    val fmt = if (grp.length > 0) grp.getTrackFormat(0) else null
                    "$typeLabel(sup=${grp.isSupported},sel=${grp.isSelected},mime=${fmt?.sampleMimeType}," +
                        "codecs=${fmt?.codecs},sr=${fmt?.sampleRate},ch=${fmt?.channelCount},br=${fmt?.bitrate})"
                }
                VideoAudioDiagnostics.record(
                    tag = "Tracks",
                    message = "groups=[$trackSummary] vol=${exoPlayer.volume} sessionId=${exoPlayer.audioSessionId}",
                )
                val hasVideoTrack = tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO }
                val hasSupportedAudio = tracks.groups.any {
                    it.type == C.TRACK_TYPE_AUDIO && it.isSupported
                }
                if (hasVideoTrack && !hasSupportedAudio) {
                    val audioSummary = tracks.groups
                        .filter { it.type == C.TRACK_TYPE_AUDIO }
                        .joinToString { grp ->
                            val mime = if (grp.length > 0) grp.getTrackFormat(0).sampleMimeType else "unknown"
                            "supported=${grp.isSupported}/mime=$mime"
                        }
                    VideoAudioDiagnostics.record(
                        tag = "MissingAudio",
                        message = "url=${VideoAudioDiagnostics.sanitizeUrlForLog(currentPlayingUrl)} " +
                            "audioGroups=[$audioSummary] volume=${exoPlayer.volume} " +
                            "audioSessionId=${exoPlayer.audioSessionId} fallback=${autoUpgradeFallbackUrl != null}",
                        level = 'W',
                    )
                    val fallbackUrl = autoUpgradeFallbackUrl
                    if (!didFallbackForMissingAudio &&
                        !fallbackUrl.isNullOrBlank() &&
                        fallbackUrl != currentPlayingUrl
                    ) {
                        didFallbackForMissingAudio = true
                        VideoAudioDiagnostics.record(
                            tag = "AudioFallback",
                            message = "switching to ${VideoAudioDiagnostics.sanitizeUrlForLog(fallbackUrl)}",
                            level = 'W',
                        )
                        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                        val wasPlaying = exoPlayer.playWhenReady || exoPlayer.isPlaying
                        currentPlayingUrl = fallbackUrl
                        exoPlayer.setMediaItem(MediaItem.fromUri(fallbackUrl))
                        exoPlayer.prepare()
                        if (pos > 0L) exoPlayer.seekTo(pos)
                        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
                        exoPlayer.volume = if (isMuted) 0f else 1f
                        exoPlayer.playWhenReady = wasPlaying
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                VideoAudioDiagnostics.record(
                    tag = "PlayerError",
                    message = "code=${error.errorCodeName} url=${VideoAudioDiagnostics.sanitizeUrlForLog(currentPlayingUrl)} " +
                        "volume=${exoPlayer.volume} audioSessionId=${exoPlayer.audioSessionId}",
                    level = 'E',
                    throwable = error,
                )
            }
        }
        val analyticsListener = object : AnalyticsListener {
            override fun onAudioEnabled(
                eventTime: AnalyticsListener.EventTime,
                decoderCounters: DecoderCounters,
            ) {
                VideoAudioDiagnostics.record("AudioEnabled", "sessionId=${exoPlayer.audioSessionId}")
            }

            override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
            ) {
                VideoAudioDiagnostics.record(
                    "AudioDecoder",
                    "name=$decoderName initMs=$initializationDurationMs",
                )
            }

            override fun onAudioInputFormatChanged(
                eventTime: AnalyticsListener.EventTime,
                format: Format,
                decoderReuseEvaluation: DecoderReuseEvaluation?,
            ) {
                VideoAudioDiagnostics.record(
                    "AudioFormat",
                    "mime=${format.sampleMimeType} codecs=${format.codecs} sr=${format.sampleRate} ch=${format.channelCount} br=${format.bitrate}",
                )
            }

            override fun onAudioSessionIdChanged(
                eventTime: AnalyticsListener.EventTime,
                audioSessionId: Int,
            ) {
                VideoAudioDiagnostics.record("AudioSession", "sessionId=$audioSessionId")
            }

            override fun onAudioAttributesChanged(
                eventTime: AnalyticsListener.EventTime,
                audioAttributes: AudioAttributes,
            ) {
                VideoAudioDiagnostics.record(
                    "AudioAttrs",
                    "usage=${audioAttributes.usage} contentType=${audioAttributes.contentType}",
                )
            }

            override fun onAudioUnderrun(
                eventTime: AnalyticsListener.EventTime,
                bufferSize: Int,
                bufferSizeMs: Long,
                elapsedSinceLastFeedMs: Long,
            ) {
                VideoAudioDiagnostics.record(
                    "AudioUnderrun",
                    "bufSize=$bufferSize bufMs=$bufferSizeMs elapsedMs=$elapsedSinceLastFeedMs",
                    level = 'W',
                )
            }

            override fun onAudioSinkError(
                eventTime: AnalyticsListener.EventTime,
                audioSinkError: Exception,
            ) {
                VideoAudioDiagnostics.record(
                    "AudioSinkError",
                    "sink failure",
                    level = 'E',
                    throwable = audioSinkError,
                )
            }

            override fun onAudioCodecError(
                eventTime: AnalyticsListener.EventTime,
                audioCodecError: Exception,
            ) {
                VideoAudioDiagnostics.record(
                    "AudioCodecError",
                    "codec failure",
                    level = 'E',
                    throwable = audioCodecError,
                )
            }

            override fun onAudioDisabled(
                eventTime: AnalyticsListener.EventTime,
                decoderCounters: DecoderCounters,
            ) {
                VideoAudioDiagnostics.record(
                    "AudioDisabled",
                    "rendered=${decoderCounters.renderedOutputBufferCount} " +
                        "skipped=${decoderCounters.skippedOutputBufferCount} " +
                        "dropped=${decoderCounters.droppedBufferCount}",
                )
            }
        }
        exoPlayer.addListener(listener)
        exoPlayer.addAnalyticsListener(analyticsListener)
        videoPipBridge.setVideoSession(active = true, playing = true)
        onDispose {
            exoPlayer.removeAnalyticsListener(analyticsListener)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
            videoPipBridge.setVideoSession(active = false, playing = false)
        }
    }

    LaunchedEffect(exoPlayer, activeSubtitleCues.isNotEmpty()) {
        val pollDelayMs = if (activeSubtitleCues.isNotEmpty()) 150L else 400L
        while (true) {
            currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            delay(pollDelayMs)
        }
    }

    LaunchedEffect(transitionPhase, isInPipMode, isBuffering, hasRenderedFirstFrame) {
        if (transitionPhase == VideoTransitionPhase.OPEN && !isInPipMode && (isBuffering || !hasRenderedFirstFrame)) {
            delay(150L)
            if (transitionPhase == VideoTransitionPhase.OPEN && !isInPipMode && (isBuffering || !hasRenderedFirstFrame)) {
                showBufferingSpinner = true
            }
        } else {
            showBufferingSpinner = false
        }
    }

    LaunchedEffect(hudLabel) {
        if (hudLabel != null) {
            delay(1300L)
            hudLabel = null
        }
    }

    LaunchedEffect(videoPipBridge) {
        videoPipBridge.volumeKeyUnmuteEvents.collect {
            if (isMuted || exoPlayer.volume == 0f) {
                isMuted = false
                exoPlayer.volume = 1f
                hudIcon = Icons.AutoMirrored.Rounded.VolumeUp
                hudLabel = "已解除静音"
            }
        }
    }

    LaunchedEffect(videoPipBridge) {
        videoPipBridge.pipTogglePlayPauseEvents.collect {
            if (exoPlayer.isPlaying) {
                exoPlayer.pause()
            } else {
                exoPlayer.play()
            }
        }
    }

    fun requestAnimatedClose(
        dragOffset: Offset = Offset.Zero,
        dragScale: Float = 1f,
        startAlpha: Float = 1f,
        startCornerDp: Float = 0f,
    ) {
        if (transitionPhase == VideoTransitionPhase.CLOSING) return
        closeStartShowControls = showControls
        showControls = false
        showSpeedMenu = false
        showQualityMenu = false
        showSubtitleMenu = false
        exoPlayer.pause()

        val fitted = computeFittedRect(viewportWidthPx, viewportHeightPx, currentVideoAspectRatio())
        if (transitionPhase == VideoTransitionPhase.OPENING && openSourceBounds != null) {
            val openFraction = openProgress.value.coerceIn(0f, 1f)
            closeStartBounds = lerpBounds(openSourceBounds!!, fitted, openFraction)
            closeStartBackdropAlpha = openFraction
            closeStartScale = 1f
            closeStartTx = 0f
            closeStartCornerDp = with(density) { (closeStartBounds?.cornerRadiusPx ?: 0f).toDp().value }
        } else {
            val cornerPx = with(density) { startCornerDp.dp.toPx() }
            closeStartBounds = applyDragToBounds(fitted, dragOffset.x, dragOffset.y, dragScale)
                .copy(cornerRadiusPx = cornerPx.coerceAtLeast(0f))
            closeStartBackdropAlpha = startAlpha.coerceIn(0f, 1f)
            closeStartScale = dragScale
            closeStartTx = dragOffset.x
            closeStartCornerDp = startCornerDp.coerceAtLeast(0f)
        }

        val canSharedClose = !isInPipMode && !isLandscape && viewportWidthPx > 0f && viewportHeightPx > 0f
        closeTargetBounds = if (canSharedClose) {
            registry?.lookupVisibleBounds(
                key = videoKey,
                viewportWidthPx = viewportWidthPx,
                viewportHeightPx = viewportHeightPx,
                rootOffsetX = rootOffset.x,
                rootOffsetY = rootOffset.y,
            )
        } else {
            null
        }
        if (closeTargetBounds != null) {
            registry?.hiddenKey = videoKey
        } else {
            registry?.clearHiddenIfMatches(videoKey)
        }
        transitionPhase = VideoTransitionPhase.CLOSING
    }

    DisposableEffect(registry, videoKey) {
        onDispose {
            registry?.clearHiddenIfMatches(videoKey)
        }
    }

    LaunchedEffect(videoKey) {
        if (skipOpenTransition) {
            transitionPhase = VideoTransitionPhase.OPEN
            openProgress.snapTo(1f)
            val canHideSourceCell = !isInPipMode && !isLandscape && viewportWidthPx > 0f && viewportHeightPx > 0f
            if (canHideSourceCell) {
                val found = registry?.lookupVisibleBounds(
                    key = videoKey,
                    viewportWidthPx = viewportWidthPx,
                    viewportHeightPx = viewportHeightPx,
                    rootOffsetX = rootOffset.x,
                    rootOffsetY = rootOffset.y,
                )
                if (found != null) {
                    openSourceBounds = found
                    registry?.hiddenKey = videoKey
                }
            }
            return@LaunchedEffect
        }
        val canSharedOpen = !isInPipMode && !isLandscape && viewportWidthPx > 0f && viewportHeightPx > 0f
        val found = if (canSharedOpen) {
            registry?.lookupVisibleBounds(
                key = videoKey,
                viewportWidthPx = viewportWidthPx,
                viewportHeightPx = viewportHeightPx,
                rootOffsetX = rootOffset.x,
                rootOffsetY = rootOffset.y,
            )
        } else {
            null
        }
        openSourceBounds = found
        if (found != null) {
            registry?.hiddenKey = videoKey
            openProgress.snapTo(0f)
            openProgress.animateTo(
                targetValue = 1f,
                animationSpec = FolioMotion.mediaOpenSpring(),
            )
        } else {
            openProgress.snapTo(0f)
            openProgress.animateTo(
                targetValue = 1f,
                animationSpec = FolioMotion.fadeSpec(),
            )
        }
        if (transitionPhase == VideoTransitionPhase.OPENING) {
            transitionPhase = VideoTransitionPhase.OPEN
        }
    }

    LaunchedEffect(transitionPhase) {
        if (transitionPhase == VideoTransitionPhase.CLOSING) {
            closeProgress.snapTo(0f)
            if (closeTargetBounds != null) {
                closeProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = FolioMotion.mediaCloseSpring(),
                )
            } else {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                closeProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = FolioMotion.fadeSpec(),
                )
            }
            registry?.clearHiddenIfMatches(videoKey)
            onDismiss()
        }
    }

    FolioPredictiveBackEffect(
        enabled = !isInPipMode && transitionPhase == VideoTransitionPhase.OPEN,
        onProgress = { progress, fromRight, _ ->
            if (transitionPhase != VideoTransitionPhase.OPEN) return@FolioPredictiveBackEffect
            predictiveBackReturnJob?.cancel()
            predictiveBackReturnJob = null
            isDraggingPredictiveBack = true
            predictiveSwipeFromRight = fromRight
            val clamped = progress.coerceIn(0f, 1f)
            livePredictiveProgress = clamped
            if (clamped > 0.01f) {
                recentCancelledBackProgress = 0f
            }
        },
        onCancel = {
            if (transitionPhase != VideoTransitionPhase.OPEN) return@FolioPredictiveBackEffect
            val startP = livePredictiveProgress.coerceIn(0f, 1f)
            recentCancelledBackProgress = startP
            recentCancelledBackFromRight = predictiveSwipeFromRight
            recentCancelledBackAtMs = SystemClock.uptimeMillis()
            isDraggingPredictiveBack = false
            livePredictiveProgress = 0f
            predictiveBackReturnJob?.cancel()
            predictiveBackReturnJob = scope.launch {
                predictiveBackReturnAnim.snapTo(startP)
                predictiveBackReturnAnim.animateTo(0f, FolioMotion.mediaDismissSpring())
            }
        },
        onCommit = { _ ->
            if (transitionPhase != VideoTransitionPhase.OPEN) return@FolioPredictiveBackEffect
            predictiveBackReturnJob?.cancel()
            predictiveBackReturnJob = null
            val elapsed = SystemClock.uptimeMillis() - recentCancelledBackAtMs
            val p = FolioPageTransitionMath.resolveCommitBackProgress(
                isDragging = isDraggingPredictiveBack,
                liveProgress = livePredictiveProgress,
                returnAnimProgress = predictiveBackReturnAnim.value,
                recentCancelledProgress = recentCancelledBackProgress,
                elapsedSinceCancelMs = elapsed,
            )
            val fromRight = if (isDraggingPredictiveBack || predictiveBackReturnAnim.value >= recentCancelledBackProgress) {
                predictiveSwipeFromRight
            } else {
                recentCancelledBackFromRight
            }
            isDraggingPredictiveBack = false
            livePredictiveProgress = 0f
            recentCancelledBackProgress = 0f
            if (p > 0.01f) {
                val scale = 1f - 0.16f * p
                val dir = if (fromRight) -1f else 1f
                val tx = dir * viewportWidthPx * 0.06f * p
                val cornerDp = 20f * p
                requestAnimatedClose(
                    dragOffset = Offset(tx, 0f),
                    dragScale = scale,
                    startAlpha = (1f - 0.65f * p).coerceIn(0f, 1f),
                    startCornerDp = cornerDp,
                )
            } else {
                requestAnimatedClose()
            }
        },
    )

    val predP = if (!isInPipMode && transitionPhase == VideoTransitionPhase.OPEN) {
        (if (isDraggingPredictiveBack) livePredictiveProgress else predictiveBackReturnAnim.value).coerceIn(0f, 1f)
    } else {
        0f
    }
    val backdropAlpha = when {
        isInPipMode -> 1f
        transitionPhase == VideoTransitionPhase.OPENING -> openProgress.value.coerceIn(0f, 1f)
        transitionPhase == VideoTransitionPhase.OPEN -> (1f - 0.65f * predP).coerceIn(0f, 1f)
        transitionPhase == VideoTransitionPhase.CLOSING -> computeClosingBackdropAlpha(closeStartBackdropAlpha, closeProgress.value)
        else -> 1f
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                rootOffset = coords.positionInWindow()
                viewportWidthPx = coords.size.width.toFloat()
                viewportHeightPx = coords.size.height.toFloat()
            }
            .background(Color.Black.copy(alpha = backdropAlpha)),
    ) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        viewportWidthPx = widthPx
        viewportHeightPx = heightPx
        val latestPlaybackSpeed by rememberUpdatedState(playbackSpeed)
        val latestDurationMs by rememberUpdatedState(durationMs)
        val latestWidthPx by rememberUpdatedState(widthPx)
        val latestHeightPx by rememberUpdatedState(heightPx)
        val latestIsMuted by rememberUpdatedState(isMuted)

        val syncOpenBounds = remember(videoKey, constraints.maxWidth, constraints.maxHeight, rootOffset, isInPipMode, isLandscape) {
            if (!skipOpenTransition && !isInPipMode && !isLandscape) {
                registry?.lookupVisibleBounds(
                    key = videoKey,
                    viewportWidthPx = widthPx,
                    viewportHeightPx = heightPx,
                    rootOffsetX = rootOffset.x,
                    rootOffsetY = rootOffset.y,
                )
            } else {
                null
            }
        }
        val activeOpenBounds = openSourceBounds ?: syncOpenBounds
        val currentAspect = currentVideoAspectRatio(activeOpenBounds)
        val fittedRect = computeFittedRect(widthPx, heightPx, currentAspect)

        val sharedOpening = !isInPipMode && transitionPhase == VideoTransitionPhase.OPENING && activeOpenBounds != null
        val sharedClosing = !isInPipMode && transitionPhase == VideoTransitionPhase.CLOSING && closeTargetBounds != null
        val fallbackClosing = !isInPipMode && transitionPhase == VideoTransitionPhase.CLOSING && closeTargetBounds == null
        val fallbackOpening = !isInPipMode && transitionPhase == VideoTransitionPhase.OPENING && activeOpenBounds == null

        val activeFrameRect: MediaSourceBounds? = when {
            sharedOpening -> lerpBounds(activeOpenBounds!!, fittedRect, openProgress.value.coerceIn(0f, 1.04f))
            sharedClosing -> lerpBounds(closeStartBounds ?: fittedRect, closeTargetBounds!!, closeProgress.value.coerceIn(0f, 1.04f))
            else -> null
        }

        val playerContainerModifier = if (activeFrameRect != null) {
            val cornerDp = with(density) { activeFrameRect.cornerRadiusPx.toDp() }
            val wDp = with(density) { activeFrameRect.width.toDp() }
            val hDp = with(density) { activeFrameRect.height.toDp() }
            Modifier
                .offset { IntOffset(activeFrameRect.left.roundToInt(), activeFrameRect.top.roundToInt()) }
                .size(wDp, hDp)
                .clip(RoundedCornerShape(cornerDp))
        } else {
            val cp = closeProgress.value.coerceIn(0f, 1f)
            val s = when {
                fallbackOpening -> 0.92f + 0.08f * openProgress.value
                predP > 0f -> 1f - 0.16f * predP
                fallbackClosing -> closeStartScale * (1f - 0.14f * cp)
                else -> 1f
            }
            val tx = when {
                predP > 0f -> (if (predictiveSwipeFromRight) -1f else 1f) * widthPx * 0.06f * predP
                fallbackClosing -> closeStartTx * (1f + 0.35f * cp)
                else -> 0f
            }
            val activeCornerDp = when {
                predP > 0.01f -> 20f * predP
                fallbackClosing -> closeStartCornerDp + (20f - closeStartCornerDp).coerceAtLeast(0f) * cp
                else -> 0f
            }
            val a = when {
                fallbackOpening -> openProgress.value.coerceIn(0f, 1f)
                fallbackClosing -> (1f - cp).coerceIn(0f, 1f)
                else -> 1f
            }
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = s
                    scaleY = s
                    translationX = tx
                    alpha = a
                    if (activeCornerDp > 0.5f) {
                        shape = RoundedCornerShape(activeCornerDp.dp)
                        clip = true
                    }
                }
        }

        Box(modifier = playerContainerModifier) {
            AndroidView(
                factory = { ctx ->
                    val view = LayoutInflater.from(ctx)
                        .inflate(R.layout.folio_texture_player_view, null, false) as PlayerView
                    view.apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        player = exoPlayer
                    }
                },
                update = { view ->
                    view.player = exoPlayer
                    view.resizeMode = if (activeFrameRect != null) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                    view.subtitleView?.visibility = if (activeSubtitleTrack != null) View.GONE else View.VISIBLE
                },
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (!isInPipMode && transitionPhase == VideoTransitionPhase.OPEN) {
                        Modifier
                            .pointerInput(exoPlayer) {
                                val doubleTapSlopPx = 100.dp.toPx()
                                var pendingSingleTapJob: Job? = null
                                var lastTapPosition: Offset? = null
                                var lastTapTimeMs = 0L

                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val downTimeMs = System.currentTimeMillis()
                                    val previousTapPos = lastTapPosition
                                    val isPotentialDoubleTap = pendingSingleTapJob?.isActive == true &&
                                        downTimeMs - lastTapTimeMs <= viewConfiguration.doubleTapTimeoutMillis &&
                                        previousTapPos != null &&
                                        (down.position - previousTapPos).getDistance() <= doubleTapSlopPx
                                    if (isPotentialDoubleTap) {
                                        pendingSingleTapJob?.cancel()
                                        pendingSingleTapJob = null
                                    }

                                    val touchSlop = viewConfiguration.touchSlop
                                    var mode = VideoGestureMode.NONE
                                    var prevPos = down.position
                                    var totalDx = 0f
                                    var totalDy = 0f
                                    var endedNormally = false

                                    var brightness = activity?.window?.attributes?.screenBrightness
                                        ?.takeIf { it in 0f..1f } ?: 0.5f
                                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                    var volFloat = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                                    var dragTargetMs = 0L

                                    val boostJob = scope.launch {
                                        delay(350L)
                                        if (canActivateLongPressBoost(mode)) {
                                            pendingSingleTapJob?.cancel()
                                            pendingSingleTapJob = null
                                            mode = VideoGestureMode.LONG_PRESS_BOOST
                                            haptics.tick()
                                            val boosted = (latestPlaybackSpeed * 2f).coerceAtMost(4f)
                                            exoPlayer.playbackParameters = PlaybackParameters(boosted)
                                            boostSpeedLabel = formatSpeed(boosted)
                                            isLongPressBoosting = true
                                        }
                                    }

                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id }
                                                ?: break
                                            if (!change.pressed) {
                                                endedNormally = true
                                                break
                                            }

                                            val step = change.position - prevPos
                                            prevPos = change.position
                                            totalDx += step.x
                                            totalDy += step.y

                                            if (mode == VideoGestureMode.NONE) {
                                                val nextMode = resolveLockedGestureMode(
                                                    currentMode = mode,
                                                    totalDx = totalDx,
                                                    totalDy = totalDy,
                                                    touchSlop = touchSlop,
                                                    downX = down.position.x,
                                                    viewportWidthPx = latestWidthPx,
                                                )
                                                if (nextMode != VideoGestureMode.NONE) {
                                                    pendingSingleTapJob?.cancel()
                                                    pendingSingleTapJob = null
                                                    boostJob.cancel()
                                                    mode = nextMode
                                                    when (nextMode) {
                                                        VideoGestureMode.VERTICAL_BRIGHTNESS -> {
                                                            brightness = activity?.window?.attributes?.screenBrightness
                                                                ?.takeIf { it in 0f..1f } ?: 0.5f
                                                        }
                                                        VideoGestureMode.VERTICAL_VOLUME -> {
                                                            volFloat = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                                                        }
                                                        VideoGestureMode.HORIZONTAL_SEEK -> {
                                                            dragTargetMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                                            seekPreviewMs = dragTargetMs
                                                        }
                                                        VideoGestureMode.NONE,
                                                        VideoGestureMode.LONG_PRESS_BOOST,
                                                        -> Unit
                                                    }
                                                }
                                            }

                                            when (mode) {
                                                VideoGestureMode.LONG_PRESS_BOOST -> {
                                                    change.consume()
                                                }
                                                VideoGestureMode.VERTICAL_BRIGHTNESS -> {
                                                    change.consume()
                                                    val deltaFraction = -step.y / (latestHeightPx * 0.65f)
                                                    brightness = (brightness + deltaFraction).coerceIn(0.05f, 1f)
                                                    activity?.window?.let { win ->
                                                        val attrs = win.attributes
                                                        attrs.screenBrightness = brightness
                                                        win.attributes = attrs
                                                    }
                                                    hudIcon = Icons.Rounded.BrightnessMedium
                                                    hudLabel = "亮度 ${(brightness * 100).roundToInt()}%"
                                                }
                                                VideoGestureMode.VERTICAL_VOLUME -> {
                                                    change.consume()
                                                    val deltaFraction = -step.y / (latestHeightPx * 0.65f)
                                                    volFloat = (volFloat + deltaFraction * maxVol).coerceIn(0f, maxVol.toFloat())
                                                    audioManager.setStreamVolume(
                                                        AudioManager.STREAM_MUSIC,
                                                        volFloat.roundToInt(),
                                                        0,
                                                    )
                                                    if (volFloat > 0f && latestIsMuted) {
                                                        isMuted = false
                                                        exoPlayer.volume = 1f
                                                    }
                                                    hudIcon = if (volFloat <= 0f) {
                                                        Icons.AutoMirrored.Rounded.VolumeOff
                                                    } else {
                                                        Icons.AutoMirrored.Rounded.VolumeUp
                                                    }
                                                    hudLabel = "音量 ${((volFloat / maxVol) * 100).roundToInt()}%"
                                                }
                                                VideoGestureMode.HORIZONTAL_SEEK -> {
                                                    change.consume()
                                                    val dur = latestDurationMs
                                                    if (dur > 0L) {
                                                        val deltaMs = ((step.x / latestWidthPx) * 90_000f).toLong()
                                                        dragTargetMs = (dragTargetMs + deltaMs).coerceIn(0L, dur)
                                                        seekPreviewMs = dragTargetMs
                                                        hudIcon = Icons.Rounded.FastForward
                                                        hudLabel = "${formatMediaTime(dragTargetMs)} / ${formatMediaTime(dur)}"
                                                    }
                                                }
                                                VideoGestureMode.NONE -> Unit
                                            }
                                        }
                                    } finally {
                                        boostJob.cancel()
                                        if (mode == VideoGestureMode.LONG_PRESS_BOOST) {
                                            exoPlayer.playbackParameters = PlaybackParameters(latestPlaybackSpeed)
                                            isLongPressBoosting = false
                                        }
                                        if (mode == VideoGestureMode.HORIZONTAL_SEEK) {
                                            if (endedNormally) {
                                                seekPreviewMs?.let { target -> exoPlayer.seekTo(target) }
                                            }
                                            seekPreviewMs = null
                                        }
                                        if (mode == VideoGestureMode.NONE && endedNormally) {
                                            if (isPotentialDoubleTap) {
                                                lastTapPosition = null
                                                lastTapTimeMs = 0L
                                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                            } else {
                                                lastTapPosition = down.position
                                                lastTapTimeMs = downTimeMs
                                                pendingSingleTapJob = scope.launch {
                                                    delay(viewConfiguration.doubleTapTimeoutMillis)
                                                    pendingSingleTapJob = null
                                                    showControls = !showControls
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                    } else {
                        Modifier
                    },
                ),
            )

            if (!hasRenderedFirstFrame) {
                if (previewBmp != null && !previewBmp.isRecycled) {
                    Image(
                        bitmap = previewBmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = if (activeFrameRect != null) ContentScale.Crop else ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = null,
                        contentScale = if (activeFrameRect != null) ContentScale.Crop else ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        val activeCueText = remember(activeSubtitleCues, currentPosMs, activeSubtitleTrack) {
            if (activeSubtitleTrack == null) {
                null
            } else {
                ExternalSubtitleLoader.activeSubtitleText(activeSubtitleCues, currentPosMs)
            }
        }
        val subtitleTransform = computeVideoSubtitleLayerTransform(
            isOpening = transitionPhase == VideoTransitionPhase.OPENING,
            isClosing = transitionPhase == VideoTransitionPhase.CLOSING,
            isSharedClose = sharedClosing,
            isInPipMode = isInPipMode,
            predictiveProgress = predP,
            predictiveSwipeFromRight = predictiveSwipeFromRight,
            viewportWidthPx = widthPx,
            closeProgress = closeProgress.value,
            closeStartScale = closeStartScale,
            closeStartTx = closeStartTx,
        )
        if (!activeCueText.isNullOrBlank() && subtitleTransform.visible) {
            val controlsVisibleForSubtitle = if (transitionPhase == VideoTransitionPhase.CLOSING) {
                closeStartShowControls
            } else {
                showControls
            }
            val subtitleBottomPadding = when {
                isInPipMode -> 10.dp
                controlsVisibleForSubtitle -> 128.dp
                else -> 32.dp
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = subtitleTransform.scale
                        scaleY = subtitleTransform.scale
                        translationX = subtitleTransform.translationX
                        alpha = subtitleTransform.alpha
                    },
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.68f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = subtitleBottomPadding),
                ) {
                    Text(
                        text = activeCueText,
                        color = Color.White,
                        fontSize = if (isInPipMode) 11.sp else 15.sp,
                        lineHeight = if (isInPipMode) 14.sp else 20.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        if (!isInPipMode && transitionPhase == VideoTransitionPhase.OPEN) {
            if (isLongPressBoosting) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 60.dp)
                        .clip(CircleShape)
                        .background(Color(0xB8131317))
                        .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "倍速播放中 ${boostSpeedLabel}x",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }

            // Center Buffering Indicator (subtle Braun OLED Dark Capsule)
            AnimatedVisibility(
                visible = showBufferingSpinner && hudLabel == null,
                enter = FolioMotion.overlayControlsEnter(),
                exit = FolioMotion.overlayControlsExit(),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xA6131317))
                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Center Gesture HUD (Braun OLED Dark Capsule)
            hudLabel?.let { label ->
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(CircleShape)
                        .background(Color(0xBD131317))
                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = hudIcon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = label,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }

            // Top & Bottom Floating Capsule Chrome
            AnimatedVisibility(
                visible = showControls && predP < 0.05f,
                enter = FolioMotion.overlayControlsEnter(),
                exit = FolioMotion.overlayControlsExit(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Top Floating Back + Title Pill
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .then(if (isLandscape) Modifier.displayCutoutPadding() else Modifier)
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(0xA6131317))
                                .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                .clickable(onClick = { requestAnimatedClose() }),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "返回",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        if (title.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xA6131317))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = title,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Bottom Floating Frosted Dark Deck: Row 1 Precision Scrubber, Row 2 Action Pills
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .then(if (isLandscape) Modifier.displayCutoutPadding() else Modifier)
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xB8131317))
                            .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val effectivePos = seekPreviewMs ?: currentPosMs
                        val sliderFraction = if (durationMs > 0L) {
                            (effectivePos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .clickable {
                                        haptics.tick()
                                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "暂停" else "播放",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Text(
                                text = formatMediaTime(effectivePos),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            )
                            PrecisionVideoScrubber(
                                fraction = sliderFraction,
                                enabled = durationMs > 0L,
                                onScrubFraction = { frac ->
                                    if (durationMs > 0L) {
                                        seekPreviewMs = (frac * durationMs).toLong()
                                    }
                                },
                                onScrubFinished = {
                                    seekPreviewMs?.let { exoPlayer.seekTo(it) }
                                    seekPreviewMs = null
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = formatMediaTime(durationMs),
                                color = Color.White.copy(alpha = 0.72f),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            )
                        }

                        // Toolbar BELOW progress bar: Mute | Speed | Quality | Subtitle? | Save | Orientation | PiP
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            VideoDeckIconPill(
                                icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = if (isMuted) "取消静音" else "静音",
                                onClick = {
                                    haptics.tick()
                                    isMuted = !isMuted
                                    exoPlayer.volume = if (isMuted) 0f else 1f
                                },
                            )

                            VideoDeckTextPill(
                                text = "${formatSpeed(playbackSpeed)}x",
                                highlighted = playbackSpeed != 1f,
                                onClick = { showSpeedMenu = true },
                            )

                            val curLabel = if (selectedQualityIdx in effectiveQualities.indices) {
                                effectiveQualities[selectedQualityIdx].label
                            } else {
                                inferQualityLabelFromUrl(currentPlayingUrl) ?: "默认"
                            }
                            VideoDeckTextPill(
                                text = curLabel,
                                enabled = effectiveQualities.size > 1,
                                onClick = { showQualityMenu = true },
                            )

                            if (resolvedSubtitles.isNotEmpty()) {
                                val subLabel = activeSubtitleTrack?.label ?: "字幕关"
                                VideoDeckTextPill(
                                    text = subLabel,
                                    highlighted = activeSubtitleTrack != null,
                                    onClick = { showSubtitleMenu = true },
                                )
                            }

                            VideoDeckIconPill(
                                icon = Icons.Rounded.Download,
                                contentDescription = "保存视频",
                                onClick = {
                                    haptics.confirm()
                                    scope.launch {
                                        val res = MediaStoreSaver.saveVideoToGallery(context, okHttpClient, activeVideoUrl)
                                        snackbarHostState.showSnackbar(
                                            res.fold(
                                                onSuccess = { "视频已保存至 Movies/FolioMedia ($it)" },
                                                onFailure = { "保存失败：${it.message}" },
                                            ),
                                        )
                                    }
                                },
                            )

                            VideoDeckIconPill(
                                icon = if (isLandscape) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                contentDescription = if (isLandscape) "切换竖屏" else "切换横屏",
                                onClick = {
                                    haptics.tick()
                                    activity?.requestedOrientation = if (isLandscape) {
                                        ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
                                    } else {
                                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    }
                                },
                            )

                            VideoDeckIconPill(
                                icon = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = "开启画中画小窗",
                                onClick = {
                                    haptics.tick()
                                    val pipAspect = currentVideoAspectRatio()
                                    val pipW = if (decodedVideoWidth > 0 && decodedVideoHeight > 0) {
                                        decodedVideoWidth
                                    } else {
                                        (pipAspect * 1000f).roundToInt().coerceAtLeast(1)
                                    }
                                    val pipH = if (decodedVideoWidth > 0 && decodedVideoHeight > 0) {
                                        decodedVideoHeight
                                    } else {
                                        1000
                                    }
                                    videoPipBridge.requestEnterPip(pipW, pipH)
                                },
                            )
                        }
                    }
                }
            }

            if (showSpeedMenu) {
                val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                DarkVideoOptionSheet(
                    title = "播放倍速",
                    options = speeds.map { "${formatSpeed(it)}x" },
                    selectedIndex = speeds.indexOfFirst { it == playbackSpeed },
                    onSelectIndex = { idx ->
                        val spd = speeds[idx]
                        playbackSpeed = spd
                        exoPlayer.playbackParameters = PlaybackParameters(spd)
                        haptics.tick()
                        showSpeedMenu = false
                    },
                    onDismiss = { showSpeedMenu = false },
                )
            }

            if (showQualityMenu) {
                DarkVideoOptionSheet(
                    title = "视频清晰度",
                    options = effectiveQualities.map { it.label },
                    selectedIndex = selectedQualityIdx,
                    onSelectIndex = { idx ->
                        val opt = effectiveQualities[idx]
                        showQualityMenu = false
                        userManuallySelectedQuality = true
                        haptics.tick()
                        if (opt.url != currentPlayingUrl) {
                            VideoAudioDiagnostics.record(
                                tag = "QualityManual",
                                message = "to=${VideoAudioDiagnostics.sanitizeUrlForLog(opt.url)} label=${opt.label}",
                            )
                            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                            val wasPlaying = exoPlayer.isPlaying
                            currentPlayingUrl = opt.url
                            exoPlayer.setMediaItem(MediaItem.fromUri(opt.url))
                            exoPlayer.prepare()
                            exoPlayer.seekTo(pos)
                            exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
                            exoPlayer.volume = if (isMuted) 0f else 1f
                            exoPlayer.playWhenReady = wasPlaying
                            hudIcon = Icons.Rounded.FastForward
                            hudLabel = "已切换至 ${opt.label}"
                        }
                    },
                    onDismiss = { showQualityMenu = false },
                )
            }

            if (showSubtitleMenu) {
                val options = listOf("关闭字幕") + resolvedSubtitles.map { it.label }
                val activeIdx = activeSubtitleTrack?.let { active ->
                    resolvedSubtitles.indexOfFirst { canonicalSubtitleKey(it.url) == canonicalSubtitleKey(active.url) }
                } ?: -1
                val selectedIdx = if (activeIdx in resolvedSubtitles.indices) activeIdx + 1 else 0
                DarkVideoOptionSheet(
                    title = "外挂字幕",
                    options = options,
                    selectedIndex = selectedIdx,
                    onSelectIndex = { idx ->
                        haptics.tick()
                        showSubtitleMenu = false
                        if (idx == 0) {
                            subtitleDisabledByUser = true
                            selectedSubtitleKey = null
                            hudIcon = Icons.Rounded.FastForward
                            hudLabel = "已关闭外挂字幕"
                        } else {
                            val track = resolvedSubtitles[idx - 1]
                            subtitleDisabledByUser = false
                            selectedSubtitleKey = canonicalSubtitleKey(track.url)
                            hudIcon = Icons.Rounded.FastForward
                            hudLabel = "已开启 ${track.label}"
                        }
                    },
                    onDismiss = { showSubtitleMenu = false },
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 128.dp),
            )
        }
    }
}

@Composable
private fun PrecisionVideoScrubber(
    fraction: Float,
    enabled: Boolean,
    onScrubFraction: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    val clamped = fraction.coerceIn(0f, 1f)
    val thumbSizePx = with(density) { 12.dp.toPx() }

    Box(
        modifier = modifier
            .height(28.dp)
            .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val frac = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                    onScrubFraction(frac)
                    onScrubFinished()
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        onScrubFraction((offset.x / trackWidthPx).coerceIn(0f, 1f))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        onScrubFraction((change.position.x / trackWidthPx).coerceIn(0f, 1f))
                    },
                    onDragEnd = { onScrubFinished() },
                    onDragCancel = { onScrubFinished() },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.24f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .height(3.dp)
                    .background(Color.White),
            )
        }
        Box(
            modifier = Modifier
                .offset {
                    val maxX = (trackWidthPx - thumbSizePx).coerceAtLeast(0f)
                    IntOffset((maxX * clamped).roundToInt(), 0)
                }
                .size(12.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

@Composable
private fun VideoDeckIconPill(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun VideoDeckTextPill(
    text: String,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(
                when {
                    highlighted -> tokens.accent
                    else -> Color.White.copy(alpha = 0.12f)
                },
            )
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.55f),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DarkVideoOptionSheet(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    FolioModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF131317),
        scrimColor = Color(0x9E000000),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = { FolioSheetHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFF5F5F7),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1D1D23))
                    .border(0.75.dp, Color(0x24F5F5F7), RoundedCornerShape(16.dp)),
            ) {
                options.forEachIndexed { idx, label ->
                    val selected = idx == selectedIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .clickable { onSelectIndex(idx) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                fontFeatureSettings = "tnum",
                            ),
                            color = Color(0xFFF5F5F7),
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "已选中",
                                tint = FolioDesign.tokens.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (idx < options.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.75.dp,
                            color = Color(0x18F5F5F7),
                        )
                    }
                }
            }
        }
    }
}

private fun formatSpeed(speed: Float): String {
    return if (speed % 1f == 0f) {
        String.format(Locale.US, "%.1f", speed)
    } else {
        speed.toString().trimEnd('0').trimEnd('.')
    }
}

private fun formatMediaTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", min, sec)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal fun inferQualityRankFromUrlOrLabel(label: String, url: String): Int {
    val labelLower = label.lowercase()
    val urlLower = url.lowercase()
    val combined = "$labelLower $urlLower"
    return when {
        combined.contains("2160") || combined.contains("4k") -> 2160
        combined.contains("1440") || combined.contains("2k") -> 1440
        combined.contains("1080") -> 1080
        combined.contains("720") -> 720
        combined.contains("540") -> 540
        combined.contains("480") || labelLower.contains("hd") || urlLower.contains("label=mp4_hd") -> 480
        combined.contains("360") || labelLower.contains("ld") || labelLower.contains("sd") ||
            urlLower.contains("label=mp4_ld") || urlLower.contains("label=mp4_sd") -> 360
        else -> 0
    }
}

internal fun inferQualityLabelFromUrl(url: String): String? =
    when (inferQualityRankFromUrlOrLabel("", url)) {
        2160 -> "4K"
        1440 -> "2K"
        1080 -> "1080P"
        720 -> "720P"
        540 -> "540P"
        480 -> "480P"
        360 -> "360P"
        else -> null
    }

internal fun resolveMatchedQualityIndex(
    qualities: List<VideoQualityOption>,
    currentUrl: String,
): Int {
    if (qualities.isEmpty()) return -1
    if (currentUrl.isBlank()) return 0
    val exact = qualities.indexOfFirst { it.url == currentUrl }
    if (exact >= 0) return exact

    val currentPath = currentUrl.substringBefore('?')
    if (currentPath.isNotBlank()) {
        val byPath = qualities.indexOfFirst { it.url.substringBefore('?') == currentPath }
        if (byPath >= 0) return byPath
    }

    val currentRank = inferQualityRankFromUrlOrLabel("", currentUrl)
    if (currentRank > 0) {
        val nonHevcMatch = qualities.indexOfFirst { opt ->
            !opt.label.contains("HEVC", ignoreCase = true) &&
                inferQualityRankFromUrlOrLabel(opt.label, opt.url) == currentRank
        }
        if (nonHevcMatch >= 0) return nonHevcMatch
        val anyMatch = qualities.indexOfFirst { opt ->
            inferQualityRankFromUrlOrLabel(opt.label, opt.url) == currentRank
        }
        if (anyMatch >= 0) return anyMatch
    }
    return -1
}

internal fun canonicalSubtitleKey(url: String): String =
    url.substringBefore('?').lowercase()

internal fun resolveVerifiedSubtitleTracks(
    tracks: List<VideoSubtitleTrack>,
    cuesByKey: Map<String, List<SubtitleCue>>,
): List<VideoSubtitleTrack> {
    if (tracks.isEmpty()) return emptyList()
    val relabeled = tracks.map { track ->
        val cues = cuesByKey[canonicalSubtitleKey(track.url)].orEmpty()
        if (cues.isEmpty()) {
            track
        } else {
            val (detectedLang, detectedLabel) = ExternalSubtitleLoader.detectSubtitleLanguage(
                cues = cues,
                fallbackLanguage = track.language,
                fallbackLabel = track.label,
            )
            track.copy(language = detectedLang, label = detectedLabel)
        }
    }
    val sorted = relabeled.sortedBy {
        when {
            it.language == "zh" || it.language == "zh-hant" -> 0
            it.language.startsWith("zh-") || it.language == "bilingual" -> 1
            else -> 2
        }
    }
    val labelCounts = hashMapOf<String, Int>()
    return sorted.map { track ->
        val count = (labelCounts[track.label] ?: 0) + 1
        labelCounts[track.label] = count
        if (count == 1) track else track.copy(label = "${track.label} ($count)")
    }
}

internal fun resolveActiveSubtitleTrack(
    tracks: List<VideoSubtitleTrack>,
    selectedKey: String?,
    disabledByUser: Boolean,
): VideoSubtitleTrack? {
    if (disabledByUser || tracks.isEmpty()) return null
    if (!selectedKey.isNullOrBlank()) {
        tracks.firstOrNull { canonicalSubtitleKey(it.url) == selectedKey }?.let { return it }
    }
    return tracks.first()
}

internal fun selectPreferredInitialQualityUrl(
    qualities: List<VideoQualityOption>,
    fallbackUrl: String,
    preferHighQuality: Boolean,
): String {
    if (qualities.isEmpty()) return fallbackUrl
    val preferred = if (preferHighQuality) {
        fallbackUrl.ifBlank { qualities.firstOrNull()?.url.orEmpty() }
    } else {
        selectStandardQuality(qualities)?.url ?: fallbackUrl.ifBlank { qualities.last().url }
    }
    return preferred
}

internal fun selectStandardQuality(qualities: List<VideoQualityOption>): VideoQualityOption? {
    val nonHevc = qualities.filterNot { it.label.contains("HEVC", ignoreCase = true) }
        .ifEmpty { qualities }
    if (nonHevc.isEmpty()) return null
    val exactStandard = nonHevc.firstOrNull { opt ->
        val l = opt.label.lowercase()
        l.contains("480") || l.contains("540") || l.contains("标清") || l.contains("流畅")
    }
    return exactStandard ?: nonHevc.minByOrNull { inferQualityRankFromUrlOrLabel(it.label, it.url).takeIf { r -> r > 0 } ?: Int.MAX_VALUE }
}

internal fun selectAutoUpgradeQuality(
    qualities: List<VideoQualityOption>,
    currentUrl: String,
    preferHighQuality: Boolean = true,
): VideoQualityOption? {
    if (!preferHighQuality) {
        val standard = selectStandardQuality(qualities) ?: return null
        if (currentUrl.isBlank()) return standard
        if (standard.url == currentUrl) return null
        val standardRank = inferQualityRankFromUrlOrLabel(standard.label, standard.url)
        val currentRank = inferQualityRankFromUrlOrLabel("", currentUrl)
        return if (currentRank == 0 || standardRank < currentRank) standard else null
    }
    val best = qualities.firstOrNull { !it.label.contains("HEVC", ignoreCase = true) }
        ?: qualities.firstOrNull()
        ?: return null
    if (currentUrl.isBlank()) return best
    if (best.url == currentUrl) return null
    val bestRank = inferQualityRankFromUrlOrLabel(best.label, best.url)
    val currentRank = inferQualityRankFromUrlOrLabel("", currentUrl)
    return if (bestRank > currentRank && bestRank > 0) best else null
}
