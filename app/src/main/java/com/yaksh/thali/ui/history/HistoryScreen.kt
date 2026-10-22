package com.yaksh.thali.ui.history

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.FoodStat
import com.yaksh.thali.log.Meal
import com.yaksh.thali.log.Period
import com.yaksh.thali.log.Span
import com.yaksh.thali.log.Trend
import com.yaksh.thali.log.Trends
import com.yaksh.thali.ui.Choice
import com.yaksh.thali.ui.MacroStrip
import com.yaksh.thali.ui.ThaliIcons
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
    val span = trend.span
    val today = Days.logDay(LocalDateTime.now())

    // Insets outside the scroll, so content doesn't scroll under the status bar.
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title(span, today), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 4.dp))
            IconButton(onClick = vm::previous) { Icon(ThaliIcons.Previous, contentDescription = "Previous ${span.period.label.lowercase()}") }
            IconButton(onClick = vm::next, enabled = vm.canGoNext(span)) {
                Icon(ThaliIcons.Next, contentDescription = "Next ${span.period.label.lowercase()}")
            }
        }
        Row(Modifier.padding(start = 4.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Period.entries.forEach { p -> Choice(selected = p == span.period, label = p.label, note = null) { vm.show(p) } }
        }
        Spacer(Modifier.height(16.dp))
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
        Spacer(Modifier.height(20.dp))
        Summary(trend)
        if (trend.loggedDays > 0) {
            Spacer(Modifier.height(12.dp))
            Foods(trend)
        }
        if (trend.average != null) {
            Spacer(Modifier.height(12.dp))
            Patterns(trend)
        }
    }
}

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
    Period.WEEK -> "this week"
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
    Text("Average day", style = MaterialTheme.typography.labelLarge, color = Thali.textSecondary)
    Spacer(Modifier.height(4.dp))
    if (average == null) {
        Text(
            if (t.loggedDays == 0) "Nothing logged ${inSpan(t.span)}."
            else "No full days yet. A day counts once it has ${Trends.MIN_MEALS} meals.",
            style = MaterialTheme.typography.bodyMedium,
            color = Thali.textSecondary,
        )
    } else {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(Amounts.kcal(average.kcal), style = MaterialTheme.typography.headlineMedium)
            Text(
                " kcal" + (t.target?.let { " of ${Amounts.kcal(it)}" } ?: ""),
                style = MaterialTheme.typography.bodyMedium,
                color = Thali.textSecondary,
                modifier = Modifier.padding(bottom = 4.dp),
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
        t.freeSugarG?.let { g -> "${Amounts.grams(g)} g" to "free sugar · ${t.sugarKnownPercent}% known" },
    )
    if (stats.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            stats.forEach { (value, label) ->
                Column {
                    Text(value, style = MaterialTheme.typography.titleSmall)
                    Text(label, style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    MacroStrip(average)
}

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
    t.mostLogged.forEach { f -> FoodRow(f.name, "×${f.times}") }
    Spacer(Modifier.height(14.dp))
    Text("Biggest sources of kcal", style = MaterialTheme.typography.labelLarge, color = Thali.textSecondary)
    t.biggestSources.forEach { f -> FoodRow(f.name, sourceNote(f, t.totalKcal)) }
}

private fun sourceNote(f: FoodStat, total: Double): String {
    val share = if (total > 0) (f.kcal * 100 / total).let { if (it < 1) "<1" else "%.0f".format(it) } else "0"
    return "${Amounts.kcal(f.kcal)} kcal · $share%"
}

@Composable
private fun FoodRow(name: String, note: String) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(note, style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary, modifier = Modifier.padding(start = 12.dp))
    }
}

/** When the energy comes: by meal, and (month and year) by weekday. */
@Composable
private fun Patterns(t: Trend) = Card {
    Text("By meal", style = MaterialTheme.typography.labelLarge, color = Thali.textSecondary)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Meal.entries.forEach { m ->
            Column(Modifier.weight(1f)) {
                Text("${t.mealShares?.get(m) ?: 0}%", style = MaterialTheme.typography.titleSmall)
                Text(m.label, style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
            }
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
private fun Card(content: @Composable () -> Unit) = Surface(
    color = Thali.surfaceRaised,
    contentColor = Thali.textPrimary,
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth(),
) {
    Column(Modifier.padding(16.dp)) { content() }
}

private fun plural(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"
