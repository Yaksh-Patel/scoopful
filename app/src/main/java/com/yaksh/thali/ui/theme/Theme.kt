package com.yaksh.thali.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yaksh.thali.Appearance
import com.yaksh.thali.CardStyle
import com.yaksh.thali.Corners
import com.yaksh.thali.Density
import com.yaksh.thali.FontChoice
import com.yaksh.thali.Palette
import com.yaksh.thali.SurfaceStyle
import com.yaksh.thali.R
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
    /** Genuine errors only (an invalid number), never "over your calories". The palette's [accentText]: no red (2026-12-22). */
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
    /** Which theme these are for: decoration that differs by theme (shadows, glow strength) reads this. */
    val dark: Boolean,
)

/**
 * The colours for a [Palette] on a [SurfaceStyle], from the generated tables (Palettes.kt, checked by
 * tools/palette_check.py). The macros are the same in every palette, per light/dark; errors use the accent text.
 */
fun thaliColors(palette: Palette, style: SurfaceStyle, high: Boolean): ThaliColors {
    val (surface, raised, edge, ink, ink2) = surfaces(style, high)
    val a = accents(palette, style.dark, high)
    val m = if (style.dark) DARK_MARKS else LIGHT_MARKS
    return ThaliColors(
        surface = surface, surfaceRaised = raised, surfaceEdge = edge, textPrimary = ink, textSecondary = ink2,
        accent = a[0]!!, accentText = a[1]!!, accentFill = a[2]!!, onAccentFill = a[3]!!, accentDim = a[4]!!,
        accentWash = a[5] ?: edge, error = a[1]!!, protein = m[0], carbs = m[1], fat = m[2], dark = style.dark,
    )
}

/** protein, carbs, fat. */
private val DARK_MARKS = listOf(Color(0xFF9085E9), Color(0xFF008300), Color(0xFFD55181))
private val LIGHT_MARKS = listOf(Color(0xFF6250D6), Color(0xFF006300), Color(0xFFD55181))

/** The colours an [Appearance] gives in light or dark; [wallpaper] is the snapped wallpaper palette, if it's matched. */
fun Appearance.colors(dark: Boolean, wallpaper: Palette?): ThaliColors =
    thaliColors(if (matchWallpaper && wallpaper != null) wallpaper else palette, if (dark) this.dark else light, highContrast)

/**
 * UI-PLAN's dark tokens. Macros (chunk 11): worst colour-blind ΔE 13.0, normal vision 19.7,
 * contrast ≥ 3.6:1, OKLCH L .67 / .53 / .62.
 */
val DarkThali = thaliColors(Palette.SAFFRON, SurfaceStyle.DARK, high = false)

/**
 * UI-PLAN's light surface `#FAF8F4`, the rest derived (chunk 11b) and checked with the validator's
 * `contrast()`: text 16.4 / 5.0+ :1, accent marks 3.3+ :1, accent text 4.8+ :1, ring ends 2.3 and
 * 3.7 :1 (ordinal check passes). Raised is darker than the base here, as Material's light
 * containers are. Macros: the light steps of the dark hues with green one step deeper (`#008300`
 * sat at violet's lightness): worst colour-blind ΔE 15.2, normal 25.0, contrast ≥ 3:1 on both
 * surfaces, OKLCH L .53 / .43 / .62.
 */
val LightThali = thaliColors(Palette.SAFFRON, SurfaceStyle.WARM, high = false)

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
    /** An invalid field's words: the same colour Material's isError draws (the accent text, never red). */
    val error: Color @Composable @ReadOnlyComposable get() = LocalThali.current.error
    val protein: Color @Composable @ReadOnlyComposable get() = LocalThali.current.protein
    val carbs: Color @Composable @ReadOnlyComposable get() = LocalThali.current.carbs
    val fat: Color @Composable @ReadOnlyComposable get() = LocalThali.current.fat
    val accentFill: Color @Composable @ReadOnlyComposable get() = LocalThali.current.accentFill
    val onAccentFill: Color @Composable @ReadOnlyComposable get() = LocalThali.current.onAccentFill
    /** For decoration that differs by theme (glow strength, shadows). */
    val dark: Boolean @Composable @ReadOnlyComposable get() = LocalThali.current.dark
    /** The palette Match wallpaper picked, while it's on and the wallpaper has a colour. */
    @Composable @ReadOnlyComposable
    fun wallpaperPalette(): Palette? = LocalWallpaper.current

    /** The whole token set: for a preview drawn in another palette (the Appearance page's swatches). */
    val colors: ThaliColors @Composable @ReadOnlyComposable get() = LocalThali.current

    /** The user's look (chunk 38): corners, cards, buttons, density, font, motion, haptics. */
    val look: Appearance @Composable @ReadOnlyComposable get() = LocalLook.current.appearance
    /** Corner radii for the chosen [Corners]: use these, never a RoundedCornerShape of your own. */
    val shapes: ThaliShapes @Composable @ReadOnlyComposable get() = LocalLook.current.shapes
    val compact: Boolean @Composable @ReadOnlyComposable get() = LocalLook.current.appearance.density == Density.COMPACT

    /** A gap or padding that tightens in Compact: [comfortable] is today's value. */
    @Composable @ReadOnlyComposable
    fun space(comfortable: Dp, compact: Dp): Dp = if (LocalLook.current.appearance.density == Density.COMPACT) compact else comfortable

    /** A filled button: saffron with dark text, in both themes. */
    @Composable
    fun buttonColors(): ButtonColors = LocalThali.current.let {
        ButtonDefaults.buttonColors(containerColor = it.accentFill, contentColor = it.onAccentFill)
    }
}

