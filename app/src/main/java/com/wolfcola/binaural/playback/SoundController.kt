package com.wolfcola.binaural.playback

import com.wolfcola.binaural.audio.BinauralEngine
import com.wolfcola.binaural.audio.EngineParams
import com.wolfcola.binaural.audio.GainCurve
import com.wolfcola.binaural.data.SettingsRepository
import com.wolfcola.binaural.data.SoundState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Process-wide owner of the current [SoundState]. UI edits land here; it pushes an immutable
 * [EngineParams] snapshot to the engine immediately (lock-free) and persists/announces the
 * change after a short debounce so slider drags never hit disk or the media session per frame.
 */
class SoundController(
    private val engine: BinauralEngine,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) {
    private val _sound = MutableStateFlow<SoundState?>(null)
    val sound: StateFlow<SoundState?> = _sound.asStateFlow()

    /** Debounced copy of [sound] for the notification / persistence (≤ 2 updates/s). */
    private val _settledSound = MutableStateFlow<SoundState?>(null)
    val settledSound: StateFlow<SoundState?> = _settledSound.asStateFlow()

    private var seq = 0L
    private var persistJob: Job? = null

    /** Seed from settings once (before the first frame). Later calls are ignored. */
    fun initIfNeeded(initial: SoundState) {
        if (_sound.value != null) return
        _sound.value = initial
        _settledSound.value = initial
        push(initial, glide = false)
    }

    fun update(new: SoundState, glide: Boolean = false) {
        if (new == _sound.value) return
        _sound.value = new
        push(new, glide)
        persistJob?.cancel()
        persistJob = scope.launch {
            delay(PERSIST_DEBOUNCE_MS)
            _settledSound.value = new
            settings.update { it.copy(lastSound = new) }
        }
    }

    private fun push(s: SoundState, glide: Boolean) {
        engine.setParams(
            EngineParams(
                leftHz = s.leftHz,
                rightHz = s.rightHz,
                leftGain = GainCurve.toLinear(s.leftGain),
                rightGain = GainCurve.toLinear(s.rightGain),
                glide = glide,
                seq = ++seq,
            )
        )
    }

    companion object {
        const val PERSIST_DEBOUNCE_MS = 500L
    }
}
