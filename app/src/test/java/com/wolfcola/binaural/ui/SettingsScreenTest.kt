package com.wolfcola.binaural.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.FreqMode
import com.wolfcola.binaural.data.LAUNCH_LAST_USED
import com.wolfcola.binaural.data.OtherAudio
import com.wolfcola.binaural.ui.settings.SettingsScreen
import com.wolfcola.binaural.ui.testing.TestTheme
import com.wolfcola.binaural.ui.testing.selectable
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

    /** Settings is a LazyColumn: scroll the node into composition first. */
    private fun node(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        compose.onNode(hasScrollAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performScrollToNode(matcher)
        return compose.onNode(matcher)
    }

    private fun switch(title: String) = node(hasText(title) and isToggleable())

    @Test fun frequencyMode() {
        show()
        compose.onNode(selectable("Carrier + Beat")).assertIsSelected()
        compose.onNode(selectable("Left / Right")).performClick()
        assertEquals(FreqMode.INDEPENDENT, s.mode)
    }

    @Test fun stepAndDecimals() {
        show()
        compose.onNode(selectable("0.10 Hz")).assertIsSelected()
        compose.onNode(selectable("10 Hz")).performClick()
        compose.onNode(selectable("3")).performClick()
        assertEquals(10.0, s.stepHz, 0.0)
        assertEquals(3, s.decimals)
    }

    @Test fun sliderRangesAreShown() {
        show()
        compose.onNodeWithText("Frequency slider range: 20 – 1500 Hz").assertExists()
        compose.onNodeWithText("Beat slider range: 0.5 – 40 Hz").assertExists()
    }

    @Test fun switchesToggleTheirSetting() {
        show()
        val checks = listOf<Pair<String, (AppSettings) -> Boolean>>(
            "Keep beat when one ear changes" to { it.lockBeat },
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
        switch("Dynamic color").performClick()
        assertFalse(s.dynamicColor)
        node(hasContentDescription("Amber accent")).performClick()
        assertEquals(AccentChoices.first { it.first == "Amber" }.second, s.accentArgb)
        node(hasContentDescription("Amber accent")).assertIsSelected()
    }

    @Test fun otherAudioModeExplainsItself() {
        show()
        node(hasText("The beats continue at the same volume. They stop during calls."))
        node(selectable("Lower")).performClick()
        assertEquals(OtherAudio.LOWER, s.otherAudioMode)
        node(hasText("The beats become quieter while other audio plays. They stop during calls.")).assertExists()
        node(selectable("Pause")).performClick()
        assertEquals(OtherAudio.PAUSE, s.otherAudioMode)
        node(hasText("The beats stop when another app plays audio.")).assertExists()
    }

    /** The read-only dropdown field that shows the launch choice. */
    private val isLaunchField = SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)

    @Test fun launchWith() {
        show()
        node(hasText("Healing") and isLaunchField).assertExists()
        compose.onAllNodesWithText("Peak Focus").assertCountEquals(0)
        node(hasText("Healing") and isLaunchField).performClick()
        compose.onNodeWithText("Last used sound").performClick()
        assertEquals(LAUNCH_LAST_USED, s.launchPresetId)
        node(hasText("Last used sound") and isLaunchField).performClick()
        compose.onNodeWithText("Peak Focus").performScrollTo().performClick()
        assertEquals("gamma", s.launchPresetId)
        node(hasText("Peak Focus") and isLaunchField).assertExists()
    }

    @Test fun aboutShowsTheVersion() {
        show()
        node(hasText("Binaural Meditation 9.9.9", substring = true)).assertExists()
    }

    @Test fun back() {
        show()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, back)
    }
}
