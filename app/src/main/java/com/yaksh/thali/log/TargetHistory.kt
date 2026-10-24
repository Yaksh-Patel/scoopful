package com.yaksh.thali.log

import java.time.LocalDate
import java.util.TreeMap

/**
 * A daily goal (the kcal target, the protein goal) as it was on each day, so a past day is
 * measured against the goal it had, not today's. A record holds from its day until the next one;
 * days before the first record use the first. Stored as text in Settings ("2026-10-22=1800,…").
 */
class TargetHistory private constructor(private val records: TreeMap<LocalDate, Int>, private val fallback: Int) {

    fun on(day: LocalDate): Int = (records.floorEntry(day) ?: records.firstEntry())?.value ?: fallback

    /** The target changed on [day]. A second change the same day replaces the first. */
    fun with(day: LocalDate, kcal: Int) = TargetHistory(TreeMap(records).apply { put(day, kcal) }, kcal)

    fun encode(): String = records.entries.joinToString(",") { "${it.key}=${it.value}" }

    override fun equals(other: Any?) = other is TargetHistory && other.records == records && other.fallback == fallback
    override fun hashCode() = records.hashCode() * 31 + fallback

    companion object {
        /**
         * Unreadable records are skipped. With none stored yet, [current] is recorded as holding
         * since [since], so a change today leaves earlier days on the old target.
         */
        fun decode(text: String?, current: Int, since: LocalDate): TargetHistory {
            val records = TreeMap<LocalDate, Int>()
            text?.split(',')?.forEach { part ->
                val (d, k) = part.split('=').takeIf { it.size == 2 } ?: return@forEach
                val day = runCatching { LocalDate.parse(d.trim()) }.getOrNull() ?: return@forEach
                k.trim().toIntOrNull()?.let { records[day] = it }
            }
            if (records.isEmpty()) records[since] = current
            return TargetHistory(records, current)
        }
    }
}
