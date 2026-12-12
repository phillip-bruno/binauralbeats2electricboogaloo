package com.wolfcola.binaural.ui.testing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.github.takahirom.roborazzi.RoborazziOptions
import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.Preset
import com.wolfcola.binaural.data.Presets
import com.wolfcola.binaural.data.SoundState
import com.wolfcola.binaural.ui.main.Haptics
import com.wolfcola.binaural.ui.theme.BinauralTheme

/** Settings for UI tests: fixed accent (no wallpaper colors), disclaimer done, no haptics. */
val baseSettings = AppSettings(dynamicColor = false, disclaimerAccepted = true, haptics = false)

val healing: SoundState = SoundState.from(Presets.byId("healing")!!)
val superDeep: SoundState = SoundState.from(Presets.byId("super_deep_sleep")!!)

fun userPreset(id: String = "user_1", name: String = "My Mix", carrier: Double = 300.0, beat: Double = 5.0, gain: Int = 70) =
    Preset(id, name, carrierHz = carrier, beatHz = beat, gain = gain, leftGain = gain, rightGain = gain)

val noHaptics = Haptics(false, object : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
})

/** The app theme on a black background, as in [com.wolfcola.binaural.MainActivity]. */
@Composable
fun TestTheme(settings: AppSettings = baseSettings, content: @Composable () -> Unit) {
    BinauralTheme(dynamicColor = settings.dynamicColor, pureBlack = settings.pureBlack, accentArgb = settings.accentArgb) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
    }
}

/** Collects callback arguments so a test can assert on them. */
class Recorder<T> {
    val calls = mutableListOf<T>()
    val last: T get() = calls.last()
    operator fun invoke(value: T) { calls += value }
}

/** Golden comparison: tolerate a little anti-aliasing noise, nothing a person would see. */
val goldenOptions: RoborazziOptions get() = RoborazziOptions(
    compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f),
)
