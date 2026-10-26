package com.yaksh.thali.log

import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.food.percentages
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class Period(val label: String) { WEEK("Week"), MONTH("Month"), YEAR("Year") }

/** One week, month or year of log days, both ends included. */
data class Span(val period: Period, val start: LocalDate, val end: LocalDate) {

    val days: List<LocalDate> get() = generateSequence(start) { it.plusDays(1) }.takeWhile { it <= end }.toList()

    operator fun contains(day: LocalDate) = day in start..end

    /** [n] periods later (negative: earlier). */
    fun shift(n: Long): Span = when (period) {
        Period.WEEK -> Span(period, start.plusWeeks(n), end.plusWeeks(n))
        Period.MONTH -> of(period, start.plusMonths(n))
        Period.YEAR -> of(period, start.plusYears(n))
    }

    companion object {
        /** The period containing [day]. Weeks start on the locale's first day, as the calendar does. */
        fun of(period: Period, day: LocalDate, firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY): Span = when (period) {
            Period.WEEK -> day.with(TemporalAdjusters.previousOrSame(firstDayOfWeek)).let { Span(period, it, it.plusDays(6)) }
            Period.MONTH -> YearMonth.from(day).let { Span(period, it.atDay(1), it.atEndOfMonth()) }
            Period.YEAR -> Span(period, LocalDate.of(day.year, 1, 1), LocalDate.of(day.year, 12, 31))
        }
    }
}

data class FoodStat(val name: String, val times: Int, val kcal: Double)

/**
 * One bar: a day (week view, and the month grid) or a month (year view, keyed by its first day).
 * [kcal] null = nothing to show (unlogged, or no counted day in that month).
 */
data class Bar(val key: LocalDate, val kcal: Double?, val partial: Boolean, val target: Double)

/** Everything History shows for one [span]. */
data class Trend(
    val span: Span,
    /** Days of the span from the first day ever logged up to today: neither counts as missed. */
    val elapsedDays: Int,
    val loggedDays: Int,
    /** Logged days that count toward averages ([Trends.counts]). */
    val countedDays: Int,
    /** Per counted day; null when no day counts. */
    val average: Nutrients?,
    /** The mean of the counted days' own targets. */
    val target: Double?,
    /** Average kcal per day minus the previous span's; null when either has no counted day. */
    val change: Double?,
    /** Every logged item in the span, partial days included: they were still eaten. */
    val mostLogged: List<FoodStat>,
    val biggestSources: List<FoodStat>,
    val totalKcal: Double,
    /** Share of kcal on counted days, Morning / Afternoon / Evening, adding up to 100. */
    val mealShares: Map<Meal, Int>?,
    /** Average kcal per counted day, by weekday; weekdays with no counted day are absent. */
    val weekdays: Map<DayOfWeek, Double>,
    /** Free sugar per counted day, from the items that have a figure (USDA rows don't). */
    val freeSugar: PartialAverage?,
    /** Fibre (g) per whole day: see [WholeDaysAverage]. None before chunk 28. */
    val fibre: WholeDaysAverage?,
    /** Cholesterol (mg) per whole day; INDB dishes missing their milk or paneer have none. */
    val cholesterol: WholeDaysAverage?,
    /** Ml a day over the span's days with any water logged ([WaterAverage.days]); null when none. */
    val water: WaterAverage?,
    val bars: List<Bar>,
)

/** Water per day, over the [days] it was logged: a day without any is unlogged, not dry. */
data class WaterAverage(val perDayMl: Double, val days: Int)

/**
 * An optional figure per counted day, summed over the items that have one, and the percentage of
 * the counted days' items that do. Null when no day counts or no item has the figure.
 */
data class PartialAverage(val perDay: Double, val knownPercent: Int)

/**
 * An optional figure per day, over only the counted days on which every item had it ([days] of
 * [countedDays]). Unlike free sugar, a missing fibre or cholesterol figure is truly unknown, so a
 * day with one would be undercounted: it's left out instead. Null when no day is whole.
 */
data class WholeDaysAverage(val perDay: Double, val days: Int, val countedDays: Int)

object Trends {
    const val TOP_FOODS = 5

    /**
     * A day counts toward averages when at least 2 of its 3 meals are logged: a day with only
     * breakfast in it is a half-logged day, not a light one. Unlogged days are missing, never zero.
     */
    const val MIN_MEALS = 2

    fun counts(day: List<LogEntry>): Boolean = day.map { it.meal }.distinct().size >= MIN_MEALS

