package com.yaksh.thali.ui.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yaksh.thali.Headline
import com.yaksh.thali.Tracker
import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.ui.CountUp
import com.yaksh.thali.ui.LocalReduceMotion
import com.yaksh.thali.ui.Motion
import com.yaksh.thali.ui.Pill
import com.yaksh.thali.ui.Track
import com.yaksh.thali.ui.theme.SegFont
import com.yaksh.thali.ui.theme.Thali
import kotlin.math.roundToInt

/**
 * The tracker slot (chunk 40): the day drawn in the chosen [style], crossfading when it changes. Every style shows
 * [dayFigures] and nothing else, and a screen reader hears its [DayFigures.words] whichever is showing. [small] is the
 * Appearance page's preview size. Tapping the target words opens the target, as the ring always has.
 */
@Composable
fun DayTracker(
    style: Tracker,
    total: Nutrients,
    target: Int,
    headline: Headline,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    onTargetTap: (() -> Unit)? = null,
) {
    val f = dayFigures(total.kcal, target, headline)
    Crossfade(
        style,
        modifier.fillMaxWidth().animateContentSize(Motion.soft()).clearAndSetSemantics {
            contentDescription = f.words
            if (onTargetTap != null) onClick("Change the daily target") { onTargetTap(); true }
        },
        label = "tracker",
    ) { s ->
        when (s) {
            Tracker.RING -> RingTracker(f, small, onTargetTap)
            Tracker.NUMBER -> NumberTracker(f, small, onTargetTap)
            Tracker.BARS -> BarsTracker(f, total, target, small, onTargetTap)
            Tracker.CALCULATOR -> CalculatorTracker(f, total, target, headline, small, onTargetTap)
        }
    }
}

/** The target words, tappable where the target can be changed from here. */
@Composable
private fun Caption(text: String, style: TextStyle, onTap: (() -> Unit)?, modifier: Modifier = Modifier) = Text(
    text, style = style, color = Thali.textSecondary,
    modifier = modifier.then(if (onTap != null) Modifier.clickable(onClick = onTap) else Modifier).padding(4.dp),
)

/**
 * A line of figures measured as the figures themselves: from the top of the digits to the baseline. Text lays out a
 * line the font's full height, and at this size the empty space above the digits and the descender room under them
 * (figures have no descenders) put the words a long way from the number. The glyphs still draw in full.
 */
private fun Modifier.figureBox() = layout { measurable, constraints ->
    val p = measurable.measure(constraints)
    val base = p[FirstBaseline].takeIf { it != AlignmentLine.Unspecified } ?: p.height
    // Digits stand about 0.72 em tall in all three fonts; the font size is the line's em, near enough base / 0.95.
    val top = (base - base * 0.76f).toInt().coerceAtLeast(0)
    layout(p.width, base - top) { p.place(0, -top) }
}

/** Grams as the macro tiles show them: nothing is "0", not "0.0". */
private fun grams(g: Double) = if (g < 0.05) "0" else Amounts.grams(g)

/** "of 2,000 kcal" → "of 2,000", "kcal left of 2,000" → "left of 2,000": the preview's narrower words. */
private fun DayFigures.shortCaption() = caption.removeSuffix(" kcal").removePrefix("kcal ")

/** "760 left" in saffron's wash; past the target the quiet edge colour, never red. */
@Composable
private fun OtherPill(f: DayFigures) =
    if (f.over) Pill(f.other, color = Thali.surfaceEdge, textColor = Thali.textSecondary) else Pill(f.other)

// ---- Ring (today's) ---------------------------------------------------------------------------------------------

@Composable
private fun RingTracker(f: DayFigures, small: Boolean, onTargetTap: (() -> Unit)?) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (small) {
            CalorieRing(fraction = f.fraction, size = 150.dp, stroke = 12.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CountUp(f.big, MaterialTheme.typography.displaySmall, fit = ringTextWidth(150.dp, 12.dp)) { Amounts.kcal(it) }
                    Text(f.shortCaption(), style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                }
            }
        } else {
            val ring = Thali.space(232.dp, 196.dp)
            CalorieRing(fraction = f.fraction, size = ring) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CountUp(f.big, MaterialTheme.typography.displayLarge, fit = ringTextWidth(ring)) { Amounts.kcal(it) }
                    Caption(f.caption, MaterialTheme.typography.bodyMedium, onTargetTap)
                    Spacer(Modifier.height(6.dp))
                    OtherPill(f)
                }
            }
        }
    }
}

// ---- Big number ---------------------------------------------------------------------------------------------------

