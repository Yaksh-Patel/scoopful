package com.yaksh.thali.log

import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.parse.Sugar
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * One saved item in the user's log.
 *
 * The numbers are a **snapshot** taken at save time: a later food-database correction doesn't
 * rewrite what was logged. [foodCode], [quantity], [unit] and [sugar] are kept so an entry can be
 * recomputed deliberately if that's ever wanted.
 */
data class LogEntry(
    /** 0 until saved. */
    val id: Long = 0,
    /** The log day ([Days.logDay]), fixed when saved. */
    val day: LocalDate,
    val loggedAt: LocalDateTime,
    val foodCode: String,
    /** As shown when saved ([Amounts.foodLabel]). */
    val foodName: String,
    /** The name the parser read ("dal"); the key for remembered choices. */
    val said: String,
    val quantity: Double,
    val unit: String,
    val sugar: Sugar?,
    val grams: Double,
    val nutrients: Nutrients,
    /** The whole sentence the user typed or said. Kept for later parser debugging. */
    val input: String,
) {
    val meal get() = Days.meal(loggedAt.toLocalTime())
}
