package com.wolfcola.binaural.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.DEFAULT_PRESET_ID
import com.wolfcola.binaural.data.FreqMode
import com.wolfcola.binaural.data.SoundState
import com.wolfcola.binaural.ui.testing.TestTheme
import com.wolfcola.binaural.ui.testing.baseSettings
import com.wolfcola.binaural.ui.testing.hasClickLabel
import com.wolfcola.binaural.ui.testing.healing
import com.wolfcola.binaural.ui.testing.selectable
import com.wolfcola.binaural.ui.testing.userPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Stands in for the AppContainer: holds settings and sound as state and records every request. */
class FakeApp(settings: AppSettings, sound: SoundState) : AppActions {
    var settings by mutableStateOf(settings)
    var sound by mutableStateOf(sound)
    var playback by mutableStateOf(PlaybackUi(requested = false, audible = false, timerRemainingMs = null, headphones = true))
    val glides = mutableListOf<Boolean>()
    val playRequests = mutableListOf<Boolean>()
    val timers = mutableListOf<Pair<Int, Int>>()
    var cancels = 0

    override fun updateSettings(transform: (AppSettings) -> AppSettings) { settings = transform(settings) }
    override fun setSound(sound: SoundState, glide: Boolean) { this.sound = sound; glides += glide }
    override fun setPlaying(play: Boolean) { playRequests += play }
    override fun startTimer(minutes: Int, fadeSeconds: Int) { timers += minutes to fadeSeconds }
    override fun cancelTimer() { cancels++ }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2000dp")
class AppFlowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val mine = userPreset(id = "user_mine", name = "My Mix", gain = 70)
    private var ids = 0

    private fun launch(settings: AppSettings = baseSettings, sound: SoundState = healing): FakeApp {
        val app = FakeApp(settings, sound)
        compose.setContent { Content(app) }
        return app
    }

    @androidx.compose.runtime.Composable
    private fun Content(app: FakeApp) = TestTheme(app.settings) {
        // audible = false in PlaybackUi: the wave visualizer stays still, so the test clock can idle.
        AppContent(app.settings, app.sound, app.playback, "1.0.0", app, newPresetId = { "user_${++ids}" })
    }

    /** A row in the presets sheet: not a filter chip, and not the main screen's header behind the sheet. */
    private fun row(name: String) =
        compose.onNode(hasText(name) and hasClickAction() and !isSelectable() and !hasClickLabel("Choose a preset"))
    /** The main screen's preset header (still in the tree behind an open sheet). */
    private fun header(title: String) = compose.onNode(hasText(title) and hasClickLabel("Choose a preset"))
    private val field get() = compose.onNode(hasSetTextAction())
    private fun pressBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    private fun openPresets() = compose.onNode(hasText("Presets") and hasClickAction()).performClick()

    @Test fun firstLaunchAsksForConsent() {
        val app = launch(baseSettings.copy(disclaimerAccepted = false))
        compose.onNodeWithText("Before you listen").assertExists()
        compose.onNodeWithText("I understand").performClick()
        assertTrue(app.settings.disclaimerAccepted)
        compose.onAllNodesWithText("Before you listen").assertCountEquals(0)
    }

    @Test fun applyingABuiltInPresetKeepsTheVolume() {
        val app = launch(sound = healing.copy(leftGain = 20, rightGain = 30))
        openPresets()
        compose.onNode(selectable("Sleep")).performClick()
        row("Deep Sleep").performClick()
        assertEquals("deep_sleep", app.sound.presetId)
        assertEquals(174.0, app.sound.leftHz, 1e-9)
        assertEquals(20 to 30, app.sound.leftGain to app.sound.rightGain)
        assertEquals(listOf(true), app.glides)
        header("Deep Sleep").assertExists()
    }

    @Test fun applyingYourOwnPresetRestoresItsGains() {
        val app = launch(baseSettings.copy(userPresets = listOf(mine)))
        openPresets()
        compose.onNode(selectable("Mine")).performClick()
        row("My Mix").performClick()
        assertEquals("user_mine", app.sound.presetId)
        assertEquals(70 to 70, app.sound.leftGain to app.sound.rightGain)
    }

    @Test fun saveCurrentSound() {
        val app = launch(sound = healing.copy(leftHz = 300.0, rightHz = 304.0, presetId = null))
        openPresets()
        compose.onNodeWithText("Save current").performClick()
        field.performTextReplacement("Rain")
        compose.onNodeWithText("Save").performClick()

        val saved = app.settings.userPresets.single()
        assertEquals("user_1" to "Rain", saved.id to saved.name)
        assertEquals(300.0 to 4.0, saved.carrierHz to saved.beatHz)
        assertEquals("user_1", app.sound.presetId)
        compose.onNode(selectable("Mine")).performClick()
        row("Rain").assertExists()
        header("Rain").assertExists()
    }

