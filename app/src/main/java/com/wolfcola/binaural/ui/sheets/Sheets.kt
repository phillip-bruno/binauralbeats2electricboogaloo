package com.wolfcola.binaural.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.SoundEffectOnInteraction
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wolfcola.binaural.R
import com.wolfcola.binaural.data.Preset
import com.wolfcola.binaural.data.PresetCategory
import com.wolfcola.binaural.data.Presets
import com.wolfcola.binaural.playback.SleepTimer
import com.wolfcola.binaural.ui.format.formatHz
import com.wolfcola.binaural.ui.format.parseHz
import com.wolfcola.binaural.ui.main.Haptics

private val SheetBorder @Composable get() = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

/** Black dialog surface with an outline (BasicAlertDialog draws no surface of its own). */
@Composable
private fun DialogSurface(content: @Composable () -> Unit) {
    SoundEffectOnInteraction(enabled = false) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 0.dp,
            border = SheetBorder,
        ) { Column(Modifier.padding(24.dp)) { content() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrequencyEditDialog(
    title: String,
    initial: Double,
    min: Double,
    max: Double,
    decimals: Int,
    onConfirm: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTextFieldState(formatHz(initial, decimals))
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        state.edit { selectAll() }
        focus.requestFocus()
    }
    val parsed = parseHz(state.text.toString())
    val valid = parsed != null && parsed in min..max
    BasicAlertDialog(onDismissRequest = onDismiss) {
        DialogSurface {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                state = state,
                suffix = { Text("Hz") },
                isError = !valid,
                supportingText = { Text("${formatHz(min, 2)} – ${formatHz(max, 2)} Hz") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                onKeyboardAction = { if (valid) onConfirm(parsed!!) },
                textStyle = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                TextButton(onClick = { onConfirm(parsed!!) }, enabled = valid) { Text("Set") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavePresetDialog(
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Save preset",
    initialName: String = "",
) {
    val state = rememberTextFieldState(initialName)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val name = state.text.toString().trim()
    BasicAlertDialog(onDismissRequest = onDismiss) {
        DialogSurface {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                state = state,
                label = { Text("Name") },
                onKeyboardAction = { if (name.isNotEmpty()) onSave(name) },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            Text(
                "The app saves only the frequencies and gains. It does not store audio.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                TextButton(onClick = { onSave(name) }, enabled = name.isNotEmpty()) { Text("Save") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PresetsSheet(
    userPresets: List<Preset>,
    activeId: String?,
    launchId: String,
    haptics: Haptics,
    onApply: (Preset) -> Unit,
    onSetLaunch: (String) -> Unit,
    onSaveCurrent: () -> Unit,
    onDelete: (Preset) -> Unit,
    onRename: (Preset) -> Unit,
    onDismiss: () -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf<String?>(null) } // null = All, "MINE", or category
    val all = Presets.builtIn + userPresets
    val shown = when (filter) {
        null -> all
        MINE -> userPresets
        else -> all.filter { it.builtIn && it.category == filter }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) { SoundEffectOnInteraction(enabled = false) { Column {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Presets", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = onSaveCurrent) { Text("Save current") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("All") })
                PresetCategory.entries.forEach { c ->
                    FilterChip(selected = filter == c.name, onClick = { filter = c.name }, label = { Text(c.label) })
                }
                FilterChip(selected = filter == MINE, onClick = { filter = MINE }, label = { Text("Mine") })
            }
        }
        LazyColumn(Modifier.fillMaxWidth()) {
            items(shown, key = { it.id }) { p ->
                PresetRow(
                    p, active = p.id == activeId, isLaunch = p.id == launchId,
                    onClick = { haptics.confirm(); onApply(p) },
                    onStar = { onSetLaunch(p.id) },
                    onDelete = if (p.builtIn) null else ({ onDelete(p) }),
                    onRename = if (p.builtIn) null else ({ onRename(p) }),
                )
            }
            if (shown.isEmpty()) item {
                Text(
                    "You have no saved presets. Tap “Save current” to save the sound that plays now.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
            item { Spacer(Modifier.navigationBarsPadding().height(16.dp)) }
        }
    } } }
}

private const val MINE = "MINE"

@Composable
private fun PresetRow(
    p: Preset,
    active: Boolean,
    isLaunch: Boolean,
    onClick: () -> Unit,
    onStar: () -> Unit,
    onDelete: (() -> Unit)?,
    onRename: (() -> Unit)?,
) {
    val accent = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.titleMedium, color = accent)
            Text(
                "${formatHz(p.leftHz, 2)} / ${formatHz(p.rightHz, 2)} Hz · ${formatHz(kotlin.math.abs(p.beatHz), 2)} Hz ${p.band.symbol}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (p.description.isNotEmpty()) Text(
                p.description, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onRename != null) IconButton(onClick = onRename) {
            Icon(painterResource(R.drawable.ic_edit), contentDescription = "Rename ${p.name}")
        }
        if (onDelete != null) IconButton(onClick = onDelete) {
            Icon(painterResource(R.drawable.ic_delete), contentDescription = "Delete ${p.name}")
        }
        IconButton(onClick = onStar) {
            Icon(
                painterResource(if (isLaunch) R.drawable.ic_star else R.drawable.ic_star_outline),
                contentDescription = if (isLaunch) "${p.name} is the launch preset" else "Launch with ${p.name}",
                tint = if (isLaunch) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SleepTimerSheet(
    remainingMs: Long?,
    lastMinutes: Int,
    fadeSeconds: Int,
    presetMinutes: Int?,
    onStart: (minutes: Int, fadeSeconds: Int) -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    var minutes by rememberSaveable { mutableIntStateOf(lastMinutes.coerceIn(1, 23 * 60 + 59)) }
    var fade by rememberSaveable { mutableIntStateOf(fadeSeconds.coerceIn(10, 120)) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) { SoundEffectOnInteraction(enabled = false) {
        Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("Sleep timer", style = MaterialTheme.typography.headlineSmall)
            if (remainingMs != null) {
                Text(
                    SleepTimer.formatClock(remainingMs),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    textAlign = TextAlign.Center,
                )
                Text(
                    "The timer counts down while the sound plays. Then the sound fades out and stops.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Cancel timer") }
                return@Column
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 12.dp),
            ) {
                FIXED_TIMER_CHIPS.forEach { m ->
                    FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text("$m min") })
                }
                if (presetMinutes != null && presetMinutes !in FIXED_TIMER_CHIPS) FilterChip(
                    selected = minutes == presetMinutes, onClick = { minutes = presetMinutes },
                    label = { Text("Preset length ($presetMinutes min)") },
                )
            }
            Text("Custom", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                Stepper("h", minutes / 60, 0..23) { h -> minutes = (h * 60 + minutes % 60).coerceAtLeast(1) }
                Spacer(Modifier.width(24.dp))
                Stepper("min", minutes % 60, 0..59, step = 5) { m -> minutes = ((minutes / 60) * 60 + m).coerceAtLeast(1) }
            }
            Spacer(Modifier.height(8.dp))
            Text("Fade out: $fade s", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(
                value = fade.toFloat(), onValueChange = { fade = it.toInt() },
                valueRange = 10f..120f, steps = 10,
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = { onStart(minutes, fade) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Start ${SleepTimer.formatClock(minutes * 60_000L)} timer")
            }
        }
    } }
}

private val FIXED_TIMER_CHIPS = listOf(10, 15, 20, 30, 45, 60, 90)

@Composable
private fun Stepper(unit: String, value: Int, range: IntRange, step: Int = 1, onValue: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onValue((((value + step - 1) / step - 1) * step).coerceIn(range)) }) {
            Icon(painterResource(R.drawable.ic_remove), contentDescription = "Less $unit")
        }
        Text(
            "$value $unit", style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            textAlign = TextAlign.Center, modifier = Modifier.width(72.dp),
        )
        IconButton(onClick = { onValue(((value / step + 1) * step).coerceIn(range)) }) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = "More $unit")
        }
    }
}

@Composable
fun DisclaimerDialog(onAccept: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        title = { Text("Before you listen") },
        text = {
            Text(
                "Use stereo headphones. Binaural beats do not work without them. Keep the volume at a comfortable level.\n\n" +
                    "Do not use this app while you drive or operate machinery. Speak to a doctor before you use " +
                    "this app if you have epilepsy, a seizure disorder, a heart condition or a pacemaker.\n\n" +
                    "These sounds may help relaxation or focus for some people. They are not a medical treatment."
            )
        },
        confirmButton = {
            SoundEffectOnInteraction(enabled = false) { TextButton(onClick = onAccept) { Text("I understand") } }
        },
        modifier = Modifier,
    )
}
