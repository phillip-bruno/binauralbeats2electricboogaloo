package com.wolfcola.binaural.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.wolfcola.binaural.R
import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.FreqMode
import com.wolfcola.binaural.data.SoundState
import com.wolfcola.binaural.ui.main.EditTarget
import com.wolfcola.binaural.ui.main.MainScreen
import com.wolfcola.binaural.ui.main.StepperPill
import com.wolfcola.binaural.ui.testing.Recorder
import com.wolfcola.binaural.ui.testing.TestTheme
import com.wolfcola.binaural.ui.testing.baseSettings
import com.wolfcola.binaural.ui.testing.hasClickLabel
import com.wolfcola.binaural.ui.testing.hasStateDescription
import com.wolfcola.binaural.ui.testing.healing
import com.wolfcola.binaural.ui.testing.noHaptics
import com.wolfcola.binaural.ui.testing.superDeep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1000dp")
class MainScreenTest {
    @get:Rule val compose = createComposeRule()

    private val sounds = Recorder<SoundState>()
    private val edits = Recorder<EditTarget>()
    private var toggles = 0
    private var presets = 0
    private var timer = 0
    private var settingsOpened = 0

    /**
     * [audible] is false by default: the wave visualizer animates forever while audible, which
     * would keep the test clock busy.
     */
    private fun show(
        settings: AppSettings = baseSettings,
        sound: SoundState = healing,
        playing: Boolean = false,
        timerMs: Long? = null,
        headphones: Boolean = true,
    ) = compose.setContent {
        TestTheme(settings) {
            MainScreen(
                settings = settings, sound = sound, playing = playing, audible = false, timerRemainingMs = timerMs,
                headphones = headphones, onSound = sounds::invoke, onEdit = edits::invoke,
                onPlayToggle = { toggles++ }, onPresets = { presets++ }, onTimer = { timer++ }, onSettings = { settingsOpened++ },
            )
        }
    }

    @Test fun carrierBeatModeShowsCarrierAndBeatCards() {
        show()
        compose.onNodeWithContentDescription("Increase Carrier").assertExists()
        compose.onNodeWithContentDescription("Increase Beat").assertExists()
        compose.onAllNodesWithContentDescription("Increase Left Wave").assertCountEquals(0)
        compose.onNodeWithText("Left 528.00 Hz · Right 535.83 Hz").assertExists()
    }

    @Test fun independentModeShowsLeftAndRightCards() {
        show(baseSettings.copy(freqMode = FreqMode.INDEPENDENT.name), superDeep)
        compose.onNodeWithContentDescription("Increase Left Wave").assertExists()
        compose.onNodeWithContentDescription("Increase Right Wave").assertExists()
        compose.onAllNodesWithContentDescription("Increase Carrier").assertCountEquals(0)
    }

    @Test fun headerShowsPresetAndBandAndOpensPresets() {
        show()
        compose.onNodeWithText("Healing").assertExists()
        compose.onNodeWithText("Beat 7.83 Hz · Theta").assertExists()
        compose.onNode(hasClickLabel("Choose a preset")).performClick()
        assertEquals(1, presets)
    }

    @Test fun customSoundHeader() {
        show(sound = healing.copy(presetId = null))
        compose.onNodeWithText("Custom").assertExists()
        compose.onNodeWithText("Your own frequencies. Tap here to choose a preset.").assertExists()
    }

    @Test fun playButtonLabelFollowsStateAndToggles() {
        show(playing = false)
        compose.onNodeWithContentDescription("Play").performClick()
        assertEquals(1, toggles)
    }

    @Test fun pauseLabelWhilePlaying() {
        show(playing = true)
        compose.onNodeWithContentDescription("Pause").assertExists()
        compose.onAllNodesWithContentDescription("Play").assertCountEquals(0)
    }

    @Test fun toolbarButtonsCallBack() {
        show()
        compose.onNodeWithText("Presets").performClick()
        compose.onNodeWithContentDescription("Sleep timer").performClick()
        compose.onNodeWithContentDescription("Settings").performClick()
        assertEquals(listOf(1, 1, 1), listOf(presets, timer, settingsOpened))
    }