/**
 * The number and nothing else: a figure as wide as the card allows, the target in words, one hairline that fills,
 * and the rest of the day in plain text. Left-aligned, like a page of type.
 */
@Composable
private fun NumberTracker(f: DayFigures, small: Boolean, onTargetTap: (() -> Unit)?) {
    val type = MaterialTheme.typography
    val huge = if (small) type.displayMedium else type.displayLarge.let { it.copy(fontSize = it.fontSize * 1.45f) }
    Column(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            CountUp(f.big, huge, Modifier.figureBox(), fit = maxWidth) { Amounts.kcal(it) }
        }
        Spacer(Modifier.height(if (small) 6.dp else 12.dp))
        Caption(
            if (small) f.shortCaption() else f.caption,
            if (small) type.labelMedium else type.bodyLarge, onTargetTap,
            // Its 4 dp tap padding pulled back, so the words line up with the number's left edge.
            Modifier.offset(x = (-4).dp),
        )
        Spacer(Modifier.height(if (small) 8.dp else Thali.space(16.dp, 12.dp)))
        Track(f.fraction, Thali.accent, height = if (small) 2.dp else 3.dp)
        Row(Modifier.fillMaxWidth().padding(top = if (small) 6.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(f.other, style = if (small) type.labelMedium else type.titleMedium, modifier = Modifier.weight(1f))
            if (!small) Text("${f.percent}% of target", style = type.labelMedium, color = Thali.textSecondary)
        }
    }
}

// ---- Bars --------------------------------------------------------------------------------------------------------

/**
 * Four bars on one scale, the day's target in kcal: kcal itself, then each macro's kcal, so protein, carbs and fat
 * add up to (about) the kcal bar ([macroBars]). The figure ends each row in ink; the bar's colour says which is which.
 */
@Composable
private fun BarsTracker(f: DayFigures, total: Nutrients, target: Int, small: Boolean, onTargetTap: (() -> Unit)?) {
    val type = MaterialTheme.typography
    val bars = macroBars(total, target)
    val labels = if (small) listOf("kcal", "P", "C", "F") else listOf("kcal", "Protein", "Carbs", "Fat")
    val labelStyle = if (small) type.labelSmall else type.labelMedium
    val valueStyle = if (small) type.labelSmall else type.labelLarge
    val values = listOf("${f.percent}%") + listOf(total.proteinG, total.carbG, total.fatG).map { "${grams(it)} g" }
    val labelWidth = widest(labels, labelStyle)
    val valueWidth = widest(values + "100%", valueStyle)
    val colors = listOf(Thali.accent, Thali.protein, Thali.carbs, Thali.fat)
    Column(Modifier.fillMaxWidth()) {
        if (small) {
            CountUp(f.big, type.displaySmall) { Amounts.kcal(it) }
            Text(f.shortCaption(), style = type.labelMedium, color = Thali.textSecondary)
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                CountUp(f.big, type.displaySmall) { Amounts.kcal(it) }
                Caption(f.caption, type.bodyMedium, onTargetTap, Modifier.padding(start = 4.dp))
                Spacer(Modifier.weight(1f))
                Text(f.other, style = type.labelLarge, modifier = Modifier.padding(bottom = 6.dp))
            }
        }
        Spacer(Modifier.height(if (small) 8.dp else Thali.space(16.dp, 10.dp)))
        val fractions = listOf(f.fraction) + bars
        fractions.forEachIndexed { i, fraction ->
            if (i > 0) Spacer(Modifier.height(if (small) 5.dp else Thali.space(10.dp, 7.dp)))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(labels[i], style = labelStyle, color = Thali.textSecondary, modifier = Modifier.width(labelWidth))
                Spacer(Modifier.width(if (small) 6.dp else 10.dp))
                Track(fraction, colors[i], Modifier.weight(1f), height = if (i == 0) (if (small) 8.dp else 12.dp) else (if (small) 5.dp else 8.dp))
                Text(values[i], style = valueStyle, textAlign = TextAlign.End, modifier = Modifier.width(valueWidth + if (small) 4.dp else 10.dp))
            }
        }
    }
}

/** The width of the widest of [texts] in [style], at the phone's font size, so a column of labels lines up. */
@Composable
private fun widest(texts: List<String>, style: TextStyle): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(texts, style, density) {
        with(density) { texts.maxOf { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width }.toDp() }
    }
}

// ---- Calculator --------------------------------------------------------------------------------------------------