    /**
     * [entries] must cover [span] and the one before it (for [Trend.change]); anything else is
     * ignored. [targetOn] is [TargetHistory.on]. [firstLogged] is [MealLog.firstDay].
     */
    fun of(
        span: Span,
        entries: List<LogEntry>,
        today: LocalDate,
        targetOn: (LocalDate) -> Int,
        firstLogged: LocalDate? = null,
        /** Ml per day ([MealLog.waterRange]); days outside [span] are ignored. */
        water: Map<LocalDate, Double> = emptyMap(),
    ): Trend {
        val byDay = entries.filter { it.day in span }.groupBy { it.day }
        val counted = byDay.filterValues(::counts)
        val countedEntries = counted.values.flatten()
        val dayTotals = counted.mapValues { (_, es) -> Days.total(es) }
        val average = Days.average(dayTotals.map { (d, t) -> DaySummary(d, 0, t) })

        val previous = span.shift(-1)
        val previousAverage = entries.filter { it.day in previous }.groupBy { it.day }.filterValues(::counts)
            .values.map { Days.total(it).kcal }.takeIf { it.isNotEmpty() }?.average()

        val inSpan = byDay.values.flatten()
        val foods = inSpan.groupBy { it.foodCode }.values.map { es ->
            FoodStat(es.maxBy { it.loggedAt }.foodName, es.size, es.sumOf { it.nutrients.kcal })
        }

        fun partial(figure: (Nutrients) -> Double?): PartialAverage? {
            val known = countedEntries.mapNotNull { figure(it.nutrients) }
            if (counted.isEmpty() || known.isEmpty()) return null
            return PartialAverage(known.sum() / counted.size, known.size * 100 / countedEntries.size)
        }

        fun wholeDays(figure: (Nutrients) -> Double?): WholeDaysAverage? {
            val whole = counted.values.filter { es -> es.all { figure(it.nutrients) != null } }
            if (whole.isEmpty()) return null
            return WholeDaysAverage(whole.sumOf { es -> es.sumOf { figure(it.nutrients)!! } } / whole.size, whole.size, counted.size)
        }

        return Trend(
            span = span,
            elapsedDays = maxOf(firstLogged ?: span.start, span.start).let { from ->
                val to = minOf(today, span.end)
                if (to < from) 0 else ChronoUnit.DAYS.between(from, to).toInt() + 1
            },
            loggedDays = byDay.size,
            countedDays = counted.size,
            average = average,
            target = counted.keys.map { targetOn(it).toDouble() }.takeIf { it.isNotEmpty() }?.average(),
            change = average?.let { a -> previousAverage?.let { a.kcal - it } },
            mostLogged = foods.sortedWith(compareByDescending<FoodStat> { it.times }.thenByDescending { it.kcal }).take(TOP_FOODS),
            biggestSources = foods.sortedByDescending { it.kcal }.take(TOP_FOODS),
            totalKcal = inSpan.sumOf { it.nutrients.kcal },
            mealShares = Meal.entries.map { m -> countedEntries.filter { it.meal == m }.sumOf { it.nutrients.kcal } }
                .let(::percentages)?.let { Meal.entries.zip(it).toMap() },
            weekdays = dayTotals.entries.groupBy({ it.key.dayOfWeek }, { it.value.kcal }).mapValues { it.value.average() },
            freeSugar = partial { it.freeSugarG },
            fibre = wholeDays { it.fibreG },
            cholesterol = wholeDays { it.cholesterolMg },
            water = water.filterKeys { it in span }.values.filter { it > 0 }.takeIf { it.isNotEmpty() }
                ?.let { WaterAverage(it.average(), it.size) },
            bars = bars(span, byDay, dayTotals, targetOn),
        )
    }

    private fun bars(
        span: Span,
        byDay: Map<LocalDate, List<LogEntry>>,
        counted: Map<LocalDate, Nutrients>,
        targetOn: (LocalDate) -> Int,
    ): List<Bar> = when (span.period) {
        Period.WEEK, Period.MONTH -> span.days.map { d ->
            Bar(d, byDay[d]?.let { Days.total(it).kcal }, partial = d in byDay && d !in counted, target = targetOn(d).toDouble())
        }
        // A month's bar is its average counted day, against those days' own targets.
        Period.YEAR -> (1..12).map { m ->
            val month = YearMonth.of(span.start.year, m)
            val days = counted.filterKeys { YearMonth.from(it) == month }
            Bar(
                key = month.atDay(1),
                kcal = days.values.map { it.kcal }.takeIf { it.isNotEmpty() }?.average(),
                partial = false,
                target = days.keys.map { targetOn(it).toDouble() }.takeIf { it.isNotEmpty() }?.average()
                    ?: targetOn(month.atEndOfMonth()).toDouble(),
            )
        }
    }
}
