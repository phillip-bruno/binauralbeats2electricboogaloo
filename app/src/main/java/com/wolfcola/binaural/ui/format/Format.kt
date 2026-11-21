package com.wolfcola.binaural.ui.format

import java.util.Locale

/** Readouts always use '.' (matches the mockup "55.96Hz") regardless of locale. */
fun formatHz(hz: Double, decimals: Int): String =
    String.format(Locale.ROOT, "%.${decimals.coerceIn(0, 3)}f", hz)

/** Accepts both "," and "." as decimal separators; returns null if not a finite number. */
fun parseHz(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

/** Round to the nearest multiple of [step] (avoids 0.1 + 0.2 artifacts accumulating). */
fun snap(value: Double, step: Double): Double =
    if (step <= 0) value else Math.round(value / step) * step
