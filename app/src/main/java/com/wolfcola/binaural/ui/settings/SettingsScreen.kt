package com.wolfcola.binaural.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wolfcola.binaural.R
import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.FreqMode
import com.wolfcola.binaural.ui.main.OutlinedPanel
import com.wolfcola.binaural.ui.theme.AccentChoices

private enum class SettingsSheetId { NONE, STEP, RANGES, LAUNCH, OTHER_AUDIO, DECIMALS, ABOUT }

/**
 * One page of cards. Frequent settings change on the page. Each other setting shows its value, and
 * a tap opens a sheet to change it. A setting that has no effect at the moment is hidden.
 */
@Composable
fun SettingsScreen(
    s: AppSettings,
    versionName: String,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    var sheet by rememberSaveable { mutableStateOf(SettingsSheetId.NONE) }
    val launchChoices = launchChoices(s.userPresets)

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(bottom = 24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Back") }
            Text("Settings", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        }

        SettingsGroup("Sound controls") {
            Labeled("Frequency mode") {
                Segmented(
                    listOf("Carrier + Beat", "Left / Right"),
                    if (s.mode == FreqMode.CARRIER_BEAT) 0 else 1,
                ) { i -> onUpdate { it.copy(freqMode = (if (i == 0) FreqMode.CARRIER_BEAT else FreqMode.INDEPENDENT).name) } }
            }
            // Carrier + Beat mode always keeps the beat, so this setting has no effect there.
            if (s.mode == FreqMode.INDEPENDENT) {
                RowDivider()
                SwitchRow("Keep beat when one ear changes", "Both tones move together", s.lockBeat) { v ->
                    onUpdate { it.copy(lockBeat = v) }
                }
            }
            RowDivider()
            SwitchRow("Link left and right gain", null, s.linkGain) { v -> onUpdate { it.copy(linkGain = v) } }
            RowDivider()
            ValueRow("− / + step", value = stepLabel(s.stepHz)) { sheet = SettingsSheetId.STEP }
            RowDivider()
            ValueRow(
                "Slider ranges",
                summary = "${rangeLabel(s.freqMin, s.freqMax)} · beat ${rangeLabel(s.beatMin, s.beatMax)}",
            ) { sheet = SettingsSheetId.RANGES }
            RowDivider()
            SwitchRow("Haptic feedback", null, s.haptics) { v -> onUpdate { it.copy(haptics = v) } }
        }

        SettingsGroup("Playback") {
            ValueRow("Launch with", value = launchChoices.launchName(s.launchPresetId)) { sheet = SettingsSheetId.LAUNCH }
            RowDivider()
            ValueRow("When other audio plays", value = s.otherAudioMode.label) { sheet = SettingsSheetId.OTHER_AUDIO }
        }

        SettingsGroup("Appearance") {
            SwitchRow("Wallpaper colors", null, s.dynamicColor) { v -> onUpdate { it.copy(dynamicColor = v) } }
            if (!s.dynamicColor) {
                RowDivider()
                Labeled("Accent") { AccentRow(s.accentArgb) { argb -> onUpdate { it.copy(accentArgb = argb) } } }
            }
            RowDivider()
            SwitchRow("Pure black (AMOLED)", null, s.pureBlack) { v -> onUpdate { it.copy(pureBlack = v) } }
            RowDivider()
            SwitchRow("Wave visualizer", "Moves only while sound plays", s.showVisualizer) { v ->
                onUpdate { it.copy(showVisualizer = v) }
            }
            RowDivider()
            SwitchRow("Large readouts", null, s.largeReadout) { v -> onUpdate { it.copy(largeReadout = v) } }
            RowDivider()
            ValueRow("Decimal places", value = s.decimals.coerceIn(0, 3).toString()) { sheet = SettingsSheetId.DECIMALS }
        }

        SettingsGroup("About") {
            ValueRow("About and safety", summary = "Version $versionName") { sheet = SettingsSheetId.ABOUT }
        }
    }

    val close = { sheet = SettingsSheetId.NONE }
    when (sheet) {
        SettingsSheetId.NONE -> Unit
        SettingsSheetId.STEP -> ChoiceSheet("− / + step", StepChoices, s.stepHz, close) { v -> onUpdate { it.copy(stepHz = v) } }
        SettingsSheetId.RANGES -> SliderRangesSheet(s, onUpdate, close)
        SettingsSheetId.LAUNCH -> ChoiceSheet("Launch with", launchChoices, launchChoices.launchChoice(s.launchPresetId).value, close) { id ->
            onUpdate { it.copy(launchPresetId = id) }
        }
        SettingsSheetId.OTHER_AUDIO -> ChoiceSheet("When other audio plays", OtherAudioChoices, s.otherAudioMode, close) { m ->
            onUpdate { it.copy(otherAudio = m.name) }
        }
        SettingsSheetId.DECIMALS -> ChoiceSheet("Decimal places", DecimalChoices, s.decimals.coerceIn(0, 3), close) { d ->
            onUpdate { it.copy(decimals = d) }
        }
        SettingsSheetId.ABOUT -> AboutSheet(versionName, close)
    }
}

/** A section title, then a card that holds the rows of the section. */
@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 32.dp, end = 32.dp, top = 20.dp, bottom = 8.dp)
            .semantics { heading() },
    )
    OutlinedPanel(Modifier.padding(horizontal = 16.dp), content)
}

@Composable
private fun RowDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun Labeled(label: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    // With a large font a label can use two lines. Then all the buttons get the same height.
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        options.forEachIndexed { i, label ->
            SegmentedButton(
                selected = i == selected,
                onClick = { onSelect(i) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                label = { Text(label, maxLines = 2, textAlign = TextAlign.Center) },
                modifier = Modifier.fillMaxHeight(),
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
            .heightIn(min = ROW_MIN_HEIGHT)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        RowText(title, subtitle, Modifier.weight(1f))
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** A row that opens a sheet. A short [value] goes at the end; a long [summary] goes under the title. */
@Composable
private fun ValueRow(title: String, value: String? = null, summary: String? = null, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ROW_MIN_HEIGHT)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
    ) {
        RowText(title, summary, Modifier.weight(1f))
        if (value != null) Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp).widthIn(max = VALUE_MAX_WIDTH),
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RowText(title: String, subtitle: String?, modifier: Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (subtitle != null) Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 40 dp circles in 48 dp touch targets. All six fit in a card on a 360 dp phone. */
@Composable
private fun AccentRow(accentArgb: Long, onSelect: (Long) -> Unit) {
    // The offset puts the first circle, not its touch target, in line with the text.
    Row(Modifier.offset(x = (-4).dp).selectableGroup()) {
        AccentChoices.forEach { (name, argb) ->
            val selected = argb == accentArgb
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .selectable(selected, role = Role.RadioButton) { onSelect(argb) }
                    .semantics { contentDescription = "$name accent" }
                    .padding(4.dp)
                    .background(Color(argb), CircleShape)
                    .border(
                        if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface)
                        else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        CircleShape,
                    ),
            )
        }
    }
}

private val ROW_MIN_HEIGHT = 56.dp
private val VALUE_MAX_WIDTH = 144.dp
