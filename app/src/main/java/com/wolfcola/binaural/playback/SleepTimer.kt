package com.wolfcola.binaural.playback

import com.wolfcola.binaural.audio.BinauralEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.ceil

/**
 * Sleep timer facade. The authoritative countdown lives in the engine (counted in rendered audio
 * frames, so it freezes while paused and needs no alarms or wakelocks). This class only
 * *displays* it: 1 Hz while the UI is visible, once a minute for the notification while playing
 * in the background, and not at all when paused in the background.
 */
class SleepTimer(
    private val engine: BinauralEngine,
    private val player: () -> BinauralPlayer,
    private val uiVisible: StateFlow<Boolean>,
    scope: CoroutineScope,
) {
    private val armed = MutableStateFlow(false)
    private val _remainingMs = MutableStateFlow<Long?>(null)
    val remainingMs: StateFlow<Long?> = _remainingMs.asStateFlow()

    init {
        scope.launch {
            combine(armed, engine.playing, uiVisible) { a, p, v -> Triple(a, p, v) }
                .collectLatest { (isArmed, playing, visible) ->
                    if (!isArmed) return@collectLatest
                    if (!playing && !visible) return@collectLatest
                    while (true) {
                        val r = engine.timerRemainingMs()
                        if (r == null) { clear(); return@collectLatest }
                        _remainingMs.value = r
                        player().setTimerText(notificationText(r))
                        delay(if (visible) 1_000L else 60_000L)
                    }
                }
        }
    }

    fun start(minutes: Int, fadeSeconds: Int) {
        engine.setTimer(minutes * 60_000L, fadeSeconds * 1_000L)
        _remainingMs.value = minutes * 60_000L
        armed.value = true
    }

    fun cancel() {
        engine.cancelTimer()
        clear()
    }

    private fun clear() {
        armed.value = false
        _remainingMs.value = null
        player().setTimerText(null)
    }

    private fun notificationText(ms: Long): String = "Stops in ${ceil(ms / 60_000.0).toInt()} min"

    companion object {
        fun formatClock(ms: Long): String {
            val total = (ms + 999) / 1000
            val h = total / 3600
            val m = (total % 3600) / 60
            val s = total % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
        }
    }
}
