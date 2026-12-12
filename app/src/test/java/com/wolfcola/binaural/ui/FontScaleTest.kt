package com.wolfcola.binaural.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.text.TextLayoutResult
import com.wolfcola.binaural.data.AppSettings
import com.wolfcola.binaural.data.FreqMode
import com.wolfcola.binaural.data.SoundState
import com.wolfcola.binaural.ui.main.MainScreen
import com.wolfcola.binaural.ui.testing.TestTheme
import com.wolfcola.binaural.ui.testing.baseSettings
import com.wolfcola.binaural.ui.testing.healing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Readouts and labels must never clip, on the narrowest phone and with large fonts. Needs NATIVE
 * graphics: Robolectric's legacy mode does not measure text, so every text would seem to fit.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class FontScaleTest {
    @get:Rule val compose = createComposeRule()

    private fun show(settings: AppSettings = baseSettings, sound: SoundState = healing) = compose.setContent {
        TestTheme(settings) {
            MainScreen(settings, sound, false, false, null, true, {}, {}, {}, {}, {}, {})
        }
    }

    private fun text(value: String) = compose.onNode(hasText(value), useUnmergedTree = true)

    private fun SemanticsNodeInteraction.layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(results)
        return results.single()
    }

    private fun assertFits(value: String) {
        val layout = text(value).layout()
        // hasVisualOverflow is unreliable here (the semantics layout reports the paragraph at the
        // full constraint width), so compare the width the text needs with the width it gets.
        val needed = layout.multiParagraph.intrinsics.maxIntrinsicWidth
        assertTrue("'$value' is clipped: needs ${needed}px, gets ${layout.size.width}px", needed <= layout.size.width + 0.5f)
        assertFalse("'$value' is clipped vertically", layout.didOverflowHeight)
        assertTrue("'$value' is not measured", layout.size.width > 20)
        assertEquals("'$value' wraps", 1, layout.lineCount)
    }

    /** True when the Carrier readout sits on its own row above the − / + pills. */
    private fun readoutStacked(readout: String): Boolean =
        compose.onNodeWithContentDescription("Increase Carrier").getUnclippedBoundsInRoot().top >=
            text(readout).getUnclippedBoundsInRoot().bottom

    @Test fun normalFontKeepsTheReadoutBetweenThePills() {
        show()
        assertFits("528.00 Hz")
        assertFalse(readoutStacked("528.00 Hz"))
    }

    @Config(qualifiers = "w360dp-h800dp", fontScale = 2.0f)
    @Test fun doubleFontStacksTheReadoutInsteadOfClipping() {
        show()
        assertFits("528.00 Hz")
        assertFits("7.83 Hz")
        assertFits("Gain:")
        assertFits("40")
        assertTrue(readoutStacked("528.00 Hz"))
    }

    @Config(qualifiers = "w360dp-h800dp", fontScale = 2.0f)
    @Test fun doubleFontUnlinkedGainLabels() {
        show(baseSettings.copy(linkGain = false), healing.copy(leftGain = 100))
        assertFits("Left:")
        assertFits("Right:")
        assertFits("100")
    }

    @Test fun widestValueFitsInLargeReadout() {
        show(
            baseSettings.copy(freqMode = FreqMode.INDEPENDENT.name, largeReadout = true, decimals = 3),
            SoundState(leftHz = 19_999.999, rightHz = 19_988.888),
        )
        assertFits("19999.999 Hz")
        assertFits("19988.888 Hz")
    }
}