// Light primary is the text-safe accent: TextButtons, focused fields and labels draw in it.
// [inverseAccent] is the same palette's accentText in the other theme: a snackbar is that theme's surface
// (inverseSurface = textPrimary), so its action reads in that theme's accent text (palette_check: "inverse").
private fun ThaliColors.scheme(dark: Boolean, inverseAccent: Color): ColorScheme {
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
        inversePrimary = inverseAccent,   // snackbar actions only
        // Field borders, a switch's off thumb and outline, the time picker's AM/PM box: UI that has to be seen, so
        // textSecondary (>= 3:1 on every surface, 4.5:1 on the edge a switch track is) in both themes. The edge
        // colour here was ~1.2-1.7:1: dark-mode fields had no visible border and an off switch's thumb vanished.
        outline = textSecondary,
        outlineVariant = surfaceEdge,
        error = error,
        onError = surface,
    )
}


/**
 * Two bundled variable faces (OFL, licences in assets/licenses): **Bricolage Grotesque** for
 * numbers and titles, at a large optical size where it has the most character, and **Plus
 * Jakarta Sans** for everything read. Both have tabular figures, switched on everywhere so a
 * running total doesn't jitter as it counts (UI-PLAN). Fraunces was tried first: no `tnum`.
 */
@OptIn(ExperimentalTextApi::class)
private fun bricolage(weight: Int, opsz: Float) = FontFamily(
    Font(
        R.font.bricolage_grotesque,
        FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.Setting("opsz", opsz)),
    ),
)

@OptIn(ExperimentalTextApi::class)
private fun jakarta(weight: Int) = Font(
    R.font.plus_jakarta_sans,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** The hero number and big stats. */
val DisplayFont = bricolage(720, 96f)
/** Screen and sheet titles, meal names, card numbers. */
val TitleFont = bricolage(640, 36f)
val TextFont = FontFamily(jakarta(400), jakarta(500), jakarta(600), jakarta(700))

private const val FIGURES = "tnum, lnum"

private fun style(family: FontFamily, size: Int, line: Int, weight: Int, tracking: Double = 0.0) = TextStyle(
    fontFamily = family,
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    fontFeatureSettings = FIGURES,
)

private val typography = Typography(
    displayLarge = style(DisplayFont, 64, 68, 720, -1.5),
    displayMedium = style(DisplayFont, 46, 50, 720, -1.0),
    displaySmall = style(DisplayFont, 34, 38, 720, -0.5),
    headlineLarge = style(TitleFont, 32, 38, 640, -0.5),
    headlineMedium = style(TitleFont, 27, 33, 640, -0.3),
    headlineSmall = style(TitleFont, 23, 29, 640, -0.2),
    titleLarge = style(TitleFont, 21, 27, 640, -0.1),
    titleMedium = style(TitleFont, 17, 23, 640),
    titleSmall = style(TextFont, 14, 20, 700),
    bodyLarge = style(TextFont, 16, 23, 500),
    bodyMedium = style(TextFont, 14, 20, 500),
    bodySmall = style(TextFont, 12, 17, 500),
    labelLarge = style(TextFont, 14, 20, 650),
    labelMedium = style(TextFont, 12, 16, 600, 0.1),
    labelSmall = style(TextFont, 11, 15, 600, 0.2),
)

/** Whether [choice] means dark right now. */
@Composable
@ReadOnlyComposable
fun isDark(choice: ThemeChoice): Boolean = when (choice) {
    ThemeChoice.SYSTEM -> isSystemInDarkTheme()
    ThemeChoice.LIGHT -> false
    ThemeChoice.DARK -> true
}

/**
 * Corner radii for one [Corners] choice. Call sites give the radius as designed for Round (today's look);
 * Soft and Sharp scale it down, so one token covers every card, field and sheet. Pills and icon bubbles
 * are the two shapes that change kind rather than size. Marks (dots, ring ends, tracks) stay round.
 */
@Immutable
class ThaliShapes(val corners: Corners) {
    fun radius(round: Dp): Dp = when (corners) {
        Corners.ROUND -> round
        Corners.SOFT -> round * 0.6f
        Corners.SHARP -> round * 0.25f
    }

    /** A card, field or tile drawn at [round] in the Round look. */
    fun r(round: Dp): Shape = RoundedCornerShape(radius(round))

    /** A sheet: rounded on top only. */
    fun top(round: Dp): Shape = radius(round).let { RoundedCornerShape(topStart = it, topEnd = it) }

    private val pillRadius: Dp? = when (corners) {
        Corners.ROUND -> null
        Corners.SOFT -> 14.dp
        Corners.SHARP -> 6.dp
    }

    /** Buttons, chips, the tab bar, the segmented track: a capsule in Round. */
    val pill: Shape = pillRadius?.let { RoundedCornerShape(it) } ?: RoundedCornerShape(50)

    /** A pill inside another, [inset] in from its edge, so the two curves stay concentric. */
    fun pill(inset: Dp): Shape = pillRadius?.let { RoundedCornerShape((it - inset).coerceAtLeast(2.dp)) } ?: RoundedCornerShape(50)

    /** Icon bubbles, round buttons, the + button: a circle in Round. */
    val bubble: Shape = when (corners) {
        Corners.ROUND -> CircleShape
        Corners.SOFT -> RoundedCornerShape(30)
        Corners.SHARP -> RoundedCornerShape(20)
    }
}

@Immutable
private class Look(val appearance: Appearance) {
    val shapes = ThaliShapes(appearance.corners)
}

private val LocalLook = staticCompositionLocalOf { Look(Appearance()) }
private val LocalWallpaper = staticCompositionLocalOf<Palette?> { null }

/** Bricolage for numbers and titles (today's look). */
private val expressive = typography

/** Jakarta everywhere: the display sizes a little bolder so a big number still holds the page. */
private val plain = typography.copy(
    displayLarge = style(TextFont, 64, 68, 760, -2.0),
    displayMedium = style(TextFont, 46, 50, 760, -1.2),
    displaySmall = style(TextFont, 34, 38, 740, -0.6),
    headlineLarge = style(TextFont, 32, 38, 720, -0.6),
    headlineMedium = style(TextFont, 27, 33, 720, -0.4),
    headlineSmall = style(TextFont, 23, 29, 700, -0.2),
    titleLarge = style(TextFont, 21, 27, 700, -0.1),
    titleMedium = style(TextFont, 17, 23, 700),
)

/** DSEG7, seven-segment digits for the Calculator tracker (chunk 40); digits and a minus only, all one width. */
val SegFont = FontFamily(Font(R.font.dseg7_classic_bold))

/** JetBrains Mono, a clock face for the numbers (display sizes); words stay in Jakarta. */
@OptIn(ExperimentalTextApi::class)
private fun mono(weight: Int) = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight))),
)