/**
 * The day as a sum on a recessed seven-segment display (DSEG7): `2000 − 1240 =` over the answer, a level meter of
 * twenty segments, and the macros on the memory line. Unlit segments show faintly behind the digits, as on a real
 * display, and the digits roll when the number changes (Calm: they just change). Counting down past the target the
 * answer goes negative, as a calculator would, in the same ink: never red.
 */
@Composable
private fun CalculatorTracker(f: DayFigures, total: Nutrients, target: Int, headline: Headline, small: Boolean, onTargetTap: (() -> Unit)?) {
    val type = MaterialTheme.typography
    val ink = Thali.textPrimary
    val dim = Thali.textSecondary
    val shape = Thali.shapes.r(if (small) 12.dp else 16.dp)
    val shade = if (Thali.dark) Color.Black.copy(alpha = 0.35f) else Color(0xFF5A3A00).copy(alpha = 0.08f)
    val answer = when {
        headline == Headline.EATEN -> segments(total.kcal)
        f.over -> "-" + segments(f.big)
        else -> segments(f.big)
    }
    // The preview's display is a picture of one, sized in dp so a large font can't push it out of its slot;
    // Today's scales with the phone's font like any other text.
    val density = LocalDensity.current
    fun fixed(dp: Float) = with(density) { dp.dp.toSp() }
    val line = if (small) fixed(10f) else 17.sp
    val word = if (small) type.labelSmall.copy(fontSize = fixed(9f), lineHeight = fixed(12f)) else type.labelMedium
    val operator = if (small) word.copy(fontSize = fixed(12f)) else type.titleMedium
    Column(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(Thali.surface, shape)
            .drawBehind {
                // Recessed: a soft shade falling from the top edge, inside the panel.
                drawRect(Brush.verticalGradient(0f to shade, (10.dp.toPx() / size.height) to Color.Transparent))
            }
            .border(1.dp, Thali.surfaceEdge, shape)
            .padding(horizontal = if (small) 10.dp else 16.dp, vertical = if (small) 10.dp else 14.dp),
    ) {
        // The sum: 2000 − 1240 = (counting down), or the target and what's left (counting up).
        Row(
            Modifier.align(Alignment.End).then(if (onTargetTap != null) Modifier.clickable(onClick = onTargetTap) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (headline == Headline.LEFT) {
                Seg(segments(target.toDouble()), line, dim)
                Word(" − ", operator)
                Seg(segments(total.kcal), line, dim)
                Word(" =", operator)
            } else {
                Word("OF ", word)
                Seg(segments(target.toDouble()), line, dim)
                if (!small) {
                    Word(if (f.over) "  OVER " else "  LEFT ", word)
                    Seg(segments(if (f.over) total.kcal - target else target - total.kcal), line, dim)
                }
            }
        }
        // The answer, with every segment of its digits faintly lit behind it.
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = if (small) 2.dp else 4.dp)) {
            val ghost = "8".repeat(maxOf(answer.length, 4))
            val size = segSize(ghost.length, maxWidth, if (small) fixed(34f) else 64.sp)
            val style = TextStyle(fontFamily = SegFont, fontSize = size, lineHeight = size * 1.25f)
            if (f.over && headline == Headline.LEFT) {
                Word("OVER", word, Modifier.align(Alignment.CenterStart))
            }
            Box(Modifier.align(Alignment.CenterEnd)) {
                Text(ghost, style = style, color = ink.copy(alpha = if (Thali.dark) 0.07f else 0.06f), maxLines = 1, softWrap = false)
                RollingDigits(answer, total.kcal, style, ink, Modifier.align(Alignment.CenterEnd))
            }
        }
        Spacer(Modifier.height(if (small) 6.dp else 10.dp))
        LevelMeter(f.fraction, if (small) 5.dp else 8.dp)
        // The memory line: P 48  C 160  F 38, each beside its colour.
        Row(
            Modifier.fillMaxWidth().padding(top = if (small) 8.dp else 12.dp),
            horizontalArrangement = Arrangement.spacedBy(if (small) 5.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(Triple("P", total.proteinG, Thali.protein), Triple("C", total.carbG, Thali.carbs), Triple("F", total.fatG, Thali.fat))
                .forEach { (name, grams, color) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(if (small) 5.dp else 7.dp).background(color, CircleShape))
                        Word(" $name ", word)
                        Seg(grams(grams).replace(",", ""), line, ink)
                    }
                }
            if (!small) {
                Spacer(Modifier.weight(1f))
                Word("g", word)
            }
        }
    }
}

/** Seven-segment digits. DSEG7 draws digits and a minus all one width, so columns of them line up. */
@Composable
private fun Seg(text: String, size: TextUnit, color: Color) =
    Text(text, style = TextStyle(fontFamily = SegFont, fontSize = size), color = color, maxLines = 1, softWrap = false)

