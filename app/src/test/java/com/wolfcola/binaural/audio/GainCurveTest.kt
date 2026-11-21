package com.wolfcola.binaural.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.log10

class GainCurveTest {
    @Test fun zeroIsMute() = assertEquals(0f, GainCurve.toLinear(0), 0f)

    @Test fun hundredIsMinus3dB() =
        assertEquals(-3.0, 20 * log10(GainCurve.toLinear(100).toDouble()), 1e-4)

    @Test fun oneIsMinus60dB() =
        assertEquals(-60.0, 20 * log10(GainCurve.toLinear(1).toDouble()), 1e-4)

    @Test fun monotonicAndClamped() {
        for (g in 1..100) assertTrue(GainCurve.toLinear(g) > GainCurve.toLinear(g - 1))
        assertEquals(GainCurve.toLinear(100), GainCurve.toLinear(500), 0f)
        assertEquals(0f, GainCurve.toLinear(-5), 0f)
    }
}
