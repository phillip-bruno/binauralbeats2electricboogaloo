package com.wolfcola.binaural.ui.snapshots

import com.wolfcola.binaural.data.FreqMode
import com.wolfcola.binaural.data.SoundState
import com.wolfcola.binaural.ui.testing.baseSettings
import com.wolfcola.binaural.ui.testing.healing
import com.wolfcola.binaural.ui.testing.superDeep
import com.wolfcola.binaural.ui.theme.AccentChoices
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SnapshotTest.PHONE)
class MainScreenSnapshots : SnapshotTest() {

    @Test fun healingPaused() { show { Main(baseSettings, healing) }; capture() }

    @Test fun healingPlaying() { show { Main(baseSettings, healing, playing = true) }; capture() }

    @Test fun gainsNotLinked() {
        val s = baseSettings.copy(linkGain = false, showVisualizer = false)
        show(s) { Main(s, healing.copy(leftGain = 25, rightGain = 60)) }
        capture()
    }

    @Test fun leftRightWithTimer() {
        val s = baseSettings.copy(freqMode = FreqMode.INDEPENDENT.name)
        show(s) { Main(s, superDeep, playing = true, timerMs = 42 * 60_000L + 10_000L) }
        capture()
    }

    @Test fun customSound() { show { Main(baseSettings, healing.copy(leftHz = 300.0, rightHz = 312.5, presetId = null)) }; capture() }

    @Test fun noHeadphones() { show { Main(baseSettings, healing, headphones = false) }; capture() }

    @Test fun visualizerOff() {
        val s = baseSettings.copy(showVisualizer = false)
        show(s) { Main(s, healing) }
        capture()
    }

    /** The widest readout on the narrowest phone: must shrink, never clip (see 28ca59f). */
    @Test fun largeReadoutWidestValue() {
        val s = baseSettings.copy(freqMode = FreqMode.INDEPENDENT.name, largeReadout = true, decimals = 3, showVisualizer = false)
        show(s) { Main(s, SoundState(leftHz = 19_999.999, rightHz = 19_988.888)) }
        capture()
    }

    @Config(qualifiers = SnapshotTest.PHONE, fontScale = 2.0f)
    @Test fun fontScale200() { show { Main(baseSettings, healing) }; capture() }

    @Test fun dimSurfaces() {
        val s = baseSettings.copy(pureBlack = false)
        show(s) { Main(s, healing) }
        capture()
    }

    @Test fun amberAccent() {
        val s = baseSettings.copy(accentArgb = AccentChoices.first { it.first == "Amber" }.second)
        show(s) { Main(s, healing, playing = true) }
        capture()
    }
}