/** A word on the display (DSEG7 has no = or ·): the app's small type in quiet ink, as a calculator prints its labels. */
@Composable
private fun Word(text: String, style: TextStyle, modifier: Modifier = Modifier) =
    Text(text, style = style.copy(fontWeight = FontWeight.SemiBold), color = Thali.textSecondary, modifier = modifier, maxLines = 1, softWrap = false)

/** The largest digit size up to [max] at which [digits] DSEG7 digits fit [width] (each digit is 0.816 em wide). */
@Composable
private fun segSize(digits: Int, width: Dp, max: TextUnit): TextUnit {
    val density = LocalDensity.current
    val fits = with(density) { (width.toPx() / (digits * 0.83f)).toSp() }
    return if (fits.value < max.value) fits else max
}

/**
 * Digits that roll: each place slides to its new digit, upwards when the number grows. Places are keyed from the
 * right so units roll into units. With Calm or the phone's Remove animations they just change.
 */
@Composable
private fun RollingDigits(text: String, value: Double, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    if (LocalReduceMotion.current) {
        Text(text, style = style, color = color, modifier = modifier, maxLines = 1, softWrap = false)
        return
    }
    var last by remember { mutableStateOf(value) }
    val up = value >= last
    SideEffect { last = value }
    Row(modifier) {
        text.forEachIndexed { i, ch ->
            key(text.length - i) {
                AnimatedContent(
                    ch,
                    transitionSpec = {
                        val dir = if (up) 1 else -1
                        (slideInVertically(tween(260)) { it * dir } + fadeIn(tween(160))) togetherWith
                            (slideOutVertically(tween(260)) { -it * dir } + fadeOut(tween(160))) using SizeTransform(clip = true)
                    },
                    label = "digit",
                ) { c -> Text(c.toString(), style = style, color = color, maxLines = 1, softWrap = false) }
            }
        }
    }
}

/** Twenty segments lighting up in the accent as the day fills: a calculator's level meter, full past the target. */
@Composable
private fun LevelMeter(fraction: Float, height: Dp) {
    val lit = if (fraction <= 0f) 0 else (fraction * 20).roundToInt().coerceIn(1, 20)
    val on = Thali.accent
    val off = Thali.surfaceEdge
    val shape = Thali.shapes.r(3.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(20) { i ->
            val c by animateColorAsState(if (i < lit) on else off, tween(if (Motion.calm) 0 else 220, delayMillis = if (Motion.calm) 0 else i * 12), label = "segment")
            Box(Modifier.weight(1f).height(height).background(c, shape))
        }
    }
}

// ---- The macros under a tracker: one bar split three ways --------------------------------------------------------

/**
 * Protein, carbs and fat as one bar split by their share of the day's energy, a 2 dp gap between the parts, and a
 * legend under it: name beside its colour, grams and share in ink.
 */
@Composable
fun MacroBar(total: Nutrients, modifier: Modifier = Modifier) {
    val split = total.energySplit()
    val parts = listOf(total.proteinG * 4, total.carbG * 4, total.fatG * 9)
    val sum = parts.sum()
    val shares = parts.map { p -> animateFloatAsState(if (sum > 0) (p / sum).toFloat() else 0f, Motion.soft(), label = "macro").value }
    val colors = listOf(Thali.protein, Thali.carbs, Thali.fat)
    val track = Thali.surfaceEdge
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(10.dp)) {
            val r = size.height / 2
            val gap = 2.dp.toPx()
            clipPath(Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r))) }) {
                if (sum <= 0) {
                    drawRect(track)
                    return@clipPath
                }
                val shown = shares.count { it > 0.001f }
                val room = size.width - gap * (shown - 1).coerceAtLeast(0)
                var x = 0f
                shares.forEachIndexed { i, s ->
                    if (s <= 0.001f) return@forEachIndexed
                    val w = room * s
                    drawRect(colors[i], Offset(x, 0f), Size(w, size.height))
                    x += w + gap
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            listOf("Protein" to total.proteinG, "Carbs" to total.carbG, "Fat" to total.fatG).forEachIndexed { i, (label, grams) ->
                val share = split?.get(i)
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {
                    contentDescription = "$label ${Amounts.grams(grams)} grams" + (share?.let { ", $it percent of energy" } ?: "")
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).background(colors[i], CircleShape))
                        Spacer(Modifier.width(6.dp))
                        Text(label, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                    }
                    Text(
                        "${grams(grams)} g" + (share?.let { " · $it%" } ?: ""),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}
