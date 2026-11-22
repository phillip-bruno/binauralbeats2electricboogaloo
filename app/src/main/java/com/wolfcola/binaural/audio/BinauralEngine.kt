package com.wolfcola.binaural.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.VolumeShaper
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sign

/**
 * Real-time binaural generator. Owns one [AudioTrack] in power-saving (deep buffer) mode.
 *
 * Threading: a single "binaural-engine" HandlerThread runs both commands and rendering. The
 * render loop is a self-reposting message that writes one chunk (WRITE_BLOCKING) at a time,
 * so commands interleave between chunks and never race the writer. The only cross-thread
 * inputs are the @Volatile [params] snapshot and the immediate mute in [duck]/[muteNow].
 *
 * Battery: nothing runs while stopped (no messages, no track). While the UI is hidden the
 * track buffer is the full 1 s and the writer wakes ~4×/s.
 */
class BinauralEngine(context: Context) {

    interface Listener {
        fun onTimerFinished()
        fun onEngineError()
    }

    private enum class State { STOPPED, PLAYING, FADING_OUT }

    val sampleRate: Int = run {
        val am = context.getSystemService(AudioManager::class.java)
        am?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
            ?.takeIf { it in 8_000..192_000 } ?: 48_000
    }

    private val thread = HandlerThread("binaural-engine", Process.THREAD_PRIORITY_AUDIO).apply { start() }
    private val handler = Handler(thread.looper)
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var params = EngineParams(528.0, 535.83, GainCurve.toLinear(40), GainCurve.toLinear(40))
    @Volatile var listener: Listener? = null

    private val _playing = MutableStateFlow(false)
    /** True while audible playback is requested (false as soon as a fade-out starts). */
    val playing: StateFlow<Boolean> = _playing.asStateFlow()

    // ---- engine-thread state -------------------------------------------------------------
    private val core = SynthCore(sampleRate)
    private val maxChunk = sampleRate / 4
    private val buf = FloatArray(maxChunk * 2)
    @Volatile private var track: AudioTrack? = null
    private var shaper: VolumeShaper? = null
    private var state = State.STOPPED
    private var foreground = true
    private var deadObjectRebuilds = 0
    private var timerFadeMs = 0L
    private var timerDeadlineFrame = -1L

    // Published for cheap cross-thread reads of the timer countdown.
    @Volatile private var publishedFrames = 0L
    @Volatile private var publishedDeadline = -1L

    private val renderRunnable = Runnable { renderChunk() }
    private val fadeDoneRunnable = Runnable { onFadeOutDone() }
    private var fadeDoneAction: (() -> Unit)? = null
    private var fadeIsTimer = false
    // The duck ramp runs on the main thread: the engine thread blocks in write() for up to
    // 250 ms per chunk with the screen off, which would slow the ramp ~5x. setVolume is thread-safe.
    private var duckTarget = 1f
    @Volatile private var duckLevel = 1f
    private val duckStep = object : Runnable {
        override fun run() {
            val d = duckTarget - duckLevel
            duckLevel = if (abs(d) <= DUCK_STEP) duckTarget else duckLevel + DUCK_STEP * sign(d)
            setTrackVolume(track, duckLevel)
            if (duckLevel != duckTarget) main.postDelayed(this, DUCK_STEP_MS)
        }
    }

    // ---- public API (any thread) -----------------------------------------------------------

    fun setParams(p: EngineParams) {
        params = p
    }

    fun currentParams(): EngineParams = params

    /** True while this engine has an AudioTrack (playing or fading out). Any thread. */
    val outputActive: Boolean get() = track != null

    /**
     * Lower the beats (−12 dB) while other audio plays, or restore them. Ramps the track volume
     * over ~600 ms. Track volume is applied in the system mixer, after our deep buffer, so the
     * change is heard at once even with a 1 s buffer. It multiplies with the VolumeShaper fades.
     */
    fun setDuck(on: Boolean) = main.post {
        duckTarget = if (on) DUCK_VOLUME else 1f
        main.removeCallbacks(duckStep)
        duckStep.run()
    }

    fun play() = handler.post { startInternal() }

    /** Fade out over [fadeMs] then stop and release the track. */
    fun pause(fadeMs: Long = PAUSE_FADE_MS) = handler.post {
        when (state) {
            State.PLAYING -> beginFadeOut(fadeMs, perceptual = false) { stopInternal() }
            State.FADING_OUT -> if (fadeIsTimer) {
                // Pause (user, call or focus loss) during the sleep-timer fade: end the timer now
                // with a quick fade and report it finished, so playback can't resume after a call
                // with no timer.
                beginFadeOut(fadeMs, perceptual = false) {
                    stopInternal()
                    clearTimer()
                    main.post { listener?.onTimerFinished() }
                }
            }
            State.STOPPED -> Unit
        }
    }