    @Test fun runningTimerShowsTheClockInTheToolbar() {
        show(timerMs = 42 * 60_000L + 10_000L)
        compose.onNodeWithText("42:10").performClick()
        assertEquals(1, timer)
        compose.onAllNodesWithContentDescription("Sleep timer").assertCountEquals(0)
    }

    @Test fun headphonesHintOnlyWithoutHeadphones() {
        show(headphones = true)
        compose.onAllNodesWithText("Binaural beats need headphones").assertCountEquals(0)
    }

    @Test fun headphonesHintShowsWithoutHeadphones() {
        show(headphones = false)
        compose.onNodeWithText("Binaural beats need headphones").assertExists()
    }

    @Test fun stepperTapStepsTheCarrierAndMakesItCustom() {
        show(baseSettings.copy(stepHz = 0.1))
        compose.onNodeWithContentDescription("Increase Carrier").performClick()
        assertEquals(528.1, sounds.last.leftHz, 1e-9)
        assertEquals(535.93, sounds.last.rightHz, 1e-9)
        assertNull(sounds.last.presetId)
        compose.onNodeWithContentDescription("Decrease Beat").performClick()
        assertEquals(7.7, sounds.last.beatHz, 1e-9) // 7.83 - 0.1, snapped to the 0.1 grid
    }

    @Test fun tappingTheReadoutOpensTheEditor() {
        show()
        compose.onNode(hasClickLabel("Edit Carrier")).performClick()
        compose.onNode(hasClickLabel("Edit Beat")).performClick()
        assertEquals(listOf(EditTarget.CARRIER, EditTarget.BEAT), edits.calls)
    }

    @Test fun frequencySliderIsLogMappedToTheSettingsRange() {
        show(baseSettings.copy(freqMin = 20.0, freqMax = 1500.0))
        val slider = compose.onNode(hasContentDescription("Carrier frequency"))
        slider.assert(hasStateDescription("528.00 hertz"))
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        assertEquals(20.0, sounds.last.carrierHz, 1e-6)
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        assertEquals(1500.0, sounds.last.carrierHz, 1e-6)
    }

    @Test fun linkedGainHasOneSliderThatSetsBothEars() {
        show(baseSettings.copy(linkGain = true))
        compose.onAllNodesWithContentDescription("Left: gain").assertCountEquals(0)
        val gain = compose.onNode(hasContentDescription("Gain: gain"))
        gain.assert(hasStateDescription("40 percent"))
        gain.performSemanticsAction(SemanticsActions.SetProgress) { it(55f) }
        assertEquals(55, sounds.last.leftGain)
        assertEquals(55, sounds.last.rightGain)
    }

    @Test fun unlinkedGainHasTwoSliders() {
        show(baseSettings.copy(linkGain = false))
        compose.onNode(hasContentDescription("Right: gain")).performSemanticsAction(SemanticsActions.SetProgress) { it(10f) }
        assertEquals(healing.leftGain, sounds.last.leftGain)
        assertEquals(10, sounds.last.rightGain)
    }

    @Test fun mutedGainIsAnnounced() {
        show(sound = healing.copy(leftGain = 0, rightGain = 0))
        compose.onNode(hasContentDescription("Gain: gain")).assert(hasStateDescription("muted"))
    }

    @Test fun holdingTheStepperAccelerates() {
        val mults = Recorder<Int>()
        compose.setContent { TestTheme { StepperPill(R.drawable.ic_add, "More", mults::invoke, noHaptics) } }
        compose.mainClock.autoAdvance = false
        val pill = compose.onNodeWithContentDescription("More")
        pill.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(900)
        assertEquals("×1 for the first second", setOf(1), mults.calls.toSet())
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(10, mults.last)
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(100, mults.last)
        val beforeUp = mults.calls.size
        pill.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(500)
        assertEquals("releasing after a repeat adds no extra step", beforeUp, mults.calls.size)
    }

    @Test fun stateHoistingRoundTrip() {
        // The screen shows whatever sound it is given: step twice through real state.
        var sound by mutableStateOf(healing)
        compose.setContent {
            TestTheme {
                MainScreen(
                    baseSettings.copy(stepHz = 1.0), sound, false, false, null, true,
                    { sound = it }, {}, {}, {}, {}, {},
                )
            }
        }
        repeat(2) { compose.onNodeWithContentDescription("Increase Carrier").performClick() }
        compose.onNodeWithText("530.00 Hz").assertExists()
    }
}