private val digital = plain.copy(
    displayLarge = style(mono(600), 60, 68, 600, -2.5),
    displayMedium = style(mono(600), 42, 50, 600, -1.5),
    displaySmall = style(mono(600), 31, 38, 600, -0.8),
)

private fun FontChoice.typography() = when (this) {
    FontChoice.EXPRESSIVE -> expressive
    FontChoice.PLAIN -> plain
    FontChoice.DIGITAL -> digital
}

/** Haptics off: every LocalHapticFeedback reader gets this. */
private object NoHaptics : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

@Composable
fun ThaliTheme(dark: Boolean, appearance: Appearance = Appearance(), content: @Composable () -> Unit) {
    val look = remember(appearance) { Look(appearance) }
    val haptics = LocalHapticFeedback.current
    val wallpaper = rememberWallpaperPalette(appearance.matchWallpaper)
    val colors = remember(appearance, dark, wallpaper) { appearance.colors(dark, wallpaper) }
    val scheme = remember(colors, appearance, wallpaper) { colors.scheme(dark, appearance.colors(!dark, wallpaper).accentText) }
    CompositionLocalProvider(
        LocalThali provides colors,
        LocalWallpaper provides wallpaper,
        LocalLook provides look,
        LocalHapticFeedback provides if (appearance.haptics) haptics else NoHaptics,
    ) {
        MaterialTheme(colorScheme = scheme, typography = appearance.font.typography(), content = content)
    }
}

/**
 * [content] drawn in another look's colours, shapes and type (chunk 43): the Looks picker shows each look in itself,
 * whatever the app is wearing now. No wallpaper, no haptics change: a sample, not a theme.
 */
@Composable
fun LookSample(appearance: Appearance, dark: Boolean, content: @Composable () -> Unit) {
    val colors = remember(appearance, dark) { appearance.colors(dark, null) }
    val look = remember(appearance) { Look(appearance) }
    val scheme = remember(colors, appearance) { colors.scheme(dark, appearance.colors(!dark, null).accentText) }
    CompositionLocalProvider(LocalThali provides colors, LocalLook provides look) {
        MaterialTheme(colorScheme = scheme, typography = appearance.font.typography(), content = content)
    }
}

/** Whether a card in this look draws a hairline edge (Raised in dark, Outlined always) and a shadow (Raised in light). */
internal fun CardStyle.hasEdge(dark: Boolean) = this == CardStyle.OUTLINED || (this == CardStyle.RAISED && dark)
internal fun CardStyle.hasShadow(dark: Boolean) = this == CardStyle.RAISED && !dark
