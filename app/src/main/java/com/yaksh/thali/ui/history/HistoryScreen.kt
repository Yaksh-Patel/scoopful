package com.yaksh.thali.ui.history

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Schedule
import com.yaksh.thali.ui.CountUp
import com.yaksh.thali.ui.RoundButton
import com.yaksh.thali.ui.Segmented
import com.yaksh.thali.ui.SectionTitle
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.Track
import com.yaksh.thali.ui.glow
import com.yaksh.thali.ui.today.MacroTiles
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.yaksh.thali.ui.goals.WeightDialog
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.log.Amounts.plural
import com.yaksh.thali.log.Water
import com.yaksh.thali.log.WholeDaysAverage
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.FoodStat
import com.yaksh.thali.log.Meal
import com.yaksh.thali.log.Period
import com.yaksh.thali.log.Span
import com.yaksh.thali.log.Trend
import com.yaksh.thali.log.Trends
import com.yaksh.thali.ui.theme.Thali
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.abs

/**
 * UI-PLAN screen 3, grown into History: a week, month or year, then what it adds up to. Averages
 * are over counted days only (two meals or more) and say how many were left out. No red, no green,
 * no streaks, no pass/fail counts: a quiet day is a shorter bar, not a failure.
 */
@Composable
fun HistoryScreen(onDay: (LocalDate) -> Unit, vm: HistoryViewModel = viewModel()) {
    val trend by vm.trend.collectAsStateWithLifecycle()
    val weight by vm.weight.collectAsStateWithLifecycle()
    val weights by vm.weights.collectAsStateWithLifecycle()
    var weighing by remember { mutableStateOf<Weighing?>(null) }
    val span = trend.span
    val today = Days.logDay(LocalDateTime.now())

    // Insets outside the scroll, so content doesn't scroll under the status bar.
    Column(
        Modifier.fillMaxSize().glow(Thali.accent, if (Thali.dark) 0.12f else 0.18f).windowInsetsPadding(WindowInsets.statusBars)
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 2.dp)) {
                Text("History", style = MaterialTheme.typography.headlineMedium)
                AnimatedContent(title(span, today), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "range") { t ->
                    Text(t, style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary)
                }
            }
            RoundButton(Icons.Rounded.ChevronLeft, "Previous ${span.period.label.lowercase()}", vm::previous)
            Spacer(Modifier.width(8.dp))
            RoundButton(Icons.Rounded.ChevronRight, "Next ${span.period.label.lowercase()}", vm::next, enabled = vm.canGoNext(span))
        }
        Segmented(Period.entries, span.period, { it.label }, vm::show, Modifier.padding(top = 18.dp))
        Spacer(Modifier.height(16.dp))
        ThaliCard { Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 16.dp)) {
        when (span.period) {
            Period.WEEK -> BarChart(
                trend.bars, today, key = span,
                axisLabel = { it.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()) },
                caption = { b -> dayCaption(b.key, b.kcal, b.partial, b.target) },
                openLabel = "Open day",
                onOpen = onDay,
            )
            Period.MONTH -> MonthGrid(span, trend.bars, today, onDay)
            Period.YEAR -> BarChart(
                trend.bars, today, key = span,
                axisLabel = { it.month.getDisplayName(TextStyle.NARROW, Locale.getDefault()) },
                caption = { b ->
                    val m = b.key.format(DateTimeFormatter.ofPattern("MMMM"))
                    b.kcal?.let { "$m · ${Amounts.kcal(it)} kcal a day · target ${Amounts.kcal(b.target)}" } ?: "$m · no full days"
                },
                openLabel = "Open month",
                onOpen = vm::openMonth,
            )
        }
        } }
        SectionTitle("Average day", icon = Icons.Rounded.Insights)
        Summary(trend)
        SectionTitle("Weight", icon = Icons.Rounded.MonitorWeight)
        WeightCard(
            weight, span.period, inSpan(span), key = span,
            onLog = { weighing = Weighing(today, weights.lastOrNull()?.kg, existing = weights.lastOrNull()?.day == today) },
            onEdit = { p -> weighing = Weighing(p.day, p.kg, existing = true) },
        )
        if (trend.loggedDays > 0) {
            SectionTitle("What you ate", icon = Icons.Rounded.RestaurantMenu)
            Foods(trend)
        }
        if (trend.average != null) {
            SectionTitle("When", icon = Icons.Rounded.Schedule)
            Patterns(trend)
        }
        Spacer(Modifier.height(12.dp))
    }

    weighing?.let { w ->
        WeightDialog(
            dayLabel = if (w.day == today) "today" else w.day.format(DateTimeFormatter.ofPattern("EEE d MMM")),
            current = w.kg,
            onSave = { kg -> vm.setWeight(w.day, kg); weighing = null },
            onRemove = if (w.existing) ({ vm.deleteWeight(w.day); weighing = null }) else null,
            onCancel = { weighing = null },
        )
    }
}

