package com.wolfcola.binaural.ui.snapshots

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.FreqMode
import com.wolfcola.binaural.data.OtherAudio
import com.wolfcola.binaural.ui.settings.SettingsScreen
import com.wolfcola.binaural.ui.testing.baseSettings
import com.wolfcola.binaural.ui.testing.userPreset
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SnapshotTest.PHONE)
class SettingsSnapshots : SnapshotTest() {

    private fun settings(s: AppSettings) = show(s) { SettingsScreen(s = s, versionName = "1.0.0", onUpdate = {}, onBack = {}) }

    /** Opens the sheet of the row [title] on a phone screen. */
    private fun sheet(title: String, s: AppSettings = baseSettings) {
        settings(s)
        compose.mainClock.autoAdvance = true // the scroll needs the clock; Settings has no endless animation
        compose.onNode(hasText(title) and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle() // composes the sheet window before its slide-in starts
        settle()
        capture()
    }

    /** The whole page in one tall image, with the Accent row (wallpaper colors off). */
    @Config(qualifiers = "w360dp-h1300dp-xhdpi")
    @Test fun fullList() {
        settings(baseSettings.copy(launchPresetId = "deep_sleep"))
        capture()
    }

    /** Left / Right mode adds "Keep beat"; pure black off gives the cards a tint; the preset name is too long. */
    @Config(qualifiers = "w360dp-h1300dp-xhdpi")
    @Test fun leftRightMode() {
        val rain = userPreset(name = "Rain on the tent at night")
        settings(
            baseSettings.copy(
                freqMode = FreqMode.INDEPENDENT.name, pureBlack = false, userPresets = listOf(rain), launchPresetId = rain.id,
            ),
        )
        capture()
    }

    @Config(qualifiers = "w360dp-h2000dp-xhdpi", fontScale = 2.0f)
    @Test fun fontScale200() {
        settings(baseSettings.copy(freqMode = FreqMode.INDEPENDENT.name))
        capture()
    }

    /** A common larger font: the selected "Carrier + Beat" label only just fits on one line. */
    @Config(qualifiers = PHONE, fontScale = 1.3f)
    @Test fun fontScale130() {
        settings(baseSettings)
        capture()
    }

    @Test fun launchSheet() = sheet("Launch with")

    @Test fun otherAudioSheet() = sheet("When other audio plays", baseSettings.copy(otherAudio = OtherAudio.LOWER.name))

    @Test fun sliderRangesSheet() = sheet("Slider ranges")

    @Test fun aboutSheet() = sheet("About and safety")
}
