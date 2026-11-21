package com.wolfcola.binaural.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Pure-Kotlin stereo sine synthesizer. No Android dependencies so it is fully JVM-testable.
 *
 * - Phase: 64-bit fixed point where one full cycle == 2^64 (natural Long wrap-around), so the
 *   phase never drifts and frequency changes are always phase-continuous.
 * - Waveform: 4096-entry sine table with linear interpolation (~-100 dB error).
 * - Frequency changes: 40 ms one-pole on the phase increment (sliders) or an exact linear ramp
 *   (presets) that finishes by itself.
 * - Gain changes: 20 ms one-pole. All smoothers snap to target to avoid denormals.
 * - Start: raised-cosine fade-in so playback never clicks.
 * - Sleep timer: counted in rendered frames; [render] returns true exactly once when it fires.
 *
 * Not thread-safe: owned by the engine thread. Cross-thread input arrives as immutable
 * [EngineParams] snapshots.
 */
class SynthCore(val sampleRate: Int) {

    private var phaseL = 0L
    private var phaseR = 0L

    // Phase increments in cycles/sample (double) plus their fixed-point equivalents.
    private var incL = 0.0
    private var incR = 0.0
    private var fixedIncL = 0L
    private var fixedIncR = 0L

    private var targetIncL = 0.0
    private var targetIncR = 0.0
    private var rampLeft = 0 // frames left in a linear preset ramp
    private var rampStepL = 0.0
    private var rampStepR = 0.0

    private var gainL = 0f
    private var gainR = 0f
    private var targetGainL = 0f
    private var targetGainR = 0f

    private val kFreq = 1.0 - exp(-1.0 / (FREQ_TAU_S * sampleRate))
    private val kGain = (1.0 - exp(-1.0 / (GAIN_TAU_S * sampleRate))).toFloat()

    private val fadeLen = (FADE_IN_S * sampleRate).toInt()
    private var fadePos = fadeLen

    private var lastParamsSeq = -1L
    private var initialized = false

    /** Frames until the sleep timer fires; < 0 means no timer. */
    var framesUntilTimer: Long = -1L
        private set
    private var timerFired = false

    /** Total frames rendered since creation (monotonic, for diagnostics/tests). */
    var framesRendered: Long = 0L
        private set

    /** Restart the raised-cosine fade-in (call on every start/resume). Phase is never reset. */
    fun startFadeIn() {
        fadePos = 0
    }

    fun setTimer(frames: Long) {
        framesUntilTimer = frames
        timerFired = false
    }

    fun cancelTimer() {
        framesUntilTimer = -1L
        timerFired = false
    }

    /** Apply a new parameter snapshot. Idempotent for identical [EngineParams.seq]. */
    fun applyParams(p: EngineParams) {
        if (p.seq == lastParamsSeq) return
        lastParamsSeq = p.seq
        val tL = p.leftHz / sampleRate
        val tR = p.rightHz / sampleRate
        targetGainL = p.leftGain
        targetGainR = p.rightGain
        if (!initialized) {
            // First params: jump straight there (we are faded in from silence anyway).
            incL = tL; incR = tR
            targetIncL = tL; targetIncR = tR
            fixedIncL = toFixed(incL); fixedIncR = toFixed(incR)
            gainL = targetGainL; gainR = targetGainR
            initialized = true
            return
        }
        val freqChanged = tL != targetIncL || tR != targetIncR
        targetIncL = tL
        targetIncR = tR
        if (p.glide && freqChanged) {
            rampLeft = (GLIDE_S * sampleRate).toInt().coerceAtLeast(1)
            rampStepL = (tL - incL) / rampLeft
            rampStepR = (tR - incR) / rampLeft
        } else if (freqChanged) {
            rampLeft = 0
        }
        // Gain-only snapshots leave an in-progress preset glide untouched.
    }