    /** Headphones unplugged: mute instantly from the calling thread, then stop. */
    fun muteNow() {
        _playing.value = false
        try { track?.setVolume(0f) } catch (_: IllegalStateException) { }
        handler.postAtFrontOfQueue { stopInternal() }
    }

    /**
     * Set a sleep timer: playback fades out over [fadeMs] ending [totalMs] of *played* time
     * from now. Counts only while playing (it freezes when paused).
     */
    fun setTimer(totalMs: Long, fadeMs: Long) {
        // Publish an estimate immediately so readers never see "no timer" in between.
        publishedDeadline = publishedFrames + msToFrames(totalMs.coerceAtLeast(1_000L))
        handler.post { setTimerInternal(totalMs, fadeMs) }
    }

    private fun setTimerInternal(totalMs: Long, fadeMs: Long) {
        val total = totalMs.coerceAtLeast(1_000L)
        val fade = fadeMs.coerceIn(0L, total)
        timerFadeMs = fade
        core.setTimer(msToFrames(total - fade))
        timerDeadlineFrame = core.framesRendered + msToFrames(total)
        publishedDeadline = timerDeadlineFrame
        publishedFrames = core.framesRendered
        // Timer re-armed while already fading because of an old timer: cancel that fade.
        if (state == State.FADING_OUT && fadeIsTimer) resumeFromFade()
    }

    fun cancelTimer() {
        publishedDeadline = -1L
        handler.post {
            if (state == State.FADING_OUT && fadeIsTimer) resumeFromFade()
            clearTimer()
        }
    }

    /** Remaining sleep-timer time in ms, or null if no timer is set. Cheap; any thread. */
    fun timerRemainingMs(): Long? {
        val deadline = publishedDeadline
        if (deadline < 0) return null
        val left = (deadline - publishedFrames).coerceAtLeast(0)
        return left * 1000L / sampleRate
    }

    /** UI visible → short buffer for responsive sliders; hidden → 1 s deep buffer. */
    fun setForeground(visible: Boolean) = handler.post {
        foreground = visible
        track?.let { applyBufferSize(it) }
    }

    // ---- engine thread -----------------------------------------------------------------------

    private fun startInternal() {
        when (state) {
            State.PLAYING -> return
            State.FADING_OUT -> { resumeFromFade(); return }
            State.STOPPED -> Unit
        }
        val t = createTrack() ?: run { notifyError(); return }
        track = t
        core.applyParams(params)
        core.startFadeIn()
        try {
            t.play()
        } catch (e: IllegalStateException) {
            Log.w(TAG, "play() failed", e)
            releaseTrack(); notifyError(); return
        }
        state = State.PLAYING
        _playing.value = true
        deadObjectRebuilds = 0
        handler.post(renderRunnable)
    }

    private fun renderChunk() {
        if (state == State.STOPPED) return
        val t = track ?: return
        core.applyParams(params)
        val chunk = (t.bufferSizeInFrames / 4).coerceIn(MIN_CHUNK, maxChunk)
        val fired = core.render(buf, chunk)
        publishedFrames = core.framesRendered
        val written = t.write(buf, 0, chunk * 2, AudioTrack.WRITE_BLOCKING)
        if (written < 0) {
            if (written == AudioTrack.ERROR_DEAD_OBJECT && deadObjectRebuilds++ < MAX_REBUILDS) {
                Log.w(TAG, "AudioTrack dead; rebuilding")
                releaseTrack()
                val nt = createTrack()
                if (nt == null) { stopInternal(); notifyError(); return }
                track = nt
                try {
                    nt.play()
                } catch (e: IllegalStateException) {
                    Log.e(TAG, "play() after rebuild failed", e)
                    stopInternal(); notifyError(); return
                }
                when (state) {
                    State.PLAYING -> core.startFadeIn() // new track starts mid-wave: fade in, no click
                    State.FADING_OUT -> { onFadeOutDone(); return } // fade state is gone; finish now
                    State.STOPPED -> return
                }
            } else {
                Log.e(TAG, "AudioTrack write error $written; stopping")
                stopInternal(); notifyError(); return
            }
        }
        if (fired) onTimerFired()
        if (state != State.STOPPED) handler.post(renderRunnable)
    }

    private fun onTimerFired() {
        if (state != State.PLAYING) {
            // Fired during a user pause fade: playback is already stopping; just consume it.
            clearTimer()
            return
        }
        beginFadeOut(timerFadeMs, perceptual = true) {
            stopInternal()
            clearTimer()
            main.post { listener?.onTimerFinished() }
        }
    }

    private fun beginFadeOut(fadeMs: Long, perceptual: Boolean, onDone: () -> Unit) {
        val t = track ?: run { onDone(); return }
        _playing.value = false
        state = State.FADING_OUT
        fadeDoneAction = onDone
        fadeIsTimer = perceptual
        if (fadeMs <= 0) { onFadeOutDone(); return }
        val config = if (perceptual) dbFadeOut(fadeMs) else linearFade(fadeMs, toZero = true)
        applyShaper(t, config)
        handler.removeCallbacks(fadeDoneRunnable)
        handler.postDelayed(fadeDoneRunnable, fadeMs + 20)
    }

