package com.wolfcola.binaural.ui.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.withFrameNanos
import com.wolfcola.binaural.R
import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.Band
import com.wolfcola.binaural.data.FreqMode
import com.wolfcola.binaural.data.Presets
import com.wolfcola.binaural.data.SoundState
import com.wolfcola.binaural.playback.SleepTimer
import com.wolfcola.binaural.ui.format.formatHz
import com.wolfcola.binaural.ui.format.snap
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin

/** Absolute safety limits for any frequency the user can enter. */
const val ABS_MIN_HZ = 1.0
const val ABS_MAX_HZ = 20_000.0
const val ABS_MAX_BEAT = 100.0

/** All sound edits, honouring mode, lock-beat, linked gain and step settings. */
class SoundEditor(private val s: AppSettings, private val cur: SoundState, private val apply: (SoundState) -> Unit) {
    private fun hz(v: Double) = v.coerceIn(ABS_MIN_HZ, ABS_MAX_HZ)
    private fun emit(n: SoundState) {
        // Editing values makes it a custom sound unless it still equals the preset exactly.
        val preset = Presets.byId(cur.presetId, s.userPresets)
        val still = preset != null && abs(preset.leftHz - n.leftHz) < 1e-9 && abs(preset.rightHz - n.rightHz) < 1e-9
        apply(if (still) n else n.copy(presetId = null))
    }

    fun setLeft(v: Double) {
        val l = hz(v)
        val r = if (s.lockBeat) hz(l + cur.beatHz) else cur.rightHz
        emit(cur.copy(leftHz = l, rightHz = r))
    }

    fun setRight(v: Double) {
        val r = hz(v)
        val l = if (s.lockBeat) hz(r - cur.beatHz) else cur.leftHz
        emit(cur.copy(leftHz = l, rightHz = r))
    }

    fun setCarrier(v: Double) {
        val c = hz(v)
        val b = abs(cur.beatHz)
        emit(
            if (cur.rightHz < cur.leftHz) cur.copy(rightHz = c, leftHz = hz(c + b))
            else cur.copy(leftHz = c, rightHz = hz(c + b))
        )
    }

    fun setBeat(v: Double) {
        val b = v.coerceIn(0.0, ABS_MAX_BEAT)
        // Carrier = lower ear. If the right ear was the lower one (set in L/R mode), keep that side.
        emit(
            if (cur.rightHz < cur.leftHz) cur.copy(leftHz = hz(cur.rightHz + b))
            else cur.copy(rightHz = hz(cur.leftHz + b))
        )
    }

    fun stepped(value: Double, dir: Int, mult: Int): Double = snap(value + dir * s.stepHz * mult, s.stepHz)

    fun setLeftGain(g: Int) = apply(if (s.linkGain) cur.copy(leftGain = g, rightGain = g) else cur.copy(leftGain = g))
    fun setRightGain(g: Int) = apply(if (s.linkGain) cur.copy(leftGain = g, rightGain = g) else cur.copy(rightGain = g))
}

enum class EditTarget(val title: String) { LEFT("Left Wave"), RIGHT("Right Wave"), CARRIER("Carrier"), BEAT("Beat") }