    /**
     * Render [frames] interleaved stereo frames into [buf].
     * @return true if the sleep timer fired during this chunk (exactly once per timer).
     */
    fun render(buf: FloatArray, frames: Int): Boolean {
        if (gainL == 0f && gainR == 0f && targetGainL == 0f && targetGainR == 0f) {
            // Muted: keep phases advancing (so unmute is continuous) but skip the maths.
            advanceSilently(frames)
            buf.fill(0f, 0, frames * 2)
            return tickTimer(frames)
        }
        var j = 0
        for (n in 0 until frames) {
            smoothFrequencies()
            // Gain one-pole with snap-to-target (no denormals).
            val dL = targetGainL - gainL
            gainL = if (abs(dL) < SNAP_GAIN) targetGainL else gainL + dL * kGain
            val dR = targetGainR - gainR
            gainR = if (abs(dR) < SNAP_GAIN) targetGainR else gainR + dR * kGain

            val env = if (fadePos < fadeLen) {
                val e = 0.5f - 0.5f * cos(PI.toFloat() * fadePos / fadeLen)
                fadePos++
                e
            } else 1f

            buf[j++] = osc(phaseL) * gainL * env
            buf[j++] = osc(phaseR) * gainR * env
            phaseL += fixedIncL
            phaseR += fixedIncR
        }
        framesRendered += frames
        return tickTimer(frames)
    }

    private fun smoothFrequencies() {
        if (rampLeft > 0) {
            incL += rampStepL
            incR += rampStepR
            if (--rampLeft == 0) { incL = targetIncL; incR = targetIncR }
            fixedIncL = toFixed(incL); fixedIncR = toFixed(incR)
        } else if (incL != targetIncL || incR != targetIncR) {
            val dL = targetIncL - incL
            incL = if (abs(dL) < SNAP_INC) targetIncL else incL + dL * kFreq
            val dR = targetIncR - incR
            incR = if (abs(dR) < SNAP_INC) targetIncR else incR + dR * kFreq
            fixedIncL = toFixed(incL); fixedIncR = toFixed(incR)
        }
    }

    private fun advanceSilently(frames: Int) {
        for (n in 0 until frames) {
            smoothFrequencies()
            phaseL += fixedIncL
            phaseR += fixedIncR
        }
        if (fadePos < fadeLen) fadePos = minOf(fadeLen, fadePos + frames)
        framesRendered += frames
    }

    private fun tickTimer(frames: Int): Boolean {
        if (framesUntilTimer < 0 || timerFired) return false
        framesUntilTimer = (framesUntilTimer - frames).coerceAtLeast(0)
        if (framesUntilTimer == 0L) {
            timerFired = true
            return true
        }
        return false
    }

    /** Current left/right phase increment in Hz (for tests/diagnostics). */
    fun currentHz(): Pair<Double, Double> = Pair(incL * sampleRate, incR * sampleRate)

    companion object {
        const val TABLE_BITS = 12
        const val TABLE_SIZE = 1 shl TABLE_BITS
        const val FREQ_TAU_S = 0.040
        const val GAIN_TAU_S = 0.020
        const val GLIDE_S = 1.5
        const val FADE_IN_S = 1.5
        private const val SNAP_GAIN = 1e-6f
        private const val SNAP_INC = 1e-12
        private const val TWO_POW_64 = 18446744073709551616.0
        private const val INV_TWO_POW_32 = 1f / 4294967296f

        private val TABLE = FloatArray(TABLE_SIZE + 1) { sin(2.0 * PI * it / TABLE_SIZE).toFloat() }

        /** cycles/sample (0 ≤ x < 0.5) → 64-bit fixed-point increment. */
        fun toFixed(cyclesPerSample: Double): Long = (cyclesPerSample * TWO_POW_64).toLong()

        fun osc(phase: Long): Float {
            val i = (phase ushr (64 - TABLE_BITS)).toInt()
            val frac = ((phase ushr (64 - TABLE_BITS - 32)) and 0xFFFFFFFFL).toFloat() * INV_TWO_POW_32
            val a = TABLE[i]
            return a + (TABLE[i + 1] - a) * frac
        }
    }
}
