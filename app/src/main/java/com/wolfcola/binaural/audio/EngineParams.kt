package com.wolfcola.binaural.audio

/**
 * Immutable snapshot of everything the synth needs, published from the UI thread through a
 * single @Volatile reference so left/right values can never tear.
 *
 * @param leftGain linear amplitude 0..1 (already mapped through [GainCurve]).
 * @param glide true → exact 1.5 s linear frequency ramp (preset change); false → 40 ms smoothing.
 * @param seq monotonically increasing; lets the synth ignore repeats cheaply.
 */
data class EngineParams(
    val leftHz: Double,
    val rightHz: Double,
    val leftGain: Float,
    val rightGain: Float,
    val glide: Boolean = false,
    val seq: Long = 0L,
)
