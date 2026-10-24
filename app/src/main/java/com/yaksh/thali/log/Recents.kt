package com.yaksh.thali.log

import com.yaksh.thali.parse.Sugar

/** A food the user logs often, with the amount they logged it in last time. */
data class RecentFood(val code: String, val name: String, val quantity: Double, val unit: String, val sugar: Sugar?)

/**
 * The user's usual foods: the search sheet's empty state, so a repeat is search → tap → Save, and
 * the chips on Today ([usuals]), so it's one tap.
 */
object Recents {
    const val WINDOW_DAYS = 30L
    const val LIMIT = 8

    /** Chips on Today: few enough to scan in one glance. */
    const val USUALS = 6

    /**
     * Today's chips: usual foods for [meal] first (chai in the morning, roti at lunch), then the
     * user's usual foods at any time, each once.
     */
    fun usuals(entries: List<LogEntry>, meal: Meal, limit: Int = USUALS): List<RecentFood> =
        (rank(entries.filter { it.meal == meal }) + rank(entries)).distinctBy { it.code }.take(limit)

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
