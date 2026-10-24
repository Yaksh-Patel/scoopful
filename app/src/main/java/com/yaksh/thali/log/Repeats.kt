package com.yaksh.thali.log

import java.time.LocalDate
import java.time.LocalDateTime

/** One meal of one day, offered as a tap: "Same as yesterday's lunch". */
data class MealCopy(val from: LocalDate, val meal: Meal, val entries: List<LogEntry>)

/** Logging what was eaten before, again. */
object Repeats {

    /**
     * The meal to offer copying onto [day]: the meal a save would land in now ([Days.loggedAt]),
     * from the day before. [previous] is that day's log, [current] is [day]'s. Null when the meal was
     * empty, or [day] already has every one of its foods in that meal (it's been copied, or eaten again).
     */
    fun mealCopy(day: LocalDate, now: LocalDateTime, previous: List<LogEntry>, current: List<LogEntry>): MealCopy? {
        val meal = Days.meal(Days.loggedAt(day, now).toLocalTime())
        val from = day.minusDays(1)
        val entries = previous.filter { it.day == from && it.meal == meal }.sortedWith(compareBy({ it.loggedAt }, { it.id }))
        if (entries.isEmpty()) return null
        val already = current.filter { it.day == day && it.meal == meal }.map { it.foodCode }.toSet()
        if (entries.all { it.foodCode in already }) return null
        return MealCopy(from, meal, entries)
    }

    /** How the meal reads on its chip: "lunch", since the copy names a meal, not a time of day. */
    fun mealName(meal: Meal) = when (meal) {
        Meal.MORNING -> "breakfast"
        Meal.AFTERNOON -> "lunch"
        Meal.EVENING -> "dinner"
    }
}
