package com.wolfcola.binaural.ui.main

import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wolfcola.binaural.R
import com.wolfcola.binaural.ui.format.formatHz
import com.wolfcola.binaural.ui.theme.ReadoutLarge
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ln
import kotlin.math.pow

/** Logarithmic mapping between a 0..1 slider fraction and [min]..[max] Hz. */
class LogScale(val min: Double, val max: Double) {
    private val ratio = ln(max / min)
    fun toHz(fraction: Float): Double = min * (max / min).pow(fraction.toDouble().coerceIn(0.0, 1.0))
    fun toFraction(hz: Double): Float =
        (ln(hz.coerceIn(min, max) / min) / ratio).toFloat().coerceIn(0f, 1f)
}

/** Haptics wrapper honouring the user's haptics setting. */
class Haptics(private val enabled: Boolean, private val feedback: androidx.compose.ui.hapticfeedback.HapticFeedback) {
    fun tick() { if (enabled) feedback.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick) }
    fun step() { if (enabled) feedback.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    fun confirm() { if (enabled) feedback.performHapticFeedback(HapticFeedbackType.Confirm) }
    fun toggle(on: Boolean) {
        if (enabled) feedback.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
    }
}

@Composable
fun rememberHaptics(enabled: Boolean): Haptics {
    val fb = LocalHapticFeedback.current
    return remember(enabled, fb) { Haptics(enabled, fb) }
}

/**
 * Outlined pill (as in the mockup). Tap = one step (on release, so starting a scroll on it does
 * nothing); hold = auto-repeat with acceleration: ×1, then ×10 after 1 s, then ×100 after 2.5 s.
 * Exposes a normal button to TalkBack / Switch Access / keyboards.
 */
@Composable
fun StepperPill(
    iconRes: Int,
    description: String,
    onStep: (multiplier: Int) -> Unit,
    haptics: Haptics,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    val step by rememberUpdatedState(onStep)
    val h by rememberUpdatedState(haptics)
    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .size(width = PILL_WIDTH, height = 48.dp)
            .clip(CircleShape)
            .semantics {
                role = Role.Button
                contentDescription = description
                onClick { step(1); h.step(); true }
            }
            .focusable(interactionSource = interaction)
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyUp && (e.key == Key.Enter || e.key == Key.DirectionCenter || e.key == Key.NumPadEnter)) {
                    step(1); h.step(); true
                } else false
            }
            .indication(interaction, ripple())
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val press = PressInteraction.Press(down.position)
                    scope.launch { interaction.emit(press) }
                    var repeated = false
                    val repeater = scope.launch {
                        delay(400)
                        var elapsed = 400L
                        while (true) {
                            val mult = when {
                                elapsed > 2_500 -> 100
                                elapsed > 1_000 -> 10
                                else -> 1
                            }
                            repeated = true
                            step(mult); h.tick()
                            delay(70); elapsed += 70
                        }
                    }
                    val up = waitForUpOrCancellation()
                    repeater.cancel()
                    if (up != null && !repeated) { step(1); h.step() }
                    scope.launch {
                        interaction.emit(if (up != null) PressInteraction.Release(press) else PressInteraction.Cancel(press))
                    }
                }
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(iconRes), contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** "528.00 Hz", with a smaller unit. */
fun readoutText(hz: Double, decimals: Int): AnnotatedString = buildAnnotatedString {
    append(formatHz(hz, decimals))
    withStyle(SpanStyle(fontSize = 0.5.em)) { append(" Hz") }
}

/** The readout shrinks to fit, down to this size; below it the card stacks the readout above the pills. */
private val READOUT_MIN_SIZE = 16.sp
private val PILL_WIDTH = 88.dp
private val READOUT_PADDING = 4.dp

@Composable
private fun readoutStyle(large: Boolean): TextStyle = if (large) ReadoutLarge else MaterialTheme.typography.displaySmall

@Composable
fun HzReadout(
    title: String,
    hz: Double,
    decimals: Int,
    large: Boolean,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clickable(onClickLabel = "Edit $title", role = Role.Button, onClick = onEdit)
            .padding(horizontal = READOUT_PADDING),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            Icon(
                painterResource(R.drawable.ic_edit), contentDescription = null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp),
            )
        }
        val style = readoutStyle(large)
        Text(
            // Smaller unit, and shrink to fit: "1499.99 Hz" must fit between the stepper pills on a
            // 360 dp phone without clipping.
            text = readoutText(hz, decimals),
            style = style,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = READOUT_MIN_SIZE, maxFontSize = style.fontSize, stepSize = 1.sp),
        )
    }
}

