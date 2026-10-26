package com.yaksh.thali.health

import com.yaksh.thali.log.Days
import com.yaksh.thali.log.LogEntry
import com.yaksh.thali.log.WeightEntry
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * What a Health Connect sync (chunk 34) should change, worked out without touching Health Connect,
 * so it's JVM-tested. Every logged item is one nutrition record, keyed by the entry id; its version
 * is a hash of what it says, so an edited entry is replaced and a deleted one removed.
 */
object HealthPlan {

    /** The window kept in step: Health Connect's own default history is 30 days. */
    const val DAYS = 30L

    private const val PREFIX = "scoopful-entry-"

    fun clientId(entry: LogEntry) = PREFIX + entry.id

    /** Changes whenever anything the record carries changes. Never 0 (Health Connect's "no version"). */
    fun version(entry: LogEntry): Long {
        val n = entry.nutrients
        val text = listOf(entry.loggedAt, entry.foodName, entry.grams, n.kcal, n.proteinG, n.carbG, n.fatG, n.fibreG, n.cholesterolMg)
            .joinToString("|")
        return (text.hashCode().toLong() and 0x7fffffff) + 1
    }

    /** Ours to manage: records this app wrote for an entry (never another app's). */
    fun isOurs(clientId: String?) = clientId?.startsWith(PREFIX) == true

    data class Diff(val write: List<LogEntry>, val delete: List<String>) {
        /** Entries deleted from the log (the rest of [delete] are rewritten edits). */
        val removed: Int get() = delete.count { id -> write.none { clientId(it) == id } }
    }

    /**
     * [entries] the window's log; [existing] our records in Health Connect for the same window, client id
     * to version. Changed records are deleted and written again (a version can't be compared for "newer").
     * An item timed after [now] (dinner moved to the evening at noon) waits: Health Connect refuses
     * records in the future, and the next sync after its time sends it.
     */
    fun diff(entries: List<LogEntry>, existing: Map<String, Long>, now: LocalDateTime): Diff {
        val wanted = entries.filterNot { it.loggedAt.isAfter(now) }.associateBy(::clientId)
        val stale = existing.filter { (id, v) -> isOurs(id) && wanted[id]?.let(::version) != v }.keys
        val write = wanted.filter { (id, e) -> existing[id] != version(e) }.values.sortedBy { it.loggedAt }
        return Diff(write, stale.sorted())
    }

    /**
     * Weigh-ins from Health Connect (a scale app, Fit) for days the user hasn't weighed in here: the
     * last reading of each day. A weigh-in typed into Scoopful always wins.
     */
    fun weightsToImport(fromHealth: List<Pair<LocalDateTime, Double>>, mine: List<WeightEntry>): List<WeightEntry> {
        val have = mine.map { it.day }.toSet()
        return fromHealth.groupBy { Days.logDay(it.first) }
            .filterKeys { it !in have }
            .map { (day, rs) -> WeightEntry(day, rs.maxBy { it.first }.second) }
            .sortedBy(WeightEntry::day)
    }

    fun windowStart(today: LocalDate): LocalDate = today.minusDays(DAYS - 1)
}