    private fun onFadeOutDone() {
        val action = fadeDoneAction ?: return
        fadeDoneAction = null
        action()
    }

    private fun resumeFromFade() {
        handler.removeCallbacks(fadeDoneRunnable)
        fadeDoneAction = null
        if (fadeIsTimer) clearTimer()
        fadeIsTimer = false
        track?.let { applyShaper(it, linearFade(PAUSE_FADE_MS, toZero = false)) }
        state = State.PLAYING
        _playing.value = true
    }

    private fun applyShaper(t: AudioTrack, config: VolumeShaper.Configuration) {
        try {
            val s = shaper
            if (s == null) {
                shaper = t.createVolumeShaper(config).also { it.apply(VolumeShaper.Operation.PLAY) }
            } else {
                // join = true → start the new curve from the current volume (no jump/click).
                s.replace(config, VolumeShaper.Operation.PLAY, true)
            }
        } catch (e: IllegalStateException) {
            Log.w(TAG, "VolumeShaper failed", e)
        }
    }

    private fun stopInternal() {
        val cutTimerFade = state == State.FADING_OUT && fadeIsTimer && fadeDoneAction != null
        handler.removeCallbacks(renderRunnable)
        handler.removeCallbacks(fadeDoneRunnable)
        fadeDoneAction = null
        fadeIsTimer = false
        if (cutTimerFade) {
            clearTimer()
            main.post { listener?.onTimerFinished() }
        }
        releaseTrack()
        state = State.STOPPED
        _playing.value = false
    }

    private fun clearTimer() {
        core.cancelTimer()
        timerDeadlineFrame = -1L
        publishedDeadline = -1L
    }

    private fun releaseTrack() {
        val t = track ?: return
        track = null
        try {
            t.pause(); t.flush()
        } catch (_: IllegalStateException) { }
        try { shaper?.close() } catch (_: IllegalStateException) { }
        shaper = null
        t.release()
    }

    private fun createTrack(): AudioTrack? = try {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .setSpatializationBehavior(AudioAttributes.SPATIALIZATION_BEHAVIOR_NEVER)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()
        AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_POWER_SAVING)
            .setBufferSizeInBytes(sampleRate * 2 * 4) // 1 s of stereo float
            .build()
            .also { applyBufferSize(it); setTrackVolume(it, duckLevel) }
    } catch (e: Exception) {
        Log.e(TAG, "Unable to create AudioTrack", e)
        null
    }

    private fun setTrackVolume(t: AudioTrack?, v: Float) {
        try { t?.setVolume(v) } catch (_: IllegalStateException) { }
    }

    private fun applyBufferSize(t: AudioTrack) {
        val frames = if (foreground) (sampleRate * FOREGROUND_BUFFER_S).toInt() else t.bufferCapacityInFrames
        t.setBufferSizeInFrames(frames)
    }

    private fun notifyError() = main.post { listener?.onEngineError() }

    private fun msToFrames(ms: Long): Long = ms * sampleRate / 1000L

    private fun linearFade(ms: Long, toZero: Boolean): VolumeShaper.Configuration =
        VolumeShaper.Configuration.Builder()
            .setDuration(ms)
            .setCurve(floatArrayOf(0f, 1f), if (toZero) floatArrayOf(1f, 0f) else floatArrayOf(0f, 1f))
            .setInterpolatorType(VolumeShaper.Configuration.INTERPOLATOR_TYPE_LINEAR)
            .build()

    /** dB-linear (perceptually even) fade 0 dB → -60 dB → silence. */
    private fun dbFadeOut(ms: Long): VolumeShaper.Configuration {
        val n = 16
        val times = FloatArray(n + 1) { it.toFloat() / n }
        val vols = FloatArray(n + 1) { i -> if (i == n) 0f else 10.0.pow(-60.0 * i / n / 20.0).toFloat() }
        return VolumeShaper.Configuration.Builder()
            .setDuration(ms)
            .setCurve(times, vols)
            .setInterpolatorType(VolumeShaper.Configuration.INTERPOLATOR_TYPE_LINEAR)
            .build()
    }

    companion object {
        private const val TAG = "BinauralEngine"
        const val PAUSE_FADE_MS = 300L
        private const val FOREGROUND_BUFFER_S = 0.15
        private const val MIN_CHUNK = 256
        private const val MAX_REBUILDS = 3
        private const val DUCK_VOLUME = 0.25f // −12 dB
        private const val DUCK_STEP_MS = 50L
        private const val DUCK_STEP = (1f - DUCK_VOLUME) / 12f // 12 steps × 50 ms ≈ 600 ms
    }
}