/** Log-mapped frequency slider with whole-Hz haptic ticks and Hz-aware accessibility. */
@Composable
fun FrequencySlider(
    hz: Double,
    min: Double,
    max: Double,
    decimals: Int,
    label: String,
    haptics: Haptics,
    onHz: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = remember(min, max) { LogScale(min, max) }
    val lastTick = remember { mutableIntStateOf((scale.toFraction(hz) * HAPTIC_BUCKETS).toInt()) }
    val onHzState by rememberUpdatedState(onHz)
    Slider(
        value = scale.toFraction(hz),
        onValueChange = { f ->
            val bucket = (f * HAPTIC_BUCKETS).toInt()
            if (bucket != lastTick.intValue) { lastTick.intValue = bucket; haptics.tick() }
            onHzState(scale.toHz(f))
        },
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = label
                stateDescription = "${formatHz(hz, decimals)} hertz"
                setProgress { target ->
                    onHzState(scale.toHz(target)); true
                }
            },
    )
}

private const val HAPTIC_BUCKETS = 40

@Composable
fun GainSlider(
    label: String,
    gain: Int,
    onGain: (Int) -> Unit,
    haptics: Haptics,
    modifier: Modifier = Modifier,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
        // Minimum widths keep the sliders aligned; with a large font scale the texts grow instead of wrapping.
        Text(
            label, style = MaterialTheme.typography.titleMedium, maxLines = 1,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.widthIn(min = 64.dp).padding(end = 4.dp),
        )
        Slider(
            value = gain.toFloat(),
            onValueChange = { v ->
                val g = v.toInt()
                if (g != gain) { if (g % 5 == 0) haptics.tick(); onGain(g) }
            },
            valueRange = 0f..100f,
            modifier = Modifier
                .weight(1f)
                .semantics {
                    contentDescription = "$label gain"
                    stateDescription = if (gain == 0) "muted" else "$gain percent"
                },
        )
        Text(
            "$gain", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End, maxLines = 1,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.widthIn(min = 36.dp),
        )
    }
}

/** The outlined card that groups controls on the main screen and in Settings. */
@Composable
fun OutlinedPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
        content = content,
    )
}

/** The mockup's "Left Wave"/"Right Wave" card (also used for Carrier and Beat). */
@Composable
fun WaveCard(
    title: String,
    hz: Double,
    min: Double,
    max: Double,
    decimals: Int,
    largeReadout: Boolean,
    haptics: Haptics,
    onStep: (direction: Int, multiplier: Int) -> Unit,
    onHz: (Double) -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
    extra: @Composable () -> Unit = {},
) {
    OutlinedPanel(modifier) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            val decrease = @Composable { StepperPill(R.drawable.ic_remove, "Decrease $title", { m -> onStep(-1, m) }, haptics) }
            val increase = @Composable { StepperPill(R.drawable.ic_add, "Increase $title", { m -> onStep(+1, m) }, haptics) }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // With a large font scale even the smallest readout can be wider than the room between
                // the pills; then the readout gets its own row, so it never clips.
                val measurer = rememberTextMeasurer()
                val style = readoutStyle(largeReadout)
                val needed = measurer.measure(
                    readoutText(hz, decimals), style.copy(fontSize = READOUT_MIN_SIZE), softWrap = false, maxLines = 1,
                ).size.width
                val room = with(LocalDensity.current) { (maxWidth - PILL_WIDTH * 2 - READOUT_PADDING * 2).roundToPx() }
                if (needed <= room) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        decrease()
                        HzReadout(title, hz, decimals, largeReadout, onEdit, Modifier.weight(1f))
                        increase()
                    }
                } else {
                    Column(Modifier.fillMaxWidth()) {
                        HzReadout(title, hz, decimals, largeReadout, onEdit, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            decrease()
                            increase()
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            FrequencySlider(hz, min, max, decimals, "$title frequency", haptics, onHz)
            extra()
        }
    }
}

@Composable
fun SmallIconButton(iconRes: Int, description: String, onClick: () -> Unit, tint: Color = Color.Unspecified) {
    IconButton(onClick = onClick) {
        Icon(painterResource(iconRes), contentDescription = description, tint = if (tint == Color.Unspecified) MaterialTheme.colorScheme.onSurface else tint)
    }
}