    @Test fun renameYourPreset() {
        val app = launch(baseSettings.copy(userPresets = listOf(mine)), SoundState.from(mine))
        openPresets()
        compose.onNode(selectable("Mine")).performClick()
        compose.onNodeWithContentDescription("Rename My Mix").performClick()
        field.performTextReplacement("Night")
        compose.onNodeWithText("Save").performClick()
        assertEquals("Night", app.settings.userPresets.single().name)
        row("Night").assertExists()
        header("Night").assertExists()
    }

    @Test fun deletingTheActiveLaunchPresetFallsBack() {
        val app = launch(baseSettings.copy(userPresets = listOf(mine), launchPresetId = mine.id), SoundState.from(mine))
        openPresets()
        compose.onNode(selectable("Mine")).performClick()
        compose.onNodeWithContentDescription("Delete My Mix").performClick()
        assertTrue(app.settings.userPresets.isEmpty())
        assertEquals(DEFAULT_PRESET_ID, app.settings.launchPresetId)
        assertNull(app.sound.presetId)
        assertEquals(mine.carrierHz, app.sound.leftHz, 0.0) // the sound itself keeps playing
        header("Custom").assertExists()
    }

    @Test fun editTheCarrierByTyping() {
        val app = launch()
        compose.onNode(hasClickLabel("Edit Carrier")).performClick()
        field.performTextReplacement("300")
        compose.onNodeWithText("Set").performClick()
        assertEquals(300.0, app.sound.carrierHz, 1e-9)
        assertEquals(7.83, app.sound.beatHz, 1e-9)
        assertNull(app.sound.presetId)
        compose.onAllNodesWithText("Set").assertCountEquals(0)
    }

    @Test fun cancelLeavesTheSoundAlone() {
        val app = launch()
        compose.onNode(hasClickLabel("Edit Beat")).performClick()
        field.performTextReplacement("12")
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(healing, app.sound)
    }

    @Test fun startTheSleepTimer() {
        val app = launch(baseSettings.copy(timerFadeSeconds = 20))
        compose.onNodeWithContentDescription("Sleep timer").performClick()
        compose.onNode(selectable("45 min")).performClick()
        compose.onNodeWithText("Start 45:00 timer").performClick()
        assertEquals(listOf(45 to 20), app.timers)
        assertEquals(45, app.settings.timerMinutes)
        compose.onAllNodesWithText("Start 45:00 timer").assertCountEquals(0) // sheet closed
    }

    @Test fun cancelARunningTimer() {
        val app = launch()
        app.playback = app.playback.copy(timerRemainingMs = 10 * 60_000L)
        compose.onNodeWithText("10:00").performClick()
        compose.onNodeWithText("Cancel timer").performClick()
        assertEquals(1, app.cancels)
    }

    @Test fun settingsAndSystemBack() {
        val app = launch()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNode(selectable("Left / Right")).performClick()
        assertEquals(FreqMode.INDEPENDENT, app.settings.mode)
        pressBack()
        compose.onNodeWithContentDescription("Increase Left Wave").assertExists()
        compose.onAllNodesWithText("Frequency mode").assertCountEquals(0)
    }

    @Test fun playAndPause() {
        val app = launch()
        compose.onNodeWithContentDescription("Play").performClick()
        app.playback = app.playback.copy(requested = true)
        compose.onNodeWithContentDescription("Pause").performClick()
        assertEquals(listOf(true, false), app.playRequests)
    }

    @Test fun openSheetSurvivesRecreation() {
        val app = FakeApp(baseSettings, healing)
        val restore = StateRestorationTester(compose)
        restore.setContent { Content(app) }
        compose.onNodeWithContentDescription("Sleep timer").performClick()
        compose.onNodeWithText("Start 30:00 timer").assertExists()
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Start 30:00 timer").assertExists()
    }

    @Test fun openEditorSurvivesRecreation() {
        val app = FakeApp(baseSettings, healing)
        val restore = StateRestorationTester(compose)
        restore.setContent { Content(app) }
        compose.onNode(hasClickLabel("Edit Beat")).performClick()
        restore.emulateSavedInstanceStateRestore()
        field.assertExists()
        compose.onNodeWithText("Set").performClick()
        assertEquals(healing, app.sound) // same value: still the Healing preset
    }
}
