package com.yaksh.thali.remind

import com.yaksh.thali.log.Days
import com.yaksh.thali.log.LogEntry
import com.yaksh.thali.log.Meal
import com.yaksh.thali.log.Repeats
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** One meal's reminder (chunk 32): off by default; at [time], only if that meal has nothing logged. */
data class Reminder(val on: Boolean, val time: LocalTime) {

    fun encode() = "${if (on) 1 else 0},$time"

    companion object {
        /** Late enough that the meal has usually been eaten, early enough to remember it. */
        val DEFAULTS = mapOf(
            Meal.MORNING to Reminder(false, LocalTime.of(10, 30)),
            Meal.AFTERNOON to Reminder(false, LocalTime.of(14, 30)),
            Meal.EVENING to Reminder(false, LocalTime.of(21, 30)),
        )

        fun decode(text: String?, fallback: Reminder): Reminder {
            val parts = text?.split(',') ?: return fallback
            return runCatching { Reminder(parts[0] == "1", LocalTime.parse(parts[1])) }.getOrDefault(fallback)
        }
    }
}

object Reminders {

    /** How long after its time a reminder may still come: the alarm's own window ([ReminderReceiver]). */
    val GRACE: Duration = Duration.ofMinutes(15)

    /**
     * When to arm [time] for, re-armed at [now]: today while it's ahead, or still in its window and not
     * yet fired today ([firedOn]): re-arming in that window (a launch, an update) mustn't skip today's.
     */
    fun nextAt(now: LocalDateTime, time: LocalTime, firedOn: LocalDate? = null): LocalDateTime {
        val today = now.toLocalDate().atTime(time)
        val stillToday = today.isAfter(now) || (firedOn != now.toLocalDate() && now.isBefore(today.plus(GRACE)))
        return if (stillToday) today else today.plusDays(1)
    }

    /**
     * Whether to remind at [at] about [meal]: only when nothing of that meal is logged on that log day.
     * [entries] is the log day's (late-night times belong to the day before, [Days.logDay]).
     */
    fun due(meal: Meal, at: LocalDateTime, entries: List<LogEntry>): Boolean {
        val day: LocalDate = Days.logDay(at)
        return entries.none { it.day == day && it.meal == meal }
    }

    fun title(meal: Meal) = "Nothing logged for ${Repeats.mealName(meal)} yet"

    const val TEXT = "Tap to say or type what you had."
}
