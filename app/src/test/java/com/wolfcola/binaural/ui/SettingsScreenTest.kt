package com.wolfcola.binaural.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.FreqMode
import com.wolfcola.binaural.data.LAUNCH_LAST_USED
import com.wolfcola.binaural.data.OtherAudio
import com.wolfcola.binaural.ui.settings.SettingsScreen
import com.wolfcola.binaural.ui.testing.TestTheme
import com.wolfcola.binaural.ui.testing.selectable
import com.wolfcola.binaural.ui.testing.userPreset
import com.wolfcola.binaural.ui.theme.AccentChoices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h900dp")
class SettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    private var s by mutableStateOf(AppSettings(disclaimerAccepted = true))
    private var back = 0

    private fun show() = compose.setContent {
        TestTheme(s) { SettingsScreen(s = s, versionName = "9.9.9", onUpdate = { s = it(s) }, onBack = { back++ }) }
    }

    /** The page and the sheets scroll: bring the node on screen first. */
    private fun node(matcher: SemanticsMatcher): SemanticsNodeInteraction = compose.onNode(matcher).performScrollTo()

    private fun switch(title: String) = node(hasText(title) and isToggleable())

    /** A row that opens a sheet. Its semantics merge the title and the value. */
    private fun row(title: String) = node(hasText(title) and hasClickAction() and !isToggleable() and !isSelectable())

    private fun assertNoSheet() = compose.onAllNodes(isDialog()).assertCountEquals(0)

    /** Opens the sheet of [title], checks the selected choice, and taps another one. */
    private fun choose(title: String, from: String, to: String) {
        row(title).assert(hasText(from)).performClick()
        node(selectable(from)).assertIsSelected()
        node(selectable(to)).performClick()
        assertNoSheet()
        row(title).assert(hasText(to))
    }

    @Test fun frequencyMode() {
        show()
        compose.onNode(selectable("Carrier + Beat")).assertIsSelected()
        compose.onNode(selectable("Left / Right")).performClick()
        assertEquals(FreqMode.INDEPENDENT, s.mode)
    }

    @Test fun stepAndDecimals() {
        show()
        choose("− / + step", from = "0.1 Hz", to = "10 Hz")
        assertEquals(10.0, s.stepHz, 0.0)
        choose("Decimal places", from = "2", to = "3")
        assertEquals(3, s.decimals)
    }

    @Test fun sliderRangesAreShown() {
        show()
        row("Slider ranges").assert(hasText("20 – 1500 Hz · beat 0.5 – 40 Hz")).performClick()
        node(hasText("Frequency: 20 – 1500 Hz")).assertExists()
        node(hasText("Beat: 0.5 – 40 Hz")).assertExists()
    }

    @Test fun keepBeatShowsOnlyInLeftRightMode() {
        show()
        compose.onAllNodesWithText("Keep beat when one ear changes").assertCountEquals(0)
        compose.onNode(selectable("Left / Right")).performClick()
        switch("Keep beat when one ear changes").assertIsOff().performClick()
        assertTrue(s.lockBeat)
        compose.onNode(selectable("Carrier + Beat")).performScrollTo().performClick()
        compose.onAllNodesWithText("Keep beat when one ear changes").assertCountEquals(0)
        assertTrue("The hidden setting keeps its value", s.lockBeat)
    }

    @Test fun switchesToggleTheirSetting() {
        show()
        val checks = listOf<Pair<String, (AppSettings) -> Boolean>>(
            "Link left and right gain" to { it.linkGain },
            "Haptic feedback" to { it.haptics },
            "Pure black (AMOLED)" to { it.pureBlack },
            "Wave visualizer" to { it.showVisualizer },
            "Large readouts" to { it.largeReadout },
        )
        for ((title, get) in checks) {
            val before = get(s)
            switch(title).apply { if (before) assertIsOn() else assertIsOff() }.performClick()
            assertEquals(title, !before, get(s))
            switch(title).apply { if (before) assertIsOff() else assertIsOn() }
        }
    }

    @Test fun accentRowOnlyWithoutDynamicColor() {
        show()
        assertTrue(s.dynamicColor)
        compose.onAllNodesWithText("Accent").assertCountEquals(0)
        switch("Wallpaper colors").performClick()
        assertFalse(s.dynamicColor)
        node(hasContentDescription("Amber accent")).performClick()
        assertEquals(AccentChoices.first { it.first == "Amber" }.second, s.accentArgb)
        node(hasContentDescription("Amber accent")).assertIsSelected()
    }

    @Test fun otherAudioModeExplainsItself() {
        show()
        row("When other audio plays").performClick()
        node(selectable("Keep")).assert(hasText("The beats continue at the same volume. They stop during calls."))
        node(selectable("Lower")).assert(hasText("The beats become quieter while other audio plays. They stop during calls."))
        node(selectable("Pause")).assert(hasText("The beats stop when another app plays audio."))
        node(selectable("Lower")).performClick()
        assertEquals(OtherAudio.LOWER, s.otherAudioMode)
        choose("When other audio plays", from = "Lower", to = "Pause")
        assertEquals(OtherAudio.PAUSE, s.otherAudioMode)
    }

    @Test fun launchWith() {
        show()
        choose("Launch with", from = "Healing", to = "Last used sound")
        assertEquals(LAUNCH_LAST_USED, s.launchPresetId)
        choose("Launch with", from = "Last used sound", to = "Peak Focus")
        assertEquals("gamma", s.launchPresetId)
    }

    @Test fun launchWithUserPreset() {
        s = s.copy(userPresets = listOf(userPreset(id = "user_rain", name = "Rain")))
        show()
        choose("Launch with", from = "Healing", to = "Rain")
        assertEquals("user_rain", s.launchPresetId)
    }

    @Test fun deletedLaunchPresetShowsTheDefault() {
        s = s.copy(launchPresetId = "user_deleted")
        show()
        row("Launch with").assert(hasText("Healing")).performClick()
        node(selectable("Healing")).assertIsSelected()
    }

    @Test fun aboutShowsTheVersionAndTheSafetyText() {
        show()
        row("About and safety").assert(hasText("Version 9.9.9")).performClick()
        node(hasText("Binaural Meditation 9.9.9", substring = true))
            .assert(hasText("This app is not a medical device.", substring = true))
    }

    @Test fun back() {
        show()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, back)
    }
}
