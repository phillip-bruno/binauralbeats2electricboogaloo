package com.wolfcola.binaural.playback

import com.wolfcola.binaural.data.OtherAudio

/**
 * Pure decision table for "When other audio plays". Kept free of Android types so it is
 * unit-tested on the JVM.
 *
 * - KEEP and LOWER never take audio focus: holding focus is what makes Android pause and fade us
 *   out when an audiobook or music app starts. Calls are detected from the audio mode instead.
 * - PAUSE behaves like a normal music player: it holds focus, and the focus callbacks (which also
 *   cover calls) drive pause and resume.
 */
object OtherAudioPolicy {
    data class Decision(val holdFocus: Boolean, val suppressed: Boolean, val duck: Boolean)

    fun decide(mode: OtherAudio, inCall: Boolean, otherActive: Boolean): Decision = when (mode) {
        OtherAudio.KEEP -> Decision(holdFocus = false, suppressed = inCall, duck = false)
        OtherAudio.LOWER -> Decision(holdFocus = false, suppressed = inCall, duck = otherActive && !inCall)
        OtherAudio.PAUSE -> Decision(holdFocus = true, suppressed = false, duck = false)
    }
}
