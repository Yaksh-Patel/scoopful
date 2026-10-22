package com.yaksh.thali.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.yaksh.thali.ThemeChoice

/**
 * UI-PLAN.md colour tokens, one set per theme. Read them through [Thali] inside composition; code
 * that draws later (drawBehind, Canvas) reads them first, outside the lambda. No dynamic colour.
 *
 * Three saffron roles because saffron `#FFA424` is ~1.9:1 on the light surface: fine as a fill,
 * not as text or a thin mark. In dark they're all the same saffron.
 */
@Immutable
data class ThaliColors(
    val surface: Color,
    /** Cards, sheets. */
    val surfaceRaised: Color,
    /** Hairlines, dividers, unselected chip fills. */
    val surfaceEdge: Color,
    val textPrimary: Color,
    /** Labels, units, secondary numbers: ≥ 4.5:1 on every surface and on [surfaceEdge]. */
    val textSecondary: Color,
    /** Thin marks: rings, bars, borders, icons, cursor. ≥ 3:1 on every surface. */
    val accent: Color,
    /** Accent-coloured text: ≥ 4.5:1 on every surface and on [accentWash]. */
    val accentText: Color,
    /** Filled buttons: saffron itself in both themes, with [onAccentFill] text on it. */
    val accentFill: Color,
    val onAccentFill: Color,
    /** The quiet end of the calendar ring ([accentDim] → [accent] as more of the target is eaten). */
    val accentDim: Color,
    /** Accent-tinted fill behind selected chips. */
    val accentWash: Color,
    /** Genuine errors only. Never "over your calories". */
    val error: Color,
    /**
     * Macro identity: protein, carbs, fat, picked with the dataviz skill's validator, not by eye
     * (all pairs, on [surface] and [surfaceRaised]). Lightness differs too, so the strip still
     * parses in greyscale. No orange or yellow: saffron means the accent, not a macro. Marks only:
     * text next to them stays in text colours.
     */
    val protein: Color,
    val carbs: Color,
    val fat: Color,
)

/**
 * UI-PLAN's dark tokens. Macros (chunk 11): worst colour-blind ΔE 13.0, normal vision 19.7,
 * contrast ≥ 3.6:1, OKLCH L .67 / .53 / .62.
 */
val DarkThali = ThaliColors(
    surface = Color(0xFF0B0B0D),
    surfaceRaised = Color(0xFF16161A),
    surfaceEdge = Color(0xFF26262C),
    textPrimary = Color(0xFFF2F0EC),
    textSecondary = Color(0xFF9A9790),
    accent = Color(0xFFFFA424),
    accentText = Color(0xFFFFA424),
    accentFill = Color(0xFFFFA424),
    onAccentFill = Color(0xFF0B0B0D),
    accentDim = Color(0xFFC97A12),
    accentWash = Color(0xFF2A1E0C),
    error = Color(0xFFFF6B6B),
    protein = Color(0xFF9085E9),
    carbs = Color(0xFF008300),
    fat = Color(0xFFD55181),
)

/**
 * UI-PLAN's light surface `#FAF8F4`, the rest derived (chunk 11b) and checked with the validator's
 * `contrast()`: text 16.4 / 5.0+ :1, accent marks 3.3+ :1, accent text 4.8+ :1, ring ends 2.3 and
 * 3.7 :1 (ordinal check passes). Raised is darker than the base here, as Material's light
 * containers are. Macros: the light steps of the dark hues with green one step deeper (`#008300`
 * sat at violet's lightness): worst colour-blind ΔE 15.2, normal 25.0, contrast ≥ 3:1 on both
 * surfaces, OKLCH L .53 / .43 / .62.
 */
val LightThali = ThaliColors(
    surface = Color(0xFFFAF8F4),
    surfaceRaised = Color(0xFFF1EDE6),
    surfaceEdge = Color(0xFFE6E1D8),
    textPrimary = Color(0xFF1C1A17),
    textSecondary = Color(0xFF625D55),
    accent = Color(0xFFB06900),
    accentText = Color(0xFF8F5200),
    accentFill = Color(0xFFFFA424),
    onAccentFill = Color(0xFF1C1A17),
    accentDim = Color(0xFFE08C00),
    accentWash = Color(0xFFFBE7C6),
    error = Color(0xFFB3261E),
    protein = Color(0xFF6250D6),
    carbs = Color(0xFF006300),
    fat = Color(0xFFD55181),
)

