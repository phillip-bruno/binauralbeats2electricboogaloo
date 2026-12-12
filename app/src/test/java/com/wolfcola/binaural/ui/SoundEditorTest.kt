package com.wolfcola.binaural.ui

import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.SoundState
import com.wolfcola.binaural.ui.main.ABS_MAX_BEAT
import com.wolfcola.binaural.ui.main.ABS_MAX_HZ
import com.wolfcola.binaural.ui.main.ABS_MIN_HZ
import com.wolfcola.binaural.ui.main.LogScale
import com.wolfcola.binaural.ui.main.SoundEditor
import com.wolfcola.binaural.ui.testing.healing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SoundEditorTest {
    private val s = AppSettings()
    private var out: SoundState? = null
    private fun editor(cur: SoundState, settings: AppSettings = s) = SoundEditor(settings, cur) { out = it }
    private val result get() = out!!

    @Test fun carrierMovesBothEarsAndKeepsTheBeat() {
        editor(healing).setCarrier(400.0)
        assertEquals(400.0, result.leftHz, 1e-9)
        assertEquals(407.83, result.rightHz, 1e-9)
        assertNull("an edit makes it a custom sound", result.presetId)
    }

    @Test fun carrierKeepsTheLowerEarOnTheRightWhenRightIsLower() {
        editor(SoundState(leftHz = 210.0, rightHz = 200.0)).setCarrier(300.0)
        assertEquals(300.0, result.rightHz, 1e-9)
        assertEquals(310.0, result.leftHz, 1e-9)
    }

    @Test fun beatChangesTheHigherEarOnly() {
        editor(healing).setBeat(10.0)
        assertEquals(528.0, result.leftHz, 1e-9)
        assertEquals(538.0, result.rightHz, 1e-9)

        editor(SoundState(leftHz = 210.0, rightHz = 200.0)).setBeat(4.0)
        assertEquals(200.0, result.rightHz, 1e-9)
        assertEquals(204.0, result.leftHz, 1e-9)
    }

    @Test fun lockBeatMovesTheOtherEar() {
        val locked = s.copy(lockBeat = true)
        editor(healing, locked).setLeft(600.0)
        assertEquals(607.83, result.rightHz, 1e-9)
        editor(healing, locked).setRight(600.0)
        assertEquals(592.17, result.leftHz, 1e-9)
    }

    @Test fun withoutLockBeatOneEarMovesAlone() {
        editor(healing).setLeft(600.0)
        assertEquals(600.0, result.leftHz, 1e-9)
        assertEquals(healing.rightHz, result.rightHz, 1e-9)
    }

    @Test fun valuesClampToTheSafetyLimits() {
        editor(healing).setLeft(-5.0)
        assertEquals(ABS_MIN_HZ, result.leftHz, 0.0)
        editor(healing).setRight(1e9)
        assertEquals(ABS_MAX_HZ, result.rightHz, 0.0)
        editor(healing).setBeat(500.0)
        assertEquals(ABS_MAX_BEAT, result.beatHz, 1e-9)
        editor(healing).setBeat(-1.0)
        assertEquals(0.0, result.beatHz, 1e-9)
    }

    @Test fun anEditThatEndsOnThePresetValuesKeepsThePreset() {
        editor(healing).setCarrier(528.0)
        assertEquals("healing", result.presetId)
    }

    @Test fun steppedSnapsToTheStep() {
        val e = editor(healing, s.copy(stepHz = 0.1))
        assertEquals(528.1, e.stepped(528.0, +1, 1), 1e-9)
        assertEquals(527.0, e.stepped(528.0, -1, 10), 1e-9)
        assertEquals(528.0, e.stepped(527.96, +1, 0), 1e-9)
    }

    @Test fun linkedGainSetsBothEars() {
        editor(healing, s.copy(linkGain = true)).setLeftGain(10)
        assertEquals(10, result.leftGain); assertEquals(10, result.rightGain)
        editor(healing, s.copy(linkGain = false)).setRightGain(10)
        assertEquals(healing.leftGain, result.leftGain); assertEquals(10, result.rightGain)
    }

    @Test fun logScaleRoundTrips() {
        val scale = LogScale(20.0, 1500.0)
        assertEquals(20.0, scale.toHz(0f), 1e-9)
        assertEquals(1500.0, scale.toHz(1f), 1e-6)
        for (hz in listOf(20.0, 55.96, 528.0, 1500.0)) assertEquals(hz, scale.toHz(scale.toFraction(hz)), hz * 1e-5)
        assertEquals(0f, scale.toFraction(1.0), 0f) // clamps below min
        assertEquals(1f, scale.toFraction(99_999.0), 0f)
    }
}
