package com.wolfcola.binaural.ui

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.wolfcola.binaural.data.Preset
import com.wolfcola.binaural.data.PresetCategory
import com.wolfcola.binaural.data.Presets
import com.wolfcola.binaural.ui.sheets.DisclaimerDialog
import com.wolfcola.binaural.ui.sheets.FrequencyEditDialog
import com.wolfcola.binaural.ui.sheets.PresetsSheet
import com.wolfcola.binaural.ui.sheets.SavePresetDialog
import com.wolfcola.binaural.ui.sheets.SleepTimerSheet
import com.wolfcola.binaural.ui.testing.Recorder
import com.wolfcola.binaural.ui.testing.TestTheme
import com.wolfcola.binaural.ui.testing.noHaptics
import com.wolfcola.binaural.ui.testing.selectable
import com.wolfcola.binaural.ui.testing.userPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tall window: the presets sheet opens half-expanded and its list is lazy. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2000dp")
class PresetsSheetTest {
    @get:Rule val compose = createComposeRule()

    private val applied = Recorder<Preset>()
    private val launch = Recorder<String>()
    private val deleted = Recorder<Preset>()
    private val renamed = Recorder<Preset>()
    private var saveCurrent = 0
    private val mine = userPreset()

    private fun show(user: List<Preset> = emptyList(), activeId: String? = "healing", launchId: String = "healing") =
        compose.setContent {
            TestTheme {
                PresetsSheet(
                    userPresets = user, activeId = activeId, launchId = launchId, haptics = noHaptics,
                    onApply = applied::invoke, onSetLaunch = launch::invoke, onSaveCurrent = { saveCurrent++ },
                    onDelete = deleted::invoke, onRename = renamed::invoke, onDismiss = {},
                )
            }
        }

    /** A preset row (not the filter chip that may share its label, e.g. "Focus"). */
    private fun row(name: String) = compose.onNode(hasText(name) and hasClickAction() and !isSelectable())

    @Test fun categoryChipFiltersTheList() {
        show()
        compose.onNode(selectable("All")).assertIsSelected()
        compose.onNode(selectable("Focus")).performClick()
        compose.onNode(selectable("Focus")).assertIsSelected()
        compose.onNode(selectable("All")).assertIsNotSelected()
        val focus = Presets.builtIn.filter { it.category == PresetCategory.FOCUS.name }
        focus.forEach { row(it.name).assertExists() }
        compose.onAllNodesWithText("Healing").assertCountEquals(0)
    }

    @Test fun mineIsEmptyUntilYouSave() {
        show()
        compose.onNode(selectable("Mine")).performClick()
        compose.onNodeWithText("You have no saved presets. Tap “Save current” to save the sound that plays now.").assertExists()
        compose.onNodeWithText("Save current").performClick()
        assertEquals(1, saveCurrent)
    }

    @Test fun tappingARowAppliesIt() {
        show()
        compose.onNode(selectable("Sleep")).performClick()
        row("Deep Sleep").performClick()
        assertEquals("deep_sleep", applied.last.id)
    }

    @Test fun starSetsTheLaunchPreset() {
        show()
        compose.onNode(selectable("Meditate")).performClick()
        compose.onNodeWithContentDescription("Healing is the launch preset").assertExists()
        compose.onNodeWithContentDescription("Launch with Meditation").performClick()
        assertEquals("meditation", launch.last)
    }

