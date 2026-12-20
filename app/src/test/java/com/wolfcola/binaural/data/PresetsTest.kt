package com.wolfcola.binaural.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetsTest {
    private val defaults = AppSettings()

    @Test fun idsAreUnique() {
        val ids = Presets.builtIn.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun healingIsTheDefault() {
        val h = Presets.byId("healing")!!
        assertEquals(528.0, h.leftHz, 0.0)
        assertEquals(535.83, h.rightHz, 1e-9)
        assertEquals(h, Presets.default)
        assertEquals(SoundState.from(h), defaults.launchSound())
    }

    @Test fun allPresetsFitDefaultSliderRanges() {
        for (p in Presets.builtIn) {
            assertTrue(p.id, p.leftHz in defaults.freqMin..defaults.freqMax)
            assertTrue(p.id, p.rightHz in defaults.freqMin..defaults.freqMax)
            assertTrue(p.id, kotlin.math.abs(p.beatHz) in defaults.beatMin..defaults.beatMax)
            assertEquals(p.beatHz, p.rightHz - p.leftHz, 1e-9)
            PresetCategory.valueOf(p.category)
        }
    }

    @Test fun superDeepSleepMatchesMockup() {
        val p = Presets.byId("super_deep_sleep")!!
        assertEquals(55.96, p.leftHz, 1e-9)
        assertEquals(54.33, p.rightHz, 1e-9)
        assertEquals(Band.DELTA, p.band)
        val s = SoundState.from(p)
        assertEquals(50, s.leftGain)
        assertEquals(50, s.rightGain)
    }

    @Test fun bandClassification() {
        assertEquals(Band.DELTA, Band.of(2.0))
        assertEquals(Band.THETA, Band.of(7.83))
        assertEquals(Band.ALPHA, Band.of(10.0))
        assertEquals(Band.BETA, Band.of(14.0))
        assertEquals(Band.GAMMA, Band.of(40.0))
    }

    @Test fun launchLastUsedFallsBackToDefault() {
        val s = AppSettings(launchPresetId = LAUNCH_LAST_USED)
        assertEquals(SoundState.from(Presets.default), s.launchSound())
        val last = SoundState(100.0, 104.0, 10, 20)
        assertEquals(last, s.copy(lastSound = last).launchSound())
    }

    @Test fun builtInLaunchPresetKeepsLastGains() {
        val last = SoundState(100.0, 104.0, 15, 25)
        val s = AppSettings(launchPresetId = "super_deep_sleep", lastSound = last).launchSound()
        val p = Presets.byId("super_deep_sleep")!!
        assertEquals(SoundState.from(p).copy(leftGain = 15, rightGain = 25), s)
        // No saved sound yet (first launch): the preset's own gain.
        assertEquals(SoundState.from(p), AppSettings(launchPresetId = "super_deep_sleep").launchSound())
    }

    @Test fun userLaunchPresetRestoresItsSavedGains() {
        val mine = Preset("user_1", "Mine", 200.0, 4.0, leftGain = 60, rightGain = 70)
        val s = AppSettings(launchPresetId = "user_1", userPresets = listOf(mine), lastSound = SoundState(100.0, 104.0, 15, 25))
        assertEquals(SoundState.from(mine), s.launchSound())
    }

    @Test fun unknownLaunchPresetFallsBackToHealing() {
        assertEquals("healing", AppSettings(launchPresetId = "deleted").launchSound().presetId)
    }
}
