package com.wolfcola.binaural.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.DEFAULT_PRESET_ID
import com.wolfcola.binaural.data.Preset
import com.wolfcola.binaural.data.Presets
import com.wolfcola.binaural.data.SoundState
import com.wolfcola.binaural.ui.main.ABS_MAX_BEAT
import com.wolfcola.binaural.ui.main.ABS_MAX_HZ
import com.wolfcola.binaural.ui.main.ABS_MIN_HZ
import com.wolfcola.binaural.ui.main.EditTarget
import com.wolfcola.binaural.ui.main.MainScreen
import com.wolfcola.binaural.ui.main.SoundEditor
import com.wolfcola.binaural.ui.main.rememberHaptics
import com.wolfcola.binaural.ui.settings.SettingsScreen
import com.wolfcola.binaural.ui.sheets.DisclaimerDialog
import com.wolfcola.binaural.ui.sheets.FrequencyEditDialog
import com.wolfcola.binaural.ui.sheets.PresetsSheet
import com.wolfcola.binaural.ui.sheets.SavePresetDialog
import com.wolfcola.binaural.ui.sheets.SleepTimerSheet
import java.util.UUID

/** Everything the UI can ask the rest of the app to do. MainActivity backs it with the AppContainer. */
interface AppActions {
    fun updateSettings(transform: (AppSettings) -> AppSettings)
    fun setSound(sound: SoundState, glide: Boolean = false)
    fun setPlaying(play: Boolean)
    fun startTimer(minutes: Int, fadeSeconds: Int)
    fun cancelTimer()
}

/** Playback state the UI shows. [requested] is what the user asked for; [audible] is what the engine does. */
data class PlaybackUi(
    val requested: Boolean,
    val audible: Boolean,
    val timerRemainingMs: Long?,
    val headphones: Boolean,
)

private enum class Screen { MAIN, SETTINGS }
private enum class Sheet { NONE, PRESETS, TIMER }

