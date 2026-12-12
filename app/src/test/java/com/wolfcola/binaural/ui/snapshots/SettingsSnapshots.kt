package com.wolfcola.binaural.ui.snapshots

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import com.wolfcola.binaural.data.AppSettings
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

    /** The whole list in one tall image, with the Accent row (dynamic color off) and a user preset. */
    @Config(qualifiers = "w360dp-h2900dp-xhdpi")
    @Test fun fullList() {
        settings(baseSettings.copy(userPresets = listOf(userPreset(name = "Rain")), launchPresetId = "deep_sleep"))
        capture()
    }

    private fun playbackSection(mode: OtherAudio) {
        settings(baseSettings.copy(otherAudio = mode.name))
        // The lazy list only composes the target while the clock runs; Settings has no endless animation.
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performScrollToNode(hasText("Launch with"))
        settle()
        capture()
    }

    @Test fun otherAudioKeep() = playbackSection(OtherAudio.KEEP)

    @Test fun otherAudioLower() = playbackSection(OtherAudio.LOWER)

    @Test fun otherAudioPause() = playbackSection(OtherAudio.PAUSE)
}
