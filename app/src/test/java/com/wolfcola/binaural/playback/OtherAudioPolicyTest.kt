package com.wolfcola.binaural.playback

import com.wolfcola.binaural.data.OtherAudio
import com.wolfcola.binaural.playback.OtherAudioPolicy.Decision
import org.junit.Assert.assertEquals
import org.junit.Test

class OtherAudioPolicyTest {
    private fun d(mode: OtherAudio, call: Boolean, other: Boolean) = OtherAudioPolicy.decide(mode, call, other)

    @Test fun keepPlayingNeverTakesFocusOrDucksAndStopsOnlyForCalls() {
        assertEquals(Decision(holdFocus = false, suppressed = false, duck = false), d(OtherAudio.KEEP, call = false, other = false))
        assertEquals(Decision(holdFocus = false, suppressed = false, duck = false), d(OtherAudio.KEEP, call = false, other = true))
        assertEquals(Decision(holdFocus = false, suppressed = true, duck = false), d(OtherAudio.KEEP, call = true, other = true))
    }

    @Test fun lowerDucksOnlyWhileOtherAudioPlaysAndNotInACall() {
        assertEquals(Decision(holdFocus = false, suppressed = false, duck = false), d(OtherAudio.LOWER, call = false, other = false))
        assertEquals(Decision(holdFocus = false, suppressed = false, duck = true), d(OtherAudio.LOWER, call = false, other = true))
        assertEquals(Decision(holdFocus = false, suppressed = true, duck = false), d(OtherAudio.LOWER, call = true, other = true))
    }

    @Test fun pauseHoldsFocusAndLeavesSuppressionToFocusCallbacks() {
        for (call in listOf(false, true)) for (other in listOf(false, true)) {
            assertEquals(Decision(holdFocus = true, suppressed = false, duck = false), d(OtherAudio.PAUSE, call, other))
        }
    }

    @Test fun defaultModeIsKeepPlaying() {
        assertEquals(OtherAudio.KEEP, com.wolfcola.binaural.data.AppSettings().otherAudioMode)
    }
}