/** The whole app UI: screens, sheets and dialogs, and the preset logic that ties them together. */
@Composable
fun AppContent(
    s: AppSettings,
    sound: SoundState,
    playback: PlaybackUi,
    versionName: String,
    actions: AppActions,
    newPresetId: () -> String = { "user_" + UUID.randomUUID().toString() },
) {
    var screen by rememberSaveable { mutableStateOf(Screen.MAIN) }
    var sheet by rememberSaveable { mutableStateOf(Sheet.NONE) }
    var editing by rememberSaveable { mutableStateOf<EditTarget?>(null) }
    var saving by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    val haptics = rememberHaptics(s.haptics)
    val update: ((AppSettings) -> AppSettings) -> Unit = actions::updateSettings
    val setSound: (SoundState) -> Unit = { actions.setSound(it) }

    BackHandler(enabled = screen == Screen.SETTINGS) { screen = Screen.MAIN }

    AnimatedContent(
        targetState = screen,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        modifier = Modifier.background(MaterialTheme.colorScheme.background),
        label = "screen",
    ) { target ->
        when (target) {
            Screen.MAIN -> MainScreen(
                settings = s,
                sound = sound,
                playing = playback.requested,
                audible = playback.audible,
                timerRemainingMs = playback.timerRemainingMs,
                headphones = playback.headphones,
                onSound = setSound,
                onEdit = { editing = it },
                onPlayToggle = { actions.setPlaying(!playback.requested) },
                onPresets = { sheet = Sheet.PRESETS },
                onTimer = { sheet = Sheet.TIMER },
                onSettings = { screen = Screen.SETTINGS },
            )
            Screen.SETTINGS -> SettingsScreen(
                s = s,
                versionName = versionName,
                onUpdate = update,
                onBack = { screen = Screen.MAIN },
            )
        }
    }

    when (sheet) {
        Sheet.NONE -> Unit
        Sheet.PRESETS -> PresetsSheet(
            userPresets = s.userPresets,
            activeId = sound.presetId,
            launchId = s.launchPresetId,
            haptics = haptics,
            onApply = { p: Preset ->
                // Built-ins keep your current volume; your own presets restore their saved gains.
                val next = if (p.builtIn) SoundState.from(p).copy(leftGain = sound.leftGain, rightGain = sound.rightGain)
                    else SoundState.from(p)
                actions.setSound(next, glide = true)
            },
            onSetLaunch = { id -> update { it.copy(launchPresetId = id) } },
            onSaveCurrent = { saving = true },
            onDelete = { p ->
                update { st ->
                    st.copy(
                        userPresets = st.userPresets.filterNot { it.id == p.id },
                        launchPresetId = if (st.launchPresetId == p.id) DEFAULT_PRESET_ID else st.launchPresetId,
                    )
                }
                if (sound.presetId == p.id) setSound(sound.copy(presetId = null))
            },
            onRename = { p -> renaming = p.id },
            onDismiss = { sheet = Sheet.NONE },
        )
        Sheet.TIMER -> SleepTimerSheet(
            remainingMs = playback.timerRemainingMs,
            lastMinutes = s.timerMinutes,
            fadeSeconds = s.timerFadeSeconds,
            presetMinutes = Presets.byId(sound.presetId, s.userPresets)?.recommendedMinutes,
            onStart = { m, f ->
                actions.startTimer(m, f)
                update { it.copy(timerMinutes = m, timerFadeSeconds = f) }
                haptics.confirm()
                sheet = Sheet.NONE
            },
            onCancel = actions::cancelTimer,
            onDismiss = { sheet = Sheet.NONE },
        )
    }

    editing?.let { target ->
        val editor = SoundEditor(s, sound, setSound)
        val (value, range) = when (target) {
            EditTarget.LEFT -> sound.leftHz to (ABS_MIN_HZ..ABS_MAX_HZ)
            EditTarget.RIGHT -> sound.rightHz to (ABS_MIN_HZ..ABS_MAX_HZ)
            EditTarget.CARRIER -> sound.carrierHz to (ABS_MIN_HZ..ABS_MAX_HZ)
            EditTarget.BEAT -> kotlin.math.abs(sound.beatHz) to (0.0..ABS_MAX_BEAT)
        }
        FrequencyEditDialog(
            title = target.title,
            initial = value,
            min = range.start,
            max = range.endInclusive,
            decimals = s.decimals,
            onConfirm = { v ->
                when (target) {
                    EditTarget.LEFT -> editor.setLeft(v)
                    EditTarget.RIGHT -> editor.setRight(v)
                    EditTarget.CARRIER -> editor.setCarrier(v)
                    EditTarget.BEAT -> editor.setBeat(v)
                }
                editing = null
            },
            onDismiss = { editing = null },
        )
    }

    if (saving) SavePresetDialog(
        onSave = { name ->
            val p = Preset(
                id = newPresetId(),
                name = name,
                carrierHz = sound.leftHz,
                beatHz = sound.beatHz,
                description = "",
                gain = sound.leftGain,
                leftGain = sound.leftGain,
                rightGain = sound.rightGain,
            )
            update { it.copy(userPresets = it.userPresets + p) }
            setSound(sound.copy(presetId = p.id))
            saving = false
        },
        onDismiss = { saving = false },
    )

    renaming?.let { id ->
        val p = s.userPresets.firstOrNull { it.id == id }
        if (p == null) { renaming = null; return@let }
        SavePresetDialog(
            title = "Rename preset",
            initialName = p.name,
            onSave = { name ->
                update { st -> st.copy(userPresets = st.userPresets.map { if (it.id == id) it.copy(name = name) else it }) }
                renaming = null
            },
            onDismiss = { renaming = null },
        )
    }

    if (!s.disclaimerAccepted) DisclaimerDialog(onAccept = { update { it.copy(disclaimerAccepted = true) } })
}
