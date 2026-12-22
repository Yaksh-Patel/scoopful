package com.yaksh.thali.log

import com.yaksh.thali.food.Nutrients
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

/** Morning / afternoon / evening, inferred from the time an item was logged. Never asked. */
enum class Meal(val label: String) { MORNING("Morning"), AFTERNOON("Afternoon"), EVENING("Evening") }

object Days {

    /**
     * A log day runs 04:00 to 04:00, so a 1 a.m. snack counts toward the evening it belongs to
     * rather than opening a new day with one item in it.
     */
    const val DAY_START_HOUR = 4L

    fun logDay(at: LocalDateTime): LocalDate = at.minusHours(DAY_START_HOUR).toLocalDate()

    /**
     * When the next log day starts after [now]: the coming 04:00, strictly later, so at 04:00 itself
     * it's tomorrow's. The home-screen widget rolls over then.
     */
    fun nextDayStart(now: LocalDateTime): LocalDateTime = logDay(now).plusDays(1).atTime(DAY_START_HOUR.toInt(), 0)

    /** Whether numbers read for [shown] (null: none yet) are out of date at [now]: the 04:00 roll-over. */
    fun isStale(shown: LocalDate?, now: LocalDateTime): Boolean = shown != logDay(now)

    /** Evening starts at 16:00: 4 p.m. chai and biscuits are evening chai. */
    fun meal(at: LocalTime): Meal = when (at.hour) {
        in DAY_START_HOUR.toInt() until 12 -> Meal.MORNING
        in 12 until 16 -> Meal.AFTERNOON
        else -> Meal.EVENING
    }

    /**
     * When an entry moved to [meal] says it was eaten: a representative time on the same log day.
     * Meals are inferred from time, so moving one is setting the time (lunch logged at 5 p.m.).
     */
    fun timeIn(day: LocalDate, meal: Meal): LocalDateTime = day.atTime(
        when (meal) {
            Meal.MORNING -> LocalTime.of(8, 30)
            Meal.AFTERNOON -> LocalTime.of(13, 30)
            Meal.EVENING -> LocalTime.of(20, 30)
        },
    )

    fun total(entries: List<LogEntry>): Nutrients = entries.fold(Nutrients.ZERO) { acc, e -> acc + e.nutrients }

    /** How many of [entries] have no fibre or cholesterol figure: [total] leaves them out of those sums. */
    fun unknowns(entries: List<LogEntry>) = Unknowns(
        items = entries.size,
        fibre = entries.count { it.nutrients.fibreG == null },
        cholesterol = entries.count { it.nutrients.cholesterolMg == null },
    )

    /**
     * When something saved [now] while looking at [day] was eaten. Today: now. A past day: the same
     * meal's time on that day, so it can't land on another day; the item sheet moves it in one tap.
     */
    fun loggedAt(day: LocalDate, now: LocalDateTime): LocalDateTime =
        if (logDay(now) == day) now else timeIn(day, meal(now.toLocalTime()))

    /** One summary per logged day; days with nothing logged are absent. */
    fun summaries(entries: List<LogEntry>): Map<LocalDate, DaySummary> =
        entries.groupBy { it.day }.mapValues { (day, es) -> DaySummary(day, es.size, total(es)) }

    /** Per logged day, not per calendar day: an unlogged day is missing data, not a day of fasting. */
    fun average(days: Collection<DaySummary>): Nutrients? =
        if (days.isEmpty()) null else days.fold(Nutrients.ZERO) { acc, d -> acc + d.total } * (1.0 / days.size)

    /** A month as calendar cells, whole weeks from [firstDayOfWeek]; null cells pad either end. */
    fun monthGrid(month: YearMonth, firstDayOfWeek: DayOfWeek): List<LocalDate?> {
        val lead = (month.atDay(1).dayOfWeek.value - firstDayOfWeek.value + 7) % 7
        val cells = List<LocalDate?>(lead) { null } + (1..month.lengthOfMonth()).map(month::atDay)
        return cells + List((7 - cells.size % 7) % 7) { null }
    }

    /** Two items logged further apart than this are two sittings (chai at 7, breakfast at 9). */
    const val SITTING_GAP_MINUTES = 45L

    /**
     * The day as sittings, in the order eaten (chunk 41, the Meal timeline): items logged within
     * [SITTING_GAP_MINUTES] of the one before, in the same [Meal], are one sitting. Never across meals, so a
     * sitting always sits inside [byMeal]'s grouping; a day can have one or six.
     */
    fun sittings(entries: List<LogEntry>): List<Sitting> {
        val out = mutableListOf<MutableList<LogEntry>>()
        for (e in entries.sortedBy { it.loggedAt }) {
            val last = out.lastOrNull()?.last()
            if (last != null && last.meal == e.meal && java.time.Duration.between(last.loggedAt, e.loggedAt).toMinutes() <= SITTING_GAP_MINUTES) {
                out.last() += e
            } else {
                out += mutableListOf(e)
            }
        }
        return out.map { es -> Sitting(es.first().meal, es.first().loggedAt.toLocalTime(), es.sumOf { it.nutrients.kcal }, es.size) }
    }

    /** Entries grouped by meal, meals in day order, entries in the order they were logged. */
    fun byMeal(entries: List<LogEntry>): List<Pair<Meal, List<LogEntry>>> =
        entries.sortedBy { it.loggedAt }.groupBy { it.meal }.toSortedMap().toList()
}

/** One sitting of a day ([Days.sittings]): which meal, when it started, its kcal and how many items. */
data class Sitting(val meal: Meal, val at: LocalTime, val kcal: Double, val items: Int)

data class DaySummary(val day: LocalDate, val items: Int, val total: Nutrients)

/** Of [items] logged, how many have no figure for fibre and for cholesterol ([Days.unknowns]). */
data class Unknowns(val items: Int, val fibre: Int, val cholesterol: Int) {
    companion object {
        val NONE = Unknowns(0, 0, 0)
    }
}
