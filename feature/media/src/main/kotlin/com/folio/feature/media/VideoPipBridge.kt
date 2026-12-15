package com.folio.feature.media

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates fullscreen video playback state, physical volume-key unmute events,
 * and Android system Picture-in-Picture (PiP) between `MainActivity` and [VideoPlayerOverlay].
 */
class VideoPipBridge {
    private val _isInPipMode = MutableStateFlow(false)
    val isInPipMode: StateFlow<Boolean> = _isInPipMode.asStateFlow()

    private val _isVideoActive = MutableStateFlow(false)
    val isVideoActive: StateFlow<Boolean> = _isVideoActive.asStateFlow()

    private val _isVideoPlaying = MutableStateFlow(false)
    val isVideoPlaying: StateFlow<Boolean> = _isVideoPlaying.asStateFlow()

    private val _volumeKeyUnmuteEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val volumeKeyUnmuteEvents: SharedFlow<Unit> = _volumeKeyUnmuteEvents.asSharedFlow()

    private val _pipTogglePlayPauseEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val pipTogglePlayPauseEvents: SharedFlow<Unit> = _pipTogglePlayPauseEvents.asSharedFlow()

    @Volatile
    var onRequestEnterPip: ((aspectWidth: Int, aspectHeight: Int) -> Unit)? = null

    fun setVideoSession(active: Boolean, playing: Boolean) {
        _isVideoActive.value = active
        _isVideoPlaying.value = active && playing
        if (!active) {
            _isInPipMode.value = false
        }
    }

    fun setInPipMode(inPip: Boolean) {
        _isInPipMode.value = inPip
    }

    fun emitVolumeKeyPressed() {
        if (_isVideoActive.value) {
            _volumeKeyUnmuteEvents.tryEmit(Unit)
        }
    }

    fun emitPipTogglePlayPause() {
        _pipTogglePlayPauseEvents.tryEmit(Unit)
    }

    fun requestEnterPip(aspectWidth: Int = 16, aspectHeight: Int = 9) {
        onRequestEnterPip?.invoke(aspectWidth.coerceAtLeast(1), aspectHeight.coerceAtLeast(1))
    }
}
