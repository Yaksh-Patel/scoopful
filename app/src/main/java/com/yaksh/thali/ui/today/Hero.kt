package com.yaksh.thali.ui.today

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yaksh.thali.ui.BAR_GAP
import com.yaksh.thali.ui.ringTrack
import com.yaksh.thali.MacroStyle
import com.yaksh.thali.food.Condition
import com.yaksh.thali.food.WatchDay
import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.goal.Goal
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.log.Amounts.plural
import com.yaksh.thali.log.Sitting
import com.yaksh.thali.log.Unknowns
import com.yaksh.thali.ui.CountUp
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.Track
import com.yaksh.thali.ui.theme.Thali
import kotlin.math.cos
import kotlin.math.sin

/**
 * The day at a glance (chunk 40 split it): the tracker slot, in the look's style ([DayTracker]: a ring, a big number,
 * bars or a calculator), then the details under it as the look has them: the macros (tiles, one bar, or not at all;
 * left out when the tracker draws them itself), the protein-goal track, and fibre and cholesterol. One hue, no red
 * past the target in any of them: a full picture and "over" in plain text (UI-PLAN).
 */
@Composable
fun DayHero(
    total: Nutrients,
    targetKcal: Int,
    onTargetTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** The day's own goals; 0 or absent = none. */
    goals: Map<Goal, Int> = emptyMap(),
    unknowns: Unknowns = Unknowns.NONE,
    /** The day's sittings ([com.yaksh.thali.log.Days.sittings]), for the Meal timeline. */
    sittings: List<Sitting> = emptyList(),
    /** What the ticked health conditions add (chunk 45); null when nothing is ticked. */
    watch: Pair<Set<Condition>, WatchDay>? = null,
) {
    val look = Thali.look
    val proteinGoal = goals[Goal.PROTEIN] ?: 0
    ThaliCard(modifier) {
        Column(Modifier.fillMaxWidth().padding(top = Thali.space(22.dp, 14.dp), bottom = Thali.space(20.dp, 14.dp), start = 20.dp, end = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            DayTracker(look.tracker, total, targetKcal, look.headline, onTargetTap = onTargetTap, sittings = sittings, proteinGoal = proteinGoal)
            val rows = buildList<@Composable () -> Unit> {
                if (!look.tracker.macros && look.macros != MacroStyle.HIDDEN) {
                    add { if (look.macros == MacroStyle.BAR) MacroBar(total) else MacroTiles(total) }
                }
                if (proteinGoal > 0 && look.proteinTrack) add { ProteinGoal(total.proteinG, proteinGoal) }
                if (look.extras) add { MoreRow(total, goals, unknowns) }
                // The ticked conditions' figures show whatever the extras switch says: they were asked for by name.
                watch?.let { (conditions, day) -> add { WatchFigures(day, conditions) } }
            }
            rows.forEachIndexed { i, row ->
                // The first row sits a little further from the tracker than the rows from each other.
                Spacer(Modifier.height(if (i == 0) Thali.space(22.dp, 12.dp) else Thali.space(18.dp, 12.dp)))
                row()
            }
        }
    }
}

/**
 * Fibre and cholesterol, under the macros. Plain figures; with a goal, a track in quiet ink and
 * how far there is to go (cholesterol: how much is left under the limit). Items without a figure
 * are left out of the sum and counted underneath, so a partial number never passes as whole.
 */
@Composable
private fun MoreRow(total: Nutrients, goals: Map<Goal, Int>, unknowns: Unknowns) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf(
            Triple(Goal.FIBRE, total.fibreG, unknowns.fibre),
            Triple(Goal.CHOLESTEROL, total.cholesterolMg, unknowns.cholesterol),
        ).forEach { (goal, amount, missing) ->
            // An empty day has nothing unknown: it's 0, like the macros.
            val value = amount ?: 0.0.takeIf { unknowns.items == 0 }
            val shown = when {
                value == null -> Amounts.UNKNOWN
                goal == Goal.FIBRE -> Amounts.fibre(value)
                else -> Amounts.cholesterol(value)
            }
            val target = goals[goal] ?: 0
            val status = if (target > 0 && value != null) goalStatus(goal, value, target) else null
            val note = if (value != null && missing > 0) "${plural(missing, "item")} unknown" else null
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull("${goal.label} ${spokenUnits(shown)}", status?.let(::spokenUnits), note).joinToString(", ")
            }) {
                Text(goal.label, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                Text(shown, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 2.dp))
                if (status != null) {
                    Spacer(Modifier.height(6.dp))
                    Track((value!! / target).toFloat(), Thali.textSecondary)
                    Text(status, style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary, modifier = Modifier.padding(top = 4.dp))
                }
                note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary, modifier = Modifier.padding(top = 2.dp)) }
            }
        }
    }
}

/** "12 g to go" / "Goal met"; for a limit, "120 mg to spare" / "40 mg over": the same quiet ink either way. */
private fun goalStatus(goal: Goal, value: Double, target: Int): String {
    val left = target - value
    val fmt = { x: Double -> if (goal.unit == "mg") Amounts.mg(x) else Amounts.grams(x) }
    return when {
        goal.limit && left >= 0.5 -> "${fmt(left)} ${goal.unit} to spare"
        goal.limit && left <= -0.5 -> "${fmt(-left)} ${goal.unit} over"
        goal.limit -> "Right at the limit"
        left >= 0.5 -> "${fmt(left)} ${goal.unit} to go"
        else -> "Goal met"
    }
}

