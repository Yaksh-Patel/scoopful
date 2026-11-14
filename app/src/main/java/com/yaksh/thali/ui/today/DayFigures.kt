package com.yaksh.thali.ui.today

import com.yaksh.thali.Headline
import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.log.Amounts
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What every tracker style shows for a day (chunk 40), worked out once so the styles can't disagree. The picture
 * changes with the style; these words don't, and [words] is what a screen reader hears whatever the style or headline.
 * Past the target nothing turns red: the picture shows full ([fraction] stops at 1) and "over" is plain text.
 */
data class DayFigures(
    /** The big number: kcal eaten, or kcal left (over, past the target); never negative. */
    val big: Double,
    /** The words with it: "of 2,000 kcal", "kcal left of 2,000", "kcal over 2,000". */
    val caption: String,
    /** The other half of the day: "760 left", "240 over", "Right on target", "1,240 eaten". */
    val other: String,
    /** The share of the target eaten, 0 to 1. */
    val fraction: Float,
    /** The share of the target eaten as a whole percentage; past 100 when over. */
    val percent: Int,
    val over: Boolean,
    /** "1,240 of 2,000 kcal, 760 left": the same for every style and headline. */
    val words: String,
)

/** Within half a kcal either way is on target: it's what the rounded figures would show as 0 left. */
fun dayFigures(kcal: Double, target: Int, headline: Headline): DayFigures {
    val left = target - kcal
    val over = left <= -0.5
    val on = !over && left < 0.5
    val t = Amounts.kcal(target.toDouble())
    val rest = when {
        on -> "Right on target"
        over -> "${Amounts.kcal(-left)} over"
        else -> "${Amounts.kcal(left)} left"
    }
    val fraction = if (target > 0) (kcal / target).toFloat().coerceIn(0f, 1f) else 0f
    val percent = if (target > 0) (kcal * 100 / target).roundToInt() else 0
    val words = "${Amounts.kcal(kcal)} of $t kcal, ${rest.replaceFirstChar { it.lowercase() }}"
    return when (headline) {
        Headline.EATEN -> DayFigures(kcal, "of $t kcal", rest, fraction, percent, over, words)
        Headline.LEFT -> DayFigures(
            big = if (on) 0.0 else abs(left),
            caption = if (over) "kcal over $t" else "kcal left of $t",
            other = if (on) rest else "${Amounts.kcal(kcal)} eaten",
            fraction = fraction, percent = percent, over = over, words = words,
        )
    }
}

/**
 * The Bars style's macro lengths: each macro's kcal as a share of the day's target, so all four bars share one scale
 * and the three macros add up to (about) the kcal bar. Each stops at 1.
 */
fun macroBars(total: Nutrients, target: Int): List<Float> =
    listOf(total.proteinG * 4, total.carbG * 4, total.fatG * 9).map { if (target > 0) (it / target).toFloat().coerceIn(0f, 1f) else 0f }

/** A kcal figure as seven-segment digits show it: whole, no thousands comma (DSEG7 has none, nor do calculators). */
fun segments(kcal: Double): String = Amounts.kcal(kcal).replace(",", "")