/** The weight dialog open on [day], starting from [kg]; [existing]: that day has a weigh-in to remove. */
private data class Weighing(val day: LocalDate, val kg: Double?, val existing: Boolean)

private fun title(span: Span, today: LocalDate): String = when (span.period) {
    Period.WEEK -> {
        val sameMonth = span.start.month == span.end.month
        val range = span.start.format(DateTimeFormatter.ofPattern(if (sameMonth) "d" else "d MMM")) + "–" +
            span.end.format(DateTimeFormatter.ofPattern("d MMM"))
        if (today in span) "This week · $range" else range
    }
    Period.MONTH -> span.start.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
    Period.YEAR -> span.start.year.toString()
}

private fun dayCaption(day: LocalDate, kcal: Double?, partial: Boolean, target: Double): String {
    val date = day.format(DateTimeFormatter.ofPattern("EEE d MMM"))
    return when {
        kcal == null -> "$date · nothing logged"
        else -> "$date · ${Amounts.kcal(kcal)} of ${Amounts.kcal(target)} kcal" + if (partial) " · partial day" else ""
    }
}

private fun inSpan(span: Span) = when (span.period) {
    Period.WEEK -> if (span.end >= Days.logDay(LocalDateTime.now())) "this week" else "in the week of " + span.start.format(DateTimeFormatter.ofPattern("d MMM"))
    Period.MONTH -> "in " + span.start.format(DateTimeFormatter.ofPattern("MMMM"))
    Period.YEAR -> "in ${span.start.year}"
}

/**
 * The headline: the average counted day against its target, then the days behind it as one bar
 * (counted / partial / not logged), then how it moved and free sugar as two small stats.
 */