    @Test fun onlyUserPresetsCanBeRenamedOrDeleted() {
        show(user = listOf(mine))
        compose.onNode(selectable("Sleep")).performClick()
        compose.onAllNodesWithContentDescription("Delete Deep Sleep").assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Rename Deep Sleep").assertCountEquals(0)

        compose.onNode(selectable("Mine")).performClick()
        compose.onNodeWithContentDescription("Rename My Mix").performClick()
        compose.onNodeWithContentDescription("Delete My Mix").performClick()
        assertEquals(listOf(mine), renamed.calls)
        assertEquals(listOf(mine), deleted.calls)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1000dp")
class SleepTimerSheetTest {
    @get:Rule val compose = createComposeRule()

    private val started = Recorder<Pair<Int, Int>>()
    private var cancelled = 0

    private fun show(remainingMs: Long? = null, last: Int = 30, fade: Int = 30, presetMinutes: Int? = null) =
        compose.setContent {
            TestTheme {
                SleepTimerSheet(
                    remainingMs = remainingMs, lastMinutes = last, fadeSeconds = fade, presetMinutes = presetMinutes,
                    onStart = { m, f -> started(m to f) }, onCancel = { cancelled++ }, onDismiss = {},
                )
            }
        }

    @Test fun startsWithTheLastUsedLength() {
        show(last = 45, fade = 60)
        compose.onNode(selectable("45 min")).assertIsSelected()
        compose.onNodeWithText("Fade out: 60 s").assertExists()
        compose.onNodeWithText("Start 45:00 timer").performClick()
        assertEquals(45 to 60, started.last)
    }

    @Test fun chipSelectsTheLength() {
        show()
        compose.onNode(selectable("90 min")).performClick()
        compose.onNodeWithText("Start 1:30:00 timer").performClick()
        assertEquals(90, started.last.first)
    }

    @Test fun hourAndMinuteSteppers() {
        show(last = 30)
        compose.onNodeWithContentDescription("More h").performClick()
        compose.onNodeWithText("Start 1:30:00 timer").assertExists()
        compose.onNodeWithContentDescription("More min").performClick()
        compose.onNodeWithText("Start 1:35:00 timer").assertExists()
        compose.onNodeWithContentDescription("Less min").performClick()
        compose.onNodeWithContentDescription("Less min").performClick()
        compose.onNodeWithText("Start 1:25:00 timer").assertExists()
    }

    @Test fun neverShorterThanOneMinute() {
        show(last = 5)
        compose.onNodeWithContentDescription("Less min").performClick()
        compose.onNodeWithText("Start 1:00 timer").performClick()
        assertEquals(1, started.last.first)
    }

    @Test fun presetLengthChipOnlyWhenItIsNotAFixedChip() {
        show(presetMinutes = 25)
        compose.onNode(selectable("Preset length (25 min)")).performClick()
        compose.onNodeWithText("Start 25:00 timer").assertExists()
    }

    @Test fun noPresetLengthChipForAFixedLength() {
        show(presetMinutes = 60)
        compose.onAllNodesWithText("Preset length (60 min)").assertCountEquals(0)
    }

    @Test fun runningTimerCanBeCancelled() {
        show(remainingMs = 42 * 60_000L)
        compose.onNodeWithText("42:00").assertExists()
        compose.onAllNodesWithText("Start 30:00 timer").assertCountEquals(0)
        compose.onNodeWithText("Cancel timer").performClick()
        assertEquals(1, cancelled)
    }
}

@RunWith(RobolectricTestRunner::class)
class DialogsTest {
    @get:Rule val compose = createComposeRule()

    private val confirmed = Recorder<Double>()
    private val saved = Recorder<String>()
    private var dismissed = 0

    private fun frequency() = compose.setContent {
        TestTheme {
            FrequencyEditDialog(
                title = "Carrier", initial = 528.0, min = 1.0, max = 20_000.0, decimals = 2,
                onConfirm = confirmed::invoke, onDismiss = { dismissed++ },
            )
        }
    }

    private val field get() = compose.onNode(hasSetTextAction())
    private val set get() = compose.onNodeWithText("Set")

    @Test fun frequencyDialogStartsWithTheCurrentValue() {
        frequency()
        compose.onNodeWithText("Carrier").assertExists()
        field.assert(hasText("528.00"))
        compose.onNodeWithText("1.00 – 20000.00 Hz").assertExists()
        set.performClick()
        assertEquals(528.0, confirmed.last, 0.0)
    }

    @Test fun frequencyDialogRejectsTextAndOutOfRange() {
        frequency()
        field.performTextReplacement("abc")
        set.assertIsNotEnabled()
        field.performTextReplacement("25000")
        set.assertIsNotEnabled()
        field.performTextReplacement("0.5")
        set.assertIsNotEnabled()
        assertTrue(confirmed.calls.isEmpty())
    }

    @Test fun frequencyDialogAcceptsADecimalComma() {
        frequency()
        field.performTextReplacement("432,5")
        set.assertIsEnabled().performClick()
        assertEquals(432.5, confirmed.last, 1e-9)
    }

    @Test fun frequencyDialogCancel() {
        frequency()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(1, dismissed)
        assertTrue(confirmed.calls.isEmpty())
    }

    @Test fun saveNeedsANameAndTrimsIt() {
        compose.setContent { TestTheme { SavePresetDialog(onSave = saved::invoke, onDismiss = { dismissed++ }) } }
        compose.onNodeWithText("Save preset").assertExists()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        field.performTextReplacement("   ")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        field.performTextReplacement("  Rain  ")
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        assertEquals(listOf("Rain"), saved.calls)
    }

    @Test fun renameStartsWithTheOldName() {
        compose.setContent {
            TestTheme { SavePresetDialog(onSave = saved::invoke, onDismiss = {}, title = "Rename preset", initialName = "My Mix") }
        }
        compose.onNodeWithText("Rename preset").assertExists()
        field.assert(hasText("My Mix"))
        field.performTextReplacement("Night")
        compose.onNodeWithText("Save").performClick()
        assertEquals("Night", saved.last)
    }

    @Test fun disclaimerNeedsConsent() {
        var accepted = 0
        compose.setContent { TestTheme { DisclaimerDialog(onAccept = { accepted++ }) } }
        compose.onNodeWithText("Before you listen").assertExists()
        compose.onNodeWithText("I understand").performClick()
        assertEquals(1, accepted)
    }
}
