package com.wolfcola.binaural.ui.snapshots

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.SoundState
import com.wolfcola.binaural.ui.main.MainScreen
import com.wolfcola.binaural.ui.testing.TestTheme
import com.wolfcola.binaural.ui.testing.baseSettings
import com.wolfcola.binaural.ui.testing.goldenOptions
import org.junit.Rule

/**
 * Golden screenshots of the real UI. The goldens are in app/src/test/screenshots, named
 * <package>.<class>.<method>.png. CI verifies them (verifyRoborazziDebug); re-record with
 * recordRoborazziDebug after an intended UI change.
 *
 * Subclasses use @GraphicsMode(NATIVE) and the [PHONE] window: 360 dp is the narrowest phone the
 * app supports, and xhdpi keeps the PNGs small. The test clock never runs by itself, so the wave
 * visualizer, sheet animations and cursor blink are always captured at the same moment.
 */
abstract class SnapshotTest {
    @get:Rule val compose = createComposeRule()

    protected fun show(settings: AppSettings = baseSettings, settleMs: Long = 2_000, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent { TestTheme(settings) { content() } }
        compose.mainClock.advanceTimeBy(settleMs)
    }

    /** Lets animations (sheet slide-in, selection changes) finish after an interaction. */
    protected fun settle(ms: Long = 1_000) = compose.mainClock.advanceTimeBy(ms)

    /** Captures every window: the screen plus any open sheet or dialog. */
    protected fun capture() = captureScreenRoboImage(roborazziOptions = goldenOptions)

    @Composable
    protected fun Main(
        settings: AppSettings,
        sound: SoundState,
        playing: Boolean = false,
        timerMs: Long? = null,
        headphones: Boolean = true,
    ) = MainScreen(
        settings = settings, sound = sound, playing = playing, audible = playing, timerRemainingMs = timerMs,
        headphones = headphones, onSound = {}, onEdit = {}, onPlayToggle = {}, onPresets = {}, onTimer = {}, onSettings = {},
    )

    companion object {
        const val PHONE = "w360dp-h800dp-xhdpi"
    }
}
