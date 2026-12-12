package com.wolfcola.binaural.ui.snapshots

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.wolfcola.binaural.data.Preset
import com.wolfcola.binaural.data.SoundState
import com.wolfcola.binaural.ui.sheets.DisclaimerDialog
import com.wolfcola.binaural.ui.sheets.FrequencyEditDialog
import com.wolfcola.binaural.ui.sheets.PresetsSheet
import com.wolfcola.binaural.ui.sheets.SavePresetDialog
import com.wolfcola.binaural.ui.sheets.SleepTimerSheet
import com.wolfcola.binaural.ui.testing.baseSettings
import com.wolfcola.binaural.ui.testing.healing
import com.wolfcola.binaural.ui.testing.noHaptics
import com.wolfcola.binaural.ui.testing.selectable
import com.wolfcola.binaural.ui.testing.superDeep
import com.wolfcola.binaural.ui.testing.userPreset
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SnapshotTest.PHONE)
class SheetsSnapshots : SnapshotTest() {
    private val rain = userPreset(id = "user_rain", name = "Rain", carrier = 180.0, beat = 3.5)
    private val night = userPreset(id = "user_night", name = "Night Walk", carrier = 240.0, beat = 9.0)

    private fun presets(user: List<Preset> = emptyList(), active: SoundState = healing, launchId: String = "healing") =
        show(settleMs = 3_000) {
            Main(baseSettings.copy(userPresets = user), active)
            PresetsSheet(
                userPresets = user, activeId = active.presetId, launchId = launchId, haptics = noHaptics,
                onApply = {}, onSetLaunch = {}, onSaveCurrent = {}, onDelete = {}, onRename = {}, onDismiss = {},
            )
        }

    @Test fun presetsAll() { presets(); capture() }

    @Test fun presetsMineEmpty() {
        presets()
        compose.onNode(selectable("Mine")).performClick()
        settle()
        capture()
    }

    @Test fun presetsMineWithUserPresets() {
        presets(listOf(rain, night), active = SoundState.from(rain), launchId = night.id)
        compose.onNode(selectable("Mine")).performClick()
        settle()
        capture()
    }

    private fun timer(remainingMs: Long?, presetMinutes: Int?) = show(settleMs = 3_000) {
        Main(baseSettings, superDeep, playing = remainingMs != null, timerMs = remainingMs)
        SleepTimerSheet(
            remainingMs = remainingMs, lastMinutes = 30, fadeSeconds = 30, presetMinutes = presetMinutes,
            onStart = { _, _ -> }, onCancel = {}, onDismiss = {},
        )
    }

    @Test fun sleepTimerSetup() { timer(remainingMs = null, presetMinutes = 25); capture() }

    @Test fun sleepTimerRunning() { timer(remainingMs = 42 * 60_000L + 10_000L, presetMinutes = 60); capture() }

    private fun showFrequencyDialog() = show {
        Main(baseSettings, healing)
        FrequencyEditDialog("Carrier", 528.0, 1.0, 20_000.0, 2, onConfirm = {}, onDismiss = {})
    }

    @Test fun frequencyDialog() { showFrequencyDialog(); capture() }

    @Test fun frequencyDialogOutOfRange() {
        showFrequencyDialog()
        compose.onNode(hasSetTextAction()).performTextReplacement("25000")
        settle()
        capture()
    }

    @Test fun savePresetEmpty() {
        show { Main(baseSettings, healing); SavePresetDialog(onSave = {}, onDismiss = {}) }
        capture()
    }

    @Test fun renamePreset() {
        show {
            Main(baseSettings.copy(userPresets = listOf(rain)), SoundState.from(rain))
            SavePresetDialog(onSave = {}, onDismiss = {}, title = "Rename preset", initialName = "Rain")
        }
        capture()
    }

    @Test fun disclaimer() {
        show { Main(baseSettings, healing); DisclaimerDialog(onAccept = {}) }
        capture()
    }
}
