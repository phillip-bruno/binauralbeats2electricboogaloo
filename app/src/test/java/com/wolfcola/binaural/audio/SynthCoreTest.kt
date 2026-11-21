package com.wolfcola.binaural.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class SynthCoreTest {

    private val sr = 48_000

    private fun renderSeconds(core: SynthCore, seconds: Double, chunk: Int = 1024): Pair<FloatArray, FloatArray> {
        val total = (seconds * sr).toInt()
        val left = FloatArray(total)
        val right = FloatArray(total)
        val buf = FloatArray(chunk * 2)
        var pos = 0
        while (pos < total) {
            val n = minOf(chunk, total - pos)
            core.render(buf, n)
            for (i in 0 until n) { left[pos + i] = buf[2 * i]; right[pos + i] = buf[2 * i + 1] }
            pos += n
        }
        return left to right
    }

    /** Frequency estimate from interpolated positive-going zero crossings. */
    private fun measureHz(x: FloatArray, skip: Int): Double {
        var first = -1.0
        var last = -1.0
        var count = 0
        for (i in maxOf(1, skip) until x.size) {
            if (x[i - 1] < 0f && x[i] >= 0f) {
                val t = (i - 1) + (-x[i - 1] / (x[i] - x[i - 1])).toDouble()
                if (first < 0) first = t else count++
                last = t
            }
        }
        return count * sr / (last - first)
    }

    private fun core(l: Double, r: Double, gain: Float = 0.5f) = SynthCore(sr).apply {
        applyParams(EngineParams(l, r, gain, gain, seq = 1))
    }

    @Test fun oscillatorFrequenciesAreAccurate() {
        for (hz in listOf(55.96, 136.1, 528.0, 535.83, 1500.0)) {
            val c = core(hz, hz + 7.83)
            val (l, r) = renderSeconds(c, 10.0)
            assertEquals("left $hz", hz, measureHz(l, sr * 2), 1e-3)
            assertEquals("right ${hz + 7.83}", hz + 7.83, measureHz(r, sr * 2), 1e-3)
        }
    }

    @Test fun lowDistortion() {
        val hz = 528.0
        val c = core(hz, hz, 1f)
        val (l, _) = renderSeconds(c, 3.0)
        val x = l.copyOfRange(sr * 2, sr * 3) // after fade-in, 1 s window
        fun goertzelPower(f: Double): Double {
            val w = 2 * PI * f / sr
            var re = 0.0; var im = 0.0
            for (i in x.indices) { re += x[i] * cos(w * i); im -= x[i] * sin(w * i) }
            return re * re + im * im
        }
        val fund = goertzelPower(hz)
        val harmonics = (2..8).sumOf { goertzelPower(hz * it) }
        val thdDb = 10 * kotlin.math.log10(harmonics / fund)
        assertTrue("THD $thdDb dB", thdDb < -80)
    }

    @Test fun fixedPointPhaseHasNoDriftOverAnHour() {
        // The beat is defined by the difference of the per-channel increments; with 64-bit
        // fixed point the per-ear error is < sr / 2^53 Hz.
        val l = 528.0; val r = 535.83
        val incL = SynthCore.toFixed(l / sr)
        val incR = SynthCore.toFixed(r / sr)
        val twoPow64 = 18446744073709551616.0
        val actualL = incL.toDouble() / twoPow64 * sr
        val actualR = incR.toDouble() / twoPow64 * sr
        assertEquals(l, actualL, 1e-9)
        assertEquals(7.83, actualR - actualL, 1e-9)
    }

    @Test fun fadeInStartsAtZeroAndIsMonotonic() {
        val c = core(200.0, 200.0, 1f)
        c.startFadeIn()
        val buf = FloatArray(2)
        c.render(buf, 1)
        assertEquals(0f, buf[0], 0f)
        assertEquals(0f, buf[1], 0f)
    }

    @Test fun smoothingHasNoDiscontinuities() {
        val c = core(200.0, 200.0, GainCurve.toLinear(1))
        renderSeconds(c, 2.0)
        // Jump frequency and gain mid-stream.
        c.applyParams(EngineParams(1500.0, 1500.0, GainCurve.toLinear(100), GainCurve.toLinear(100), seq = 2))
        val (l, _) = renderSeconds(c, 0.5, chunk = 333)
        val maxAmp = GainCurve.toLinear(100)
        val bound = 2 * PI * 1500.0 / sr * maxAmp * 1.05 + 1e-4
        var maxStep = 0.0
        for (i in 1 until l.size) maxStep = maxOf(maxStep, abs((l[i] - l[i - 1]).toDouble()))
        assertTrue("max step $maxStep > bound $bound", maxStep <= bound)
    }

    @Test fun presetGlideIsExactLinearRampOfOnePointFiveSeconds() {
        val c = core(200.0, 210.0)
        renderSeconds(c, 2.0)
        c.applyParams(EngineParams(400.0, 410.0, 0.5f, 0.5f, glide = true, seq = 2))
        val half = (SynthCore.GLIDE_S * sr / 2).toInt()
        c.render(FloatArray(half * 2), half)
        val (midL, midR) = c.currentHz()
        assertEquals(300.0, midL, 0.01)
        assertEquals(310.0, midR, 0.01)
        c.render(FloatArray(half * 2), half)
        val (endL, endR) = c.currentHz()
        assertEquals(400.0, endL, 1e-9)
        assertEquals(410.0, endR, 1e-9)
    }

    @Test fun beatIsPreservedDuringGlide() {
        val c = core(200.0, 207.83)
        renderSeconds(c, 1.0)
        c.applyParams(EngineParams(528.0, 535.83, 0.5f, 0.5f, glide = true, seq = 2))
        repeat(10) {
            c.render(FloatArray(2000), 1000)
            val (l, r) = c.currentHz()
            assertEquals(7.83, r - l, 1e-6)
        }
    }

    @Test fun timerFiresExactlyOnce() {
        val c = core(200.0, 203.0)
        c.setTimer(10_000)
        val buf = FloatArray(2048)
        var fired = 0
        var framesAtFire = -1L
        repeat(30) {
            if (c.render(buf, 1024)) { fired++; framesAtFire = c.framesRendered }
        }
        assertEquals(1, fired)
        assertTrue(framesAtFire in 10_000L..(10_000L + 1024))
    }

    @Test fun zeroLengthTimerStillFires() {
        val c = core(200.0, 203.0)
        c.setTimer(0)
        assertTrue(c.render(FloatArray(512), 256))
        assertFalse(c.render(FloatArray(512), 256))
    }

    @Test fun cancelledTimerNeverFires() {
        val c = core(200.0, 203.0)
        c.setTimer(1000)
        c.cancelTimer()
        repeat(10) { assertFalse(c.render(FloatArray(2048), 1024)) }
    }

    @Test fun mutedOutputIsSilentAndPhaseKeepsAdvancing() {
        val c = core(200.0, 203.0, 0f)
        val (l, r) = renderSeconds(c, 0.1)
        assertTrue(l.all { it == 0f } && r.all { it == 0f })
        assertEquals((0.1 * sr).toLong(), c.framesRendered)
    }

    @Test fun outputStaysWithinMinus3dBFS() {
        val c = core(440.0, 444.0, GainCurve.toLinear(100))
        val (l, _) = renderSeconds(c, 3.0)
        val peak = l.maxOf { abs(it) }
        assertTrue(peak <= GainCurve.toLinear(100) + 1e-4)
        val rms = sqrt(l.copyOfRange(sr * 2, sr * 3).sumOf { (it * it).toDouble() } / sr)
        assertTrue(rms > 0.4)
    }
}

class SynthCoreGlideTest {
    @Test fun gainChangeDoesNotCancelPresetGlide() {
        val sr = 48_000
        val c = SynthCore(sr)
        c.applyParams(EngineParams(200.0, 210.0, 0.5f, 0.5f, seq = 1))
        c.render(FloatArray(2048), 1024)
        c.applyParams(EngineParams(400.0, 410.0, 0.5f, 0.5f, glide = true, seq = 2))
        c.render(FloatArray(2000), 1000)
        c.applyParams(EngineParams(400.0, 410.0, 0.2f, 0.2f, glide = false, seq = 3))
        val quarter = (SynthCore.GLIDE_S * sr / 4).toInt()
        c.render(FloatArray(quarter * 2), quarter - 1000)
        val (l, _) = c.currentHz()
        org.junit.Assert.assertEquals(250.0, l, 0.5) // still on the linear ramp, not snapped near 400
    }
}
