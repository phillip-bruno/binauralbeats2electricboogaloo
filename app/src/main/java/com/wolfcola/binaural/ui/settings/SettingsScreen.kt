package com.wolfcola.binaural.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wolfcola.binaural.R
import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.FreqMode
import com.wolfcola.binaural.data.OtherAudio
import com.wolfcola.binaural.data.LAUNCH_LAST_USED
import com.wolfcola.binaural.data.Presets
import com.wolfcola.binaural.ui.format.formatHz
import com.wolfcola.binaural.ui.main.LogScale
import com.wolfcola.binaural.ui.theme.AccentChoices

@Composable
fun SettingsScreen(
    s: AppSettings,
    versionName: String,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    LazyColumn(
        contentPadding = PaddingValues(
            top = insets.calculateTopPadding(),
            bottom = insets.calculateBottomPadding() + 24.dp,
        ),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Back") }
                Text("Settings", style = MaterialTheme.typography.headlineSmall)
            }
        }

        section("Controls")
        item {
            Labeled("Frequency mode") {
                Segmented(
                    listOf("Carrier + Beat", "Left / Right"),
                    if (s.mode == FreqMode.CARRIER_BEAT) 0 else 1,
                ) { i -> onUpdate { it.copy(freqMode = (if (i == 0) FreqMode.CARRIER_BEAT else FreqMode.INDEPENDENT).name) } }
            }
        }
        item {
            val steps = listOf(0.01, 0.1, 1.0, 10.0)
            Labeled("− / + step") {
                Segmented(steps.map { "${formatHz(it, if (it < 1) 2 else 0)} Hz" }, steps.indexOf(s.stepHz).coerceAtLeast(0)) { i ->
                    onUpdate { it.copy(stepHz = steps[i]) }
                }
            }
        }
        item {
            Labeled("Decimal places") {
                Segmented(listOf("0", "1", "2", "3"), s.decimals.coerceIn(0, 3)) { i -> onUpdate { it.copy(decimals = i) } }
            }
        }
        item {
            LogRange("Frequency slider range", s.freqMin, s.freqMax, LogScale(1.0, 20_000.0)) { lo, hi ->
                onUpdate { it.copy(freqMin = lo, freqMax = hi) }
            }
        }
        item {
            LogRange("Beat slider range", s.beatMin, s.beatMax, LogScale(0.1, 100.0)) { lo, hi ->
                onUpdate { it.copy(beatMin = lo, beatMax = hi) }
            }
        }
        item {
            SwitchRow("Keep beat when one ear changes", "In Left / Right mode, both tones move together", s.lockBeat) { v ->
                onUpdate { it.copy(lockBeat = v) }
            }
        }
        item { SwitchRow("Link left and right gain", null, s.linkGain) { v -> onUpdate { it.copy(linkGain = v) } } }
        item { SwitchRow("Haptic feedback", null, s.haptics) { v -> onUpdate { it.copy(haptics = v) } } }

        section("Appearance")
        item { SwitchRow("Pure black (AMOLED)", "All surfaces use #000000", s.pureBlack) { v -> onUpdate { it.copy(pureBlack = v) } } }
        item { SwitchRow("Dynamic color", "Use your wallpaper colors", s.dynamicColor) { v -> onUpdate { it.copy(dynamicColor = v) } } }
        if (!s.dynamicColor) item {
            Labeled("Accent") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.selectableGroup()) {
                    items(AccentChoices) { (name, argb) ->
                        val selected = argb == s.accentArgb
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface)
                                    else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    CircleShape,
                                )
                                .selectable(selected, role = Role.RadioButton) { onUpdate { it.copy(accentArgb = argb) } }
                                .semantics { contentDescription = "$name accent" },
                        )
                    }
                }
            }
        }
        item { SwitchRow("Wave visualizer", "Moves only when sound plays on screen", s.showVisualizer) { v -> onUpdate { it.copy(showVisualizer = v) } } }
        item { SwitchRow("Large readouts", null, s.largeReadout) { v -> onUpdate { it.copy(largeReadout = v) } } }

        section("Playback")
        item {
            val modes = OtherAudio.entries
            Labeled("When other audio plays") {
                Segmented(listOf("Keep", "Lower", "Pause"), modes.indexOf(s.otherAudioMode)) { i ->
                    onUpdate { it.copy(otherAudio = modes[i].name) }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    when (s.otherAudioMode) {
                        OtherAudio.KEEP -> "The beats continue at the same volume. They stop during calls."
                        OtherAudio.LOWER -> "The beats become quieter while other audio plays. They stop during calls."
                        OtherAudio.PAUSE -> "The beats stop when another app plays audio."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            val choices = listOf(LAUNCH_LAST_USED to "Last used sound") + (Presets.builtIn + s.userPresets).map { it.id to it.name }
            Labeled("Launch with") {
                LaunchDropdown(choices, s.launchPresetId) { id -> onUpdate { it.copy(launchPresetId = id) } }
            }
        }

        section("About")
        item {
            Text(
                "Binaural Meditation $versionName\n\n" +
                    "The app makes all sound live on your device. It does not use recordings, and it does not download or save sound.\n\n" +
                    "Use stereo headphones. Make sure that Accessibility → Mono audio is off. Binaural beats do not work with mono audio.\n\n" +
                    "This app is not a medical device. Do not use it while you drive. Speak to a doctor before you use it if you have epilepsy, " +
                    "a seizure disorder, a heart condition or a pacemaker.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
    }
}

private fun LazyListScope.section(title: String) = item(key = "section_$title") {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 4.dp),
    )
}

@Composable
private fun Labeled(label: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, label ->
            SegmentedButton(
                selected = i == selected,
                onClick = { onSelect(i) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                label = { Text(label, maxLines = 1) },
            )
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LaunchDropdown(choices: List<Pair<String, String>>, selectedId: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    // An id that no longer exists (a deleted user preset) launches the default preset, so show that.
    val selectedName = (choices.firstOrNull { it.first == selectedId } ?: choices.first { it.first == Presets.default.id }).second
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selectedName,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { (id, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = { onSelect(id); expanded = false },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}

@Composable
private fun LogRange(label: String, lo: Double, hi: Double, scale: LogScale, onChange: (Double, Double) -> Unit) {
    // Drag locally; persist once on release (no DataStore write per drag frame, thumbs track the finger).
    var range by remember(lo, hi) { mutableStateOf(scale.toFraction(lo)..scale.toFraction(hi)) }
    val a = round(scale.toHz(range.start))
    val b = round(scale.toHz(range.endInclusive))
    Labeled("$label: ${formatHz(a, if (a < 10) 1 else 0)} – ${formatHz(b, if (b < 10) 1 else 0)} Hz") {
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