@Composable
private fun Summary(t: Trend) = Card {
    val average = t.average
    if (average == null) {
        Text(
            if (t.loggedDays == 0) "Nothing logged ${inSpan(t.span)}."
            else "No full days yet. A day counts once it has ${Trends.MIN_MEALS} meals.",
            style = MaterialTheme.typography.bodyMedium,
            color = Thali.textSecondary,
        )
    } else {
        Row(verticalAlignment = Alignment.Bottom) {
            CountUp(average.kcal, MaterialTheme.typography.displayMedium) { Amounts.kcal(it) }
            Text(
                " kcal" + (t.target?.let { " of ${Amounts.kcal(it)}" } ?: ""),
                style = MaterialTheme.typography.bodyMedium,
                color = Thali.textSecondary,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
    }
    if (t.elapsedDays > 0) {
        Spacer(Modifier.height(14.dp))
        DaysBar(t)
    }
    if (average == null) return@Card

    val stats = listOfNotNull(
        t.change?.let { c ->
            val vs = "vs last ${t.span.period.label.lowercase()}"
            when {
                c >= 0.5 -> "↑ ${Amounts.kcal(c)}" to vs
                c <= -0.5 -> "↓ ${Amounts.kcal(abs(c))}" to vs
                else -> "Same" to vs
            }
        },
        t.freeSugar?.let { "${Amounts.grams(it.perDay)} g" to "free sugar · ${it.knownPercent}% known" },
        t.fibre?.let { "${Amounts.grams(it.perDay)} g" to "fibre · ${wholeDays(it)}" },
        t.cholesterol?.let { "${Amounts.mg(it.perDay)} mg" to "cholesterol · ${wholeDays(it)}" },
        t.water?.let { Water.litres(it.perDayMl) to "water · ${plural(it.days, "day")}" },
    )
    // Two to a row: four side by side don't fit their labels.
    stats.chunked(2).forEachIndexed { i, pair ->
        Spacer(Modifier.height(if (i == 0) 16.dp else 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { (value, label) ->
                Column(Modifier.weight(1f).background(Thali.surfaceEdge, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text(value, style = MaterialTheme.typography.titleLarge)
                    Text(label, style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    Spacer(Modifier.height(20.dp))
    MacroTiles(average)
}

/** "20 days", or "3 of 20 days" when some counted days had an item without the figure. */
private fun wholeDays(a: WholeDaysAverage) =
    if (a.days == a.countedDays) plural(a.days, "day") else "${a.days} of ${plural(a.countedDays, "day")}"

/**
 * The days behind the average, as one bar: counted, partial (left out), not logged. Proportional,
 * so a week and a year read the same way; the counts sit beside swatches, so colour is never alone.
 */
@Composable
private fun DaysBar(t: Trend) {
    val partial = t.loggedDays - t.countedDays
    val missing = (t.elapsedDays - t.loggedDays).coerceAtLeast(0)
    val parts = listOf(
        Triple(t.countedDays, Thali.accent, "counted"),
        Triple(partial, Thali.accentDim, "partial"),
        Triple(missing, Thali.textSecondary.copy(alpha = 0.25f), "not logged"),
    )
    val description = parts.joinToString(", ") { (n, _, label) -> "$n $label" } + " of ${plural(t.elapsedDays, "day")}"
    Column(Modifier.clearAndSetSemantics { contentDescription = description }) {
        // Rounded outer ends only; 2 dp of surface between segments, as in the macro bar.
        Row(
            Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            parts.forEach { (n, color, _) ->
                if (n > 0) Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(color))
            }
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            parts.forEach { (n, color, label) ->
                if (n > 0 || label == "counted") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).background(color, RoundedCornerShape(2.dp)))
                        Text("  $n $label", style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun Foods(t: Trend) = Card {
    Text("Most logged", style = MaterialTheme.typography.labelLarge, color = Thali.textSecondary)
    t.mostLogged.forEachIndexed { i, f -> FoodRow(i + 1, f.name, "×${f.times}") }
    Spacer(Modifier.height(18.dp))
    Text("Biggest sources of kcal", style = MaterialTheme.typography.labelLarge, color = Thali.textSecondary)
    t.biggestSources.forEachIndexed { i, f -> FoodRow(i + 1, f.name, sourceNote(f, t.totalKcal)) }
}

private fun sourceNote(f: FoodStat, total: Double): String {
    val share = if (total > 0) (f.kcal * 100 / total).let { if (it < 1) "<1" else "%.0f".format(it) } else "0"
    return "${Amounts.kcal(f.kcal)} kcal · $share%"
}

@Composable
private fun FoodRow(rank: Int, name: String, note: String) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).background(if (rank == 1) Thali.accentWash else Thali.surfaceEdge, CircleShape), contentAlignment = Alignment.Center) {
            Text("$rank", style = MaterialTheme.typography.labelMedium, color = if (rank == 1) Thali.accentText else Thali.textSecondary)
        }
        Spacer(Modifier.width(12.dp))
        Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(note, style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary, modifier = Modifier.padding(start = 12.dp))
    }
}

/** When the energy comes: by meal, and (month and year) by weekday. */
@Composable
private fun Patterns(t: Trend) = Card {
    Text("By meal", style = MaterialTheme.typography.labelLarge, color = Thali.textSecondary)
    Meal.entries.forEach { m ->
        val share = t.mealShares?.get(m) ?: 0
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(m.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(92.dp))
            Track(share / 100f, Thali.accent, Modifier.weight(1f), height = 8.dp)
            Text("$share%", style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End, modifier = Modifier.width(52.dp))
        }
    }
    if (t.span.period != Period.WEEK) {
        Spacer(Modifier.height(16.dp))
        Text("Average by weekday", style = MaterialTheme.typography.labelLarge, color = Thali.textSecondary)
        val first = WeekFields.of(Locale.getDefault()).firstDayOfWeek
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            (0L until 7L).map { first.plus(it) }.forEach { d: DayOfWeek ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        t.weekdays[d]?.let { Amounts.kcal(it) } ?: "–",
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                    )
                    Text(d.getDisplayName(TextStyle.SHORT, Locale.getDefault()), style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) = ThaliCard {
    Column(Modifier.padding(18.dp)) { content() }
}
