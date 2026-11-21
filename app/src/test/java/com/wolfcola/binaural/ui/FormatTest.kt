package com.wolfcola.binaural.ui

import com.wolfcola.binaural.playback.SleepTimer
import com.wolfcola.binaural.ui.format.formatHz
import com.wolfcola.binaural.ui.format.parseHz
import com.wolfcola.binaural.ui.format.snap
import com.wolfcola.binaural.ui.main.LogScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormatTest {
    @Test fun formatsWithDotAlways() {
        assertEquals("55.96", formatHz(55.96, 2))
        assertEquals("528", formatHz(528.0, 0))
        assertEquals("7.830", formatHz(7.83, 3))
    }

    @Test fun parsesCommaAndDot() {
        assertEquals(55.96, parseHz("55,96")!!, 0.0)
        assertEquals(55.96, parseHz(" 55.96 ")!!, 0.0)
        assertNull(parseHz("abc"))
        assertNull(parseHz("NaN"))
    }

    @Test fun snapsToStep() {
        assertEquals(0.3, snap(0.1 + 0.2, 0.1), 1e-12)
        assertEquals(530.0, snap(528.4, 10.0), 0.0)
    }

    @Test fun logScaleRoundTrips() {
        val s = LogScale(20.0, 1500.0)
        for (hz in listOf(20.0, 55.96, 528.0, 1500.0)) assertEquals(hz, s.toHz(s.toFraction(hz)), hz * 1e-6) // slider fraction is a Float
        assertEquals(0f, s.toFraction(5.0), 0f)
        assertEquals(1f, s.toFraction(5000.0), 0f)
    }

    @Test fun clockFormat() {
        assertEquals("30:00", SleepTimer.formatClock(30 * 60_000L))
        assertEquals("1:30:00", SleepTimer.formatClock(90 * 60_000L))
        assertEquals("0:01", SleepTimer.formatClock(1))
    }
}
