package com.wolfcola.binaural.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.SoundEffectOnInteraction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.LAUNCH_LAST_USED
import com.wolfcola.binaural.data.OtherAudio
import com.wolfcola.binaural.data.Preset
import com.wolfcola.binaural.data.Presets
import com.wolfcola.binaural.ui.format.formatHz
import com.wolfcola.binaural.ui.main.LogScale

/** One option in a [ChoiceSheet]. */
internal class Choice<T>(val value: T, val label: String, val description: String? = null)

internal val StepChoices = listOf(0.01, 0.1, 1.0, 10.0).map { Choice(it, stepLabel(it)) }

internal val DecimalChoices = (0..3).map { Choice(it, it.toString()) }

internal val OtherAudio.label: String get() = when (this) {
    OtherAudio.KEEP -> "Keep"
    OtherAudio.LOWER -> "Lower"
    OtherAudio.PAUSE -> "Pause"
}

internal val OtherAudioChoices = OtherAudio.entries.map {
    Choice(
        it,
        it.label,
        when (it) {
            OtherAudio.KEEP -> "The beats continue at the same volume. They stop during calls."
            OtherAudio.LOWER -> "The beats become quieter while other audio plays. They stop during calls."
            OtherAudio.PAUSE -> "The beats stop when another app plays audio."
        },
    )
}

internal fun launchChoices(userPresets: List<Preset>): List<Choice<String>> =
    listOf(Choice(LAUNCH_LAST_USED, "Last used sound")) + (Presets.builtIn + userPresets).map { Choice(it.id, it.name) }

/** An id that no longer exists (a deleted user preset) launches the default preset, so show that. */
internal fun List<Choice<String>>.launchChoice(id: String): Choice<String> =
    firstOrNull { it.value == id } ?: first { it.value == Presets.default.id }

internal fun List<Choice<String>>.launchName(id: String): String = launchChoice(id).label

/** "0.01 Hz", "0.1 Hz", "1 Hz". */
internal fun stepLabel(hz: Double): String = "${formatHz(hz, if (hz < 0.1) 2 else if (hz < 1) 1 else 0)} Hz"

/** "0.5 – 40 Hz". */
internal fun rangeLabel(lo: Double, hi: Double): String =
    "${formatHz(lo, if (lo < 10) 1 else 0)} – ${formatHz(hi, if (hi < 10) 1 else 0)} Hz"

/** The bottom sheet that all settings use: a title, then content that scrolls if it is too tall. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) { SoundEffectOnInteraction(enabled = false) {
        Column {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp).semantics { heading() },
            )
            Column(
                Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp),
                content = content,
            )
        }
    } }
}

/** A list of radio rows. A tap saves the choice and closes the sheet. */
@Composable
internal fun <T> ChoiceSheet(
    title: String,
    choices: List<Choice<T>>,
    selected: T,
    onDismiss: () -> Unit,
    onSelect: (T) -> Unit,
) = SettingsSheet(title, onDismiss) {
    Column(Modifier.selectableGroup()) {
        choices.forEach { c ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .selectable(c.value == selected, role = Role.RadioButton) { onSelect(c.value); onDismiss() }
                    .padding(horizontal = 24.dp, vertical = 8.dp),
            ) {
                RadioButton(selected = c.value == selected, onClick = null)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.label, style = MaterialTheme.typography.bodyLarge)
                    if (c.description != null) Text(
                        c.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SliderRangesSheet(
    s: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onDismiss: () -> Unit,
) = SettingsSheet("Slider ranges", onDismiss) {
    LogRange("Frequency", s.freqMin, s.freqMax, LogScale(1.0, 20_000.0)) { lo, hi ->
        onUpdate { it.copy(freqMin = lo, freqMax = hi) }
    }
    LogRange("Beat", s.beatMin, s.beatMax, LogScale(0.1, 100.0)) { lo, hi ->
        onUpdate { it.copy(beatMin = lo, beatMax = hi) }
    }
}

@Composable
internal fun AboutSheet(versionName: String, onDismiss: () -> Unit) = SettingsSheet("About and safety", onDismiss) {
    Text(
        "Binaural Meditation $versionName\n\n" +
            "The app makes all sound live on your device. It does not use recordings, and it does not download or save sound.\n\n" +
            "Use stereo headphones. Make sure that Accessibility → Mono audio is off. Binaural beats do not work with mono audio.\n\n" +
            "This app is not a medical device. Do not use it while you drive. Speak to a doctor before you use it if you have epilepsy, " +
            "a seizure disorder, a heart condition or a pacemaker.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp),
    )
}

@Composable
private fun LogRange(label: String, lo: Double, hi: Double, scale: LogScale, onChange: (Double, Double) -> Unit) {
    // Drag locally; persist once on release (no DataStore write per drag frame, thumbs track the finger).
    var range by remember(lo, hi) { mutableStateOf(scale.toFraction(lo)..scale.toFraction(hi)) }
    val a = round(scale.toHz(range.start))
    val b = round(scale.toHz(range.endInclusive))
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text("$label: ${rangeLabel(a, b)}", style = MaterialTheme.typography.bodyLarge)
        RangeSlider(
            value = range,
            onValueChange = { r ->
                // Keep at least a 1.5× span by clamping the thumb that moved.
                val minGap = (kotlin.math.ln(1.5) / kotlin.math.ln(scale.max / scale.min)).toFloat()
                range = if (r.endInclusive - r.start >= minGap) r
                    else if (r.start != range.start) (r.endInclusive - minGap).coerceAtLeast(0f)..r.endInclusive
                    else r.start..(r.start + minGap).coerceAtMost(1f)
            },
            onValueChangeFinished = { onChange(round(scale.toHz(range.start)), round(scale.toHz(range.endInclusive))) },
        )
    }
}

private fun round(v: Double): Double = when {
    v < 10 -> Math.round(v * 10) / 10.0
    v < 100 -> Math.round(v).toDouble()
    else -> Math.round(v / 10) * 10.0
}
