package com.yaksh.thali.log

import com.yaksh.thali.parse.Sugar

/** A food the user logs often, with the amount they logged it in last time. */
data class RecentFood(val code: String, val name: String, val quantity: Double, val unit: String, val sugar: Sugar?)

/** The search sheet's empty state: the user's usual foods, so a repeat is search → tap → Save. */
object Recents {
    const val WINDOW_DAYS = 30L
    const val LIMIT = 8

    /**
     * Most days logged on first (chai three times on one day shouldn't beat roti every day), then
     * most entries, then most recent. Each keeps its latest entry's name and amount.
     */
    fun rank(entries: List<LogEntry>): List<RecentFood> =
        entries.groupBy { it.foodCode }.values
            .sortedWith(
                compareByDescending<List<LogEntry>> { es -> es.distinctBy { it.day }.size }
                    .thenByDescending { it.size }
                    .thenByDescending { es -> es.maxOf { it.loggedAt } },
            )
            .map { es ->
                val last = es.maxWith(compareBy<LogEntry> { it.loggedAt }.thenBy { it.id })
                RecentFood(last.foodCode, last.foodName, last.quantity, last.unit, last.sugar)
            }
}