private val LocalThali = staticCompositionLocalOf { DarkThali }

/** The current theme's tokens. Composable reads, so they can't be used inside draw lambdas. */
object Thali {
    val surface: Color @Composable @ReadOnlyComposable get() = LocalThali.current.surface
    val surfaceRaised: Color @Composable @ReadOnlyComposable get() = LocalThali.current.surfaceRaised
    val surfaceEdge: Color @Composable @ReadOnlyComposable get() = LocalThali.current.surfaceEdge
    val textPrimary: Color @Composable @ReadOnlyComposable get() = LocalThali.current.textPrimary
    val textSecondary: Color @Composable @ReadOnlyComposable get() = LocalThali.current.textSecondary
    val accent: Color @Composable @ReadOnlyComposable get() = LocalThali.current.accent
    val accentText: Color @Composable @ReadOnlyComposable get() = LocalThali.current.accentText
    val accentDim: Color @Composable @ReadOnlyComposable get() = LocalThali.current.accentDim
    val accentWash: Color @Composable @ReadOnlyComposable get() = LocalThali.current.accentWash
    val protein: Color @Composable @ReadOnlyComposable get() = LocalThali.current.protein
    val carbs: Color @Composable @ReadOnlyComposable get() = LocalThali.current.carbs
    val fat: Color @Composable @ReadOnlyComposable get() = LocalThali.current.fat

    /** A filled button: saffron with dark text, in both themes. */
    @Composable
    fun buttonColors(): ButtonColors = LocalThali.current.let {
        ButtonDefaults.buttonColors(containerColor = it.accentFill, contentColor = it.onAccentFill)
    }
}

// Light primary is the text-safe accent: TextButtons, focused fields and labels draw in it.
private fun ThaliColors.scheme(dark: Boolean): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accentText,
        onPrimary = surface,
        primaryContainer = accentWash,
        onPrimaryContainer = accentText,
        secondary = accentDim,
        onSecondary = surface,
        background = surface,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        // Material derives a surfaceRaised Surface's text colour from this pair, i.e. secondary grey:
        // Surfaces in surfaceRaised set contentColor = textPrimary themselves.
        surfaceVariant = surfaceRaised,
        onSurfaceVariant = textSecondary,
        surfaceContainerLowest = surface,
        surfaceContainerLow = surfaceRaised,
        surfaceContainer = surfaceRaised,
        surfaceContainerHigh = surfaceRaised,
        surfaceContainerHighest = surfaceEdge,
        inverseSurface = textPrimary,
        inverseOnSurface = surface,
        inversePrimary = if (dark) LightThali.accentText else DarkThali.accentText,
        outline = if (dark) surfaceEdge else textSecondary,
        outlineVariant = surfaceEdge,
        error = error,
        onError = surface,
    )
}

private val darkScheme = DarkThali.scheme(dark = true)
private val lightScheme = LightThali.scheme(dark = false)

/**
 * Tabular lining figures everywhere, so a running total doesn't jitter as it changes (UI-PLAN).
 * The system sans for now; a bundled geometric face is chunk 12 polish if it earns its weight.
 */
private val typography = Typography().run {
    fun TextStyle.tnum() = copy(fontFeatureSettings = "tnum, lnum")
    Typography(
        displayLarge = displayLarge.tnum(), displayMedium = displayMedium.tnum(), displaySmall = displaySmall.tnum(),
        headlineLarge = headlineLarge.tnum(), headlineMedium = headlineMedium.tnum(), headlineSmall = headlineSmall.tnum(),
        titleLarge = titleLarge.tnum(), titleMedium = titleMedium.tnum(), titleSmall = titleSmall.tnum(),
        bodyLarge = bodyLarge.tnum(), bodyMedium = bodyMedium.tnum(), bodySmall = bodySmall.tnum(),
        labelLarge = labelLarge.tnum(), labelMedium = labelMedium.tnum(), labelSmall = labelSmall.tnum(),
    )
}

/** Whether [choice] means dark right now. */
@Composable
@ReadOnlyComposable
fun isDark(choice: ThemeChoice): Boolean = when (choice) {
    ThemeChoice.SYSTEM -> isSystemInDarkTheme()
    ThemeChoice.LIGHT -> false
    ThemeChoice.DARK -> true
}

@Composable
fun ThaliTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalThali provides if (dark) DarkThali else LightThali) {
        MaterialTheme(colorScheme = if (dark) darkScheme else lightScheme, typography = typography, content = content)
    }
}