@Composable
fun MainScreen(
    settings: AppSettings,
    sound: SoundState,
    playing: Boolean,
    audible: Boolean,
    timerRemainingMs: Long?,
    headphones: Boolean,
    onSound: (SoundState) -> Unit,
    onEdit: (EditTarget) -> Unit,
    onPlayToggle: () -> Unit,
    onPresets: () -> Unit,
    onTimer: () -> Unit,
    onSettings: () -> Unit,
) {
    val haptics = rememberHaptics(settings.haptics)
    val editor = SoundEditor(settings, sound, onSound)
    val d = settings.decimals
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp, bottom = 112.dp), // room for the floating toolbar
        ) {
            PresetHeader(sound, d, settings, onPresets)
            if (settings.showVisualizer) BeatVisualizer(sound, audible)
            when (settings.mode) {
                FreqMode.INDEPENDENT -> {
                    WaveCard(
                        EditTarget.LEFT.title, sound.leftHz, settings.freqMin, settings.freqMax, d, settings.largeReadout, haptics,
                        onStep = { dir, m -> editor.setLeft(editor.stepped(sound.leftHz, dir, m)) },
                        onHz = editor::setLeft,
                        onEdit = { onEdit(EditTarget.LEFT) },
                    ) { GainSlider("Gain:", sound.leftGain, editor::setLeftGain, haptics) }
                    WaveCard(
                        EditTarget.RIGHT.title, sound.rightHz, settings.freqMin, settings.freqMax, d, settings.largeReadout, haptics,
                        onStep = { dir, m -> editor.setRight(editor.stepped(sound.rightHz, dir, m)) },
                        onHz = editor::setRight,
                        onEdit = { onEdit(EditTarget.RIGHT) },
                    ) { GainSlider("Gain:", sound.rightGain, editor::setRightGain, haptics) }
                }
                FreqMode.CARRIER_BEAT -> {
                    WaveCard(
                        EditTarget.CARRIER.title, sound.carrierHz, settings.freqMin, settings.freqMax, d, settings.largeReadout, haptics,
                        onStep = { dir, m -> editor.setCarrier(editor.stepped(sound.carrierHz, dir, m)) },
                        onHz = editor::setCarrier,
                        onEdit = { onEdit(EditTarget.CARRIER) },
                    ) {
                        if (settings.linkGain) {
                            GainSlider("Gain:", sound.leftGain, editor::setLeftGain, haptics)
                        } else {
                            GainSlider("Left:", sound.leftGain, editor::setLeftGain, haptics)
                            GainSlider("Right:", sound.rightGain, editor::setRightGain, haptics)
                        }
                    }
                    WaveCard(
                        EditTarget.BEAT.title, abs(sound.beatHz), settings.beatMin, settings.beatMax, d, settings.largeReadout, haptics,
                        onStep = { dir, m -> editor.setBeat(editor.stepped(abs(sound.beatHz), dir, m)) },
                        onHz = editor::setBeat,
                        onEdit = { onEdit(EditTarget.BEAT) },
                    ) {
                        Text(
                            "Left ${formatHz(sound.leftHz, d)} Hz · Right ${formatHz(sound.rightHz, d)} Hz",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            if (!headphones) HeadphonesHint()
            MainToolbar(playing, timerRemainingMs, haptics, onPlayToggle, onPresets, onTimer, onSettings)
        }
    }
}

/**
 * Top of the main screen: the selected preset's name and description, large and centred, with the
 * beat and band under them. Tap it to open the presets sheet.
 */
@Composable
private fun PresetHeader(sound: SoundState, decimals: Int, settings: AppSettings, onPresets: () -> Unit) {
    val preset = Presets.byId(sound.presetId, settings.userPresets)
    val beat = abs(sound.beatHz)
    val band = Band.of(beat)
    val title = preset?.name ?: "Custom"
    val description = when {
        preset == null -> "Your own frequencies. Tap here to choose a preset."
        preset.description.isNotBlank() -> preset.description
        else -> null
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClickLabel = "Choose a preset", role = Role.Button, onClick = onPresets)
            .padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        if (description != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                description,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Beat ${formatHz(beat, decimals)} Hz · ${band.label}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun HeadphonesHint() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
        modifier = Modifier.padding(bottom = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Icon(painterResource(R.drawable.ic_headphones), null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Binaural beats need headphones", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
        }
    }
}

/**
 * Wave line under the preset header. The beat is shown *spatially* (an envelope along the line) and the
 * line scrolls slowly, so there is never a 3–30 Hz flicker (photosensitivity-safe). Animates only
 * while playing and the UI is STARTED, at a requested 30 fps, and reads its phase in the draw
 * phase only (no recomposition per frame).
 */
@Composable
fun BeatVisualizer(sound: SoundState, playing: Boolean, modifier: Modifier = Modifier) {
    val phase = remember { mutableFloatStateOf(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = 0L
            while (true) {
                withFrameNanos { t ->
                    if (last != 0L) phase.floatValue = (phase.floatValue + (t - last) / 1e9f * SCROLL_CYCLES_PER_S) % 1000f
                    last = t
                }
                delay(FRAME_INTERVAL_MS) // explicit ~30 fps; preferredFrameRate alone is only a hint
            }
        }
    }
    val color = MaterialTheme.colorScheme.primary
    val path = remember { Path() }
    val cycles = (1.5 + 2.5 * ln(sound.carrierHz.coerceIn(20.0, 1500.0) / 20.0) / ln(75.0)).toFloat()
    val envCycles = (0.5 + 1.5 * (abs(sound.beatHz).coerceIn(0.0, 40.0) / 40.0)).toFloat()
    val amp = if (playing) 0.8f else 0.25f
    Box(
        modifier
            .fillMaxWidth()
            .height(96.dp)
            .semantics { contentDescription = "Wave visualizer" }
            .then(if (playing) Modifier.preferredFrameRate(30f) else Modifier)
            .drawWithCache {
                val stroke = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                onDrawBehind {
                    val p = phase.floatValue
                    val w = size.width
                    val mid = size.height / 2
                    val a = mid * amp
                    path.rewind()
                    val steps = 160
                    for (i in 0..steps) {
                        val x = i / steps.toFloat()
                        val env = 0.35f + 0.65f * abs(cos((PI * (envCycles * x + p * 0.25f)).toFloat()))
                        val y = mid - a * env * sin((2 * PI * (cycles * x - p)).toFloat())
                        if (i == 0) path.moveTo(0f, y) else path.lineTo(x * w, y)
                    }
                    drawPath(path, color, style = stroke)
                }
            },
    )
}

private const val SCROLL_CYCLES_PER_S = 0.35f
private const val FRAME_INTERVAL_MS = 30L

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MainToolbar(
    playing: Boolean,
    timerRemainingMs: Long?,
    haptics: Haptics,
    onPlayToggle: () -> Unit,
    onPresets: () -> Unit,
    onTimer: () -> Unit,
    onSettings: () -> Unit,
) {
    val shape = FloatingToolbarDefaults.ContainerShape
    HorizontalFloatingToolbar(
        expanded = true,
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
            toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            toolbarContentColor = MaterialTheme.colorScheme.onSurface,
        ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        FilledIconButton(
            onClick = { haptics.toggle(!playing); onPlayToggle() },
            shape = CircleShape,
            modifier = Modifier.size(width = 72.dp, height = 48.dp),
        ) {
            Icon(
                painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = if (playing) "Pause" else "Play",
            )
        }
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = onPresets,
            shape = CircleShape,
            contentPadding = ButtonDefaults.ContentPadding,
            modifier = Modifier.height(48.dp),
        ) { Text("Presets") }
        Spacer(Modifier.width(4.dp))
        if (timerRemainingMs != null) {
            TextButton(onClick = onTimer, modifier = Modifier.height(48.dp)) {
                Icon(painterResource(R.drawable.ic_timer), null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    SleepTimer.formatClock(timerRemainingMs),
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                )
            }
        } else {
            IconButton(onClick = onTimer) {
                Icon(painterResource(R.drawable.ic_timer), contentDescription = "Sleep timer")
            }
        }
        IconButton(onClick = onSettings) {
            Icon(painterResource(R.drawable.ic_settings), contentDescription = "Settings")
        }
    }
}
