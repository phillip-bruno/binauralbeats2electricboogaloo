package com.wolfcola.binaural.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Accent seeds offered when dynamic color is off (first one matches the mockup). */
val AccentChoices: List<Pair<String, Long>> = listOf(
    "Lavender" to 0xFFB4C5FFL, // mockup
    "Amber" to 0xFFFFC94DL, // mockup slider thumb
    "Teal" to 0xFF7FDBCAL,
    "Rose" to 0xFFFFB3C6L,
    "Green" to 0xFFA8E6A1L,
    "Neutral" to 0xFFE0E0E0L,
)

private fun seededScheme(seed: Color): ColorScheme {
    val black = Color.Black
    fun mix(c: Color, a: Float) = c.copy(alpha = a).compositeOver(black)
    return darkColorScheme(
        primary = seed,
        onPrimary = mix(seed, 0.18f),
        primaryContainer = mix(seed, 0.30f),
        onPrimaryContainer = seed,
        secondary = seed.copy(alpha = 0.85f).compositeOver(Color.White.copy(alpha = 0.1f)),
        onSecondary = mix(seed, 0.18f),
        secondaryContainer = mix(seed, 0.22f),
        onSecondaryContainer = seed,
        tertiary = Color(0xFFFFC94D),
        onTertiary = Color(0xFF3A2A00),
        tertiaryContainer = Color(0xFF574000),
        onTertiaryContainer = Color(0xFFFFE08F),
        outline = Color(0xFF8E9099),
        outlineVariant = Color(0xFF3A3B42),
    )
}

/**
 * True AMOLED: every surface role is #000000 so pixels are off. Hierarchy comes from 1 dp
 * outlines and accent colour, not grey containers. inverseSurface stays dark so snackbars and
 * tooltips never flash light.
 */
fun ColorScheme.toAmoled(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceBright = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color.Black,
    surfaceContainer = Color.Black,
    surfaceContainerHigh = Color.Black,
    surfaceContainerHighest = Color.Black,
    surfaceVariant = Color.Black,
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFF1A1A1A),
    inverseOnSurface = onSurface,
    scrim = Color.Black,
)

/** Softer variant (pure black off): black background with a subtle tinted ladder. */
fun ColorScheme.toDim(): ColorScheme {
    fun tint(a: Float) = primary.copy(alpha = a).compositeOver(Color(0xFF0B0B0D))
    return copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = tint(0.03f),
        surfaceContainer = tint(0.05f),
        surfaceContainerHigh = tint(0.07f),
        surfaceContainerHighest = tint(0.09f),
        surfaceTint = Color.Transparent,
    )
}

val Mono = FontFamily.Monospace

private val AppTypography = Typography().let { t ->
    t.copy(
        displayMedium = t.displayMedium.copy(fontFamily = Mono, fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium),
        displaySmall = t.displaySmall.copy(fontFamily = Mono, fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium),
    )
}

val ReadoutLarge = TextStyle(fontFamily = Mono, fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium, fontSize = 56.sp, lineHeight = 60.sp)

@Composable
fun BinauralTheme(
    dynamicColor: Boolean,
    pureBlack: Boolean,
    accentArgb: Long,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scheme = remember(dynamicColor, pureBlack, accentArgb) {
        val base = if (dynamicColor) dynamicDarkColorScheme(context) else seededScheme(Color(accentArgb))
        if (pureBlack) base.toAmoled() else base.toDim()
    }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        typography = AppTypography,
    ) {
        // Screens draw their own black background instead of using a Surface, so nothing sets
        // LocalContentColor. Without this, unstyled Text falls back to black: invisible on AMOLED.
        CompositionLocalProvider(LocalContentColor provides scheme.onBackground, content = content)
    }
}
