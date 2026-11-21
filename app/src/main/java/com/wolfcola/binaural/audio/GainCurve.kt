package com.wolfcola.binaural.audio

import kotlin.math.pow

/** Maps the 0..100 gain slider to linear amplitude: 0 = mute, 1..100 = -60..-3 dBFS. */
object GainCurve {
    const val MIN_DB = -60.0
    const val MAX_DB = -3.0

    fun toLinear(gain: Int): Float {
        val g = gain.coerceIn(0, 100)
        if (g == 0) return 0f
        val db = MIN_DB + (MAX_DB - MIN_DB) * (g - 1) / 99.0
        return 10.0.pow(db / 20.0).toFloat()
    }
}
