package com.wolfcola.binaural

import android.content.ComponentName
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.SoundEffectOnInteraction
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.DEFAULT_PRESET_ID
import com.wolfcola.binaural.data.Preset
import com.wolfcola.binaural.data.Presets
import com.wolfcola.binaural.data.SoundState
import com.wolfcola.binaural.playback.PlaybackService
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
import com.wolfcola.binaural.ui.theme.BinauralTheme
import java.util.UUID

class MainActivity : ComponentActivity() {

    private val container get() = (application as BinauralApp).container

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pendingPlay: Boolean? = null
    private var connectRetries = 0
    private val versionName: String by lazy { packageManager.getPackageInfo(packageName, 0).versionName ?: "" }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Keep the (black) splash until settings + launch preset are loaded: no flicker.
        splash.setKeepOnScreenCondition { container.sounds.sound.value == null }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        window.isNavigationBarContrastEnforced = false
        setContent { App() }
    }

    override fun onStart() {
        super.onStart()
        // Connect after the first frame so it never competes with startup.
        window.decorView.post { connectController() }
    }

    override fun onStop() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
        super.onStop()
    }

    private fun connectController() {
        if (controllerFuture != null || !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) return
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    if (this@MainActivity.controller === controller) {
                        this@MainActivity.controller = null
                        controllerFuture = null
                    }
                }
            })
            .buildAsync()
        controllerFuture = future
        future.addListener({
            if (controllerFuture !== future) return@addListener
            val c = runCatching { future.get() }.getOrNull()
            controller = c
            if (c == null) {
                // Connection failed: allow the next tap (or this pending one) to retry once.
                controllerFuture = null
                val retry = pendingPlay
                pendingPlay = null
                if (retry != null && connectRetries++ < 1) { pendingPlay = retry; connectController() }
                return@addListener
            }
            connectRetries = 0
            pendingPlay?.let { pendingPlay = null; setPlaying(it) }
        }, ContextCompat.getMainExecutor(this))
    }

    /** All play/pause goes through the MediaController so Media3 runs the foreground service. */
    private fun setPlaying(play: Boolean) {
        val c = controller
        if (c == null) {
            pendingPlay = play
            connectController()
            return
        }
        if (play) {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        } else {
            c.pause()
        }
    }

    private enum class Screen { MAIN, SETTINGS }
    private enum class Sheet { NONE, PRESETS, TIMER }

    @Composable
    private fun App() {
        val settings by container.settings.settings.collectAsStateWithLifecycle()
        val sound by container.sounds.sound.collectAsStateWithLifecycle()
        val s = settings ?: return
        val current = sound ?: return
        BinauralTheme(dynamicColor = s.dynamicColor, pureBlack = s.pureBlack, accentArgb = s.accentArgb) {
            // Compose 1.13 clickables play UI click sounds; silence them for headphone listening.
            // (Dialogs/sheets are separate windows and wrap themselves too.)
            SoundEffectOnInteraction(enabled = false) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    AppContent(s, current)
                }
            }
        }
    }

    @Composable
    private fun AppContent(s: AppSettings, sound: SoundState) {
        val audible by container.engine.playing.collectAsStateWithLifecycle()
        val requested by container.player.requested.collectAsStateWithLifecycle()
        val remaining by container.sleepTimer.remainingMs.collectAsStateWithLifecycle()
        val headphones by container.outputs.headphonesConnected.collectAsStateWithLifecycle()
        var screen by rememberSaveable { mutableStateOf(Screen.MAIN) }
        var sheet by rememberSaveable { mutableStateOf(Sheet.NONE) }
        var editing by rememberSaveable { mutableStateOf<EditTarget?>(null) }
        var saving by rememberSaveable { mutableStateOf(false) }
        var renaming by rememberSaveable { mutableStateOf<String?>(null) }
        val haptics = rememberHaptics(s.haptics)
        val update: ((AppSettings) -> AppSettings) -> Unit = container.settings::update
        val setSound: (SoundState) -> Unit = { container.sounds.update(it) }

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
                    playing = requested,
                    audible = audible,
                    timerRemainingMs = remaining,
                    headphones = headphones,
                    onSound = setSound,
                    onEdit = { editing = it },
                    onPlayToggle = { setPlaying(!requested) },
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
                    container.sounds.update(next, glide = true)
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
                    if (sound.presetId == p.id) container.sounds.update(sound.copy(presetId = null))
                },
                onRename = { p -> renaming = p.id },
                onDismiss = { sheet = Sheet.NONE },
            )
            Sheet.TIMER -> SleepTimerSheet(
                remainingMs = remaining,
                lastMinutes = s.timerMinutes,
                fadeSeconds = s.timerFadeSeconds,
                presetMinutes = Presets.byId(sound.presetId, s.userPresets)?.recommendedMinutes,
                onStart = { m, f ->
                    container.sleepTimer.start(m, f)
                    update { it.copy(timerMinutes = m, timerFadeSeconds = f) }
                    haptics.confirm()
                    sheet = Sheet.NONE
                },
                onCancel = { container.sleepTimer.cancel() },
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
                    id = "user_" + UUID.randomUUID().toString(),
                    name = name,
                    carrierHz = sound.leftHz,
                    beatHz = sound.beatHz,
                    description = "",
                    gain = sound.leftGain,
                    leftGain = sound.leftGain,
                    rightGain = sound.rightGain,
                )
                update { it.copy(userPresets = it.userPresets + p) }
                container.sounds.update(sound.copy(presetId = p.id))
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
}