/**
 * A figure as a screen reader should say it: "12 g" → "12 grams", "40 mg over" → "40 milligrams over", and the
 * unknown dash → "unknown" (read aloud, "–" is just "en dash").
 */
internal fun spokenUnits(text: String): String {
    val words = text.split(" ")
    return words.mapIndexed { i, w ->
        val one = words.getOrNull(i - 1) == "1"
        when (w) {
            "g" -> if (one) "gram" else "grams"
            "mg" -> if (one) "milligram" else "milligrams"
            Amounts.UNKNOWN -> "unknown"
            else -> w
        }
    }.joinToString(" ")
}

/**
 * How wide the number inside a [CalorieRing] of [size] may be: the inner circle's width a little above the centre,
 * where the number sits, so "1,356" at a wide font or 1.3× text stays off the stroke.
 */
fun ringTextWidth(size: Dp, stroke: Dp = 18.dp): Dp = (size - stroke * 2 - 12.dp) * 0.86f

/**
 * The ring. The arc is drawn as a sweep from the dim to the bright saffron with round ends of its
 * own (a sweep gradient's round cap would show the far end's colour at the start), and a glowing
 * dot with a surface ring where it has got to. It fills with a slow spring when the day changes.
 */
@Composable
fun CalorieRing(fraction: Float, size: Dp, modifier: Modifier = Modifier, stroke: Dp = 18.dp, content: @Composable () -> Unit) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(fraction) { anim.animateTo(fraction.coerceIn(0f, 1f), spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessVeryLow)) }
    val track = Thali.surfaceEdge
    val low = Thali.accentDim
    val high = Thali.accent
    val surface = Thali.surfaceRaised
    Box(
        modifier.size(size).drawBehind {
            val w = stroke.toPx()
            val r = (this.size.minDimension - w) / 2 - 6.dp.toPx()
            val c = center
            val arcTopLeft = Offset(c.x - r, c.y - r)
            val arcSize = Size(r * 2, r * 2)
            val f = anim.value
            // The rest of the track, a BAR_GAP of card clear of the arc's round ends.
            ringTrack(track, c, r, w, f, BAR_GAP.toPx())
            if (f <= 0.001f) return@drawBehind
            rotate(-90f, c) {
                drawArc(
                    Brush.sweepGradient(0f to low, f to high, 1f to high, center = c),
                    0f, 360f * f, false, arcTopLeft, arcSize, style = Stroke(w, cap = StrokeCap.Butt),
                )
            }
            // Round ends, each in its own colour.
            fun at(angleDeg: Float) = Offset(c.x + r * cos(Math.toRadians(angleDeg - 90.0)).toFloat(), c.y + r * sin(Math.toRadians(angleDeg - 90.0)).toFloat())
            drawCircle(low, w / 2, at(0f))
            val end = at(360f * f)
            drawCircle(Brush.radialGradient(listOf(high.copy(alpha = 0.45f), Color.Transparent), end, w * 1.6f), w * 1.6f, end)
            drawCircle(high, w / 2, end)
            drawCircle(surface, w / 2 - 4.dp.toPx(), end)
            drawCircle(high, w / 2 - 7.dp.toPx(), end)
        },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * How far the day's protein is towards the goal: one track in protein's colour, the goal and what's
 * left in text. Past the goal it reads "met", in the same quiet ink: not a score.
 */
@Composable
private fun ProteinGoal(grams: Double, goal: Int) {
    val left = goal - grams
    val status = if (left >= 0.5) "${Amounts.grams(left)} g to go" else "Goal met"
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
        contentDescription = "Protein goal ${goal} grams, ${Amounts.grams(grams)} eaten, ${spokenUnits(status)}"
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(Thali.protein, CircleShape))
            Spacer(Modifier.width(6.dp))
            Text("Protein goal · $goal g", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary, modifier = Modifier.weight(1f))
            Text(status, style = MaterialTheme.typography.labelMedium, color = Thali.textPrimary)
        }
        Spacer(Modifier.height(6.dp))
        Track((grams / goal).toFloat().coerceIn(0f, 1f), Thali.protein)
    }
}

/**
 * Protein, carbs, fat: grams counting up, each with its share of the day's energy as a track in
 * its colour. The colour is a mark beside the name, never the text's colour (dataviz).
 */
@Composable
fun MacroTiles(total: Nutrients, modifier: Modifier = Modifier) {
    val split = total.energySplit()
    val macros = listOf(
        Triple("Protein", total.proteinG, Thali.protein),
        Triple("Carbs", total.carbG, Thali.carbs),
        Triple("Fat", total.fatG, Thali.fat),
    )
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        macros.forEachIndexed { i, (label, grams, color) ->
            val share = split?.get(i)
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {
                contentDescription = "$label ${Amounts.grams(grams)} grams" + (share?.let { ", $it percent of energy" } ?: "")
            }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(color, CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text(label, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                }
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 2.dp)) {
                    CountUp(grams, MaterialTheme.typography.titleLarge) { if (it < 0.05) "0" else Amounts.grams(it) }
                    Text(" g", style = MaterialTheme.typography.bodySmall, color = Thali.textSecondary, modifier = Modifier.padding(bottom = 3.dp))
                }
                Spacer(Modifier.height(6.dp))
                Track((share ?: 0) / 100f, color)
                Text(
                    share?.let { "$it% of kcal" } ?: "–",
                    style = MaterialTheme.typography.labelSmall,
                    color = Thali.textSecondary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
