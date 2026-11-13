package com.yaksh.thali.log

import com.yaksh.thali.food.Nutrients
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** One past meal offered again: what to cook next ([Suggestions.next]). */
data class Suggestion(
    val meal: Meal,
    /** What makes it this meal: its dishes, without staples (roti, chai) or sides (achar). Plates count as their parts. */
    val dishes: Set<String>,
    /** The last time this meal was eaten in [meal], as logged: "Ate this" copies these, staples and sides included. */
    val entries: List<LogEntry>,
    /** Which of [entries] are its dishes (the card's title); the rest are staples and sides ("with roti"). */
    val main: List<LogEntry>,
    /** When the most recently eaten of [dishes] was last had, in any meal. The suggestion is about this. */
    val lastHad: LocalDateTime,
    /** How many times this meal was eaten in [meal] within [Suggestions.WINDOW]. */
    val times: Int,
) {
    /** The saved figures of [entries], never recomputed: the card shows what it came to last time. */
    val total: Nutrients get() = Days.total(entries)

    fun daysAgo(now: LocalDateTime): Long = Duration.between(lastHad, now).toDays()

    /** How this meal is remembered when it's skipped for today or hidden for good ([Suggestions.key]). */
    val key: String get() = Suggestions.key(dishes)
}

/** The picks for one meal; [floorHit] when every meal in the pool was eaten too recently and the oldest is shown anyway. */
data class MealSuggestions(val meal: Meal, val picks: List<Suggestion>, val pool: Int, val floorHit: Boolean)

/**
 * Next-meal suggestions (chunk 36): a past meal you haven't had for the longest, so the whole repertoire comes round
 * before anything repeats. History only, no model, no new numbers. The rules were settled on a dry run
 * (`tools/suggest_dryrun.py`, the reference: change a rule there first; `docs/brainstorming/next-meal-suggestions.md`).
 * SuggestionsParityTest holds this to the script's picks on the same log.
 */
object Suggestions {
    /** Entries further apart than this in one meal are separate occasions: 5 p.m. chai isn't part of dinner. */
    val GAP: Duration = Duration.ofMinutes(60)

    /** A meal's biggest occasion is a meal from here up, a snack below. */
    const val MEAL_KCAL = 150.0

    /** On this share of logged days and eaten with [STAPLE_COMPANIONS] different foods: a staple (roti, chai, rice). */
    const val STAPLE_SHARE = 0.40
    const val STAPLE_COMPANIONS = 5

    /** Under this share of a meal's kcal: a side (achar, salad), not one of its dishes. */
    const val SIDE_SHARE = 0.10

    /** An occasion this big is a whole day typed at once: it counts for freshness, never as a suggestion. */
    const val BLOB_ITEMS = 7

    val WINDOW: Duration = Duration.ofDays(120)

    /** A dish eaten this recently is never suggested, unless the whole pool was ([MealSuggestions.floorHit]). */
    val FLOOR: Duration = Duration.ofDays(3)

    /** Picks this close in freshness are a tie: only then does nutrition fit decide. */
    val NEAR: Duration = Duration.ofHours(12)

    const val PICKS = 3

    /**
     * Suggestions for [meal] at [now], from [history] (the log; anything at or after [now] is ignored).
     * [parts]: a plate's part codes (`composite_parts`), so the Rajma chawal plate is rajma. [recipes]: codes of home
     * recipes, in the pool from the first time they're eaten. [fit]: higher is better for what's left of today;
     * it only breaks a tie between the freshest picks. [skip]: meals not to offer (hidden, or "not today"), by [key];
     * they still count toward the pool, so a skip doesn't make the card look emptier than the log is.
     */
    fun next(
        history: List<LogEntry>,
        now: LocalDateTime,
        meal: Meal,
        parts: (String) -> List<String> = { emptyList() },
        recipes: Set<String> = emptySet(),
        fit: ((Nutrients) -> Double)? = null,
        skip: (String) -> Boolean = { false },
    ): MealSuggestions {
        val k = Knowledge(history.filter { !it.loggedAt.isBefore(now.minus(WINDOW)) && it.loggedAt.isBefore(now) }, parts)
        val cands = k.pool(meal, recipes).map { (sig, meals) ->
            Suggestion(meal, sig, meals.last().items, k.mainItems(meals.last()), sig.maxOf { k.last.getValue(it) }, meals.size)
        }
        // Oldest first by its newest dish; on a tie (two lunches with the same dal), by the next-newest dish, and so on.
        val lastTimes = cands.associateWith { c -> c.dishes.map { k.last.getValue(it) }.sortedDescending() }
        val byAge = Comparator<Suggestion> { a, b ->
            val x = lastTimes.getValue(a); val y = lastTimes.getValue(b)
            (x zip y).map { (p, q) -> p.compareTo(q) }.firstOrNull { it != 0 } ?: x.size.compareTo(y.size)
        }
        val offered = cands.filterNot { skip(it.key) }
        val fresh = offered.filter { Duration.between(it.lastHad, now) >= FLOOR }
        val ranked = fresh.ifEmpty { offered }.sortedWith(byAge)
        val ordered = if (fit == null || ranked.isEmpty()) ranked else {
            val tied = ranked.takeWhile { Duration.between(ranked[0].lastHad, it.lastHad) < NEAR }
            val best = tied.maxBy { fit(it.total) }   // first of equals: the oldest
            listOf(best) + (ranked - best)
        }
        val picks = mutableListOf<Suggestion>()
        for (c in ordered) {
            if (picks.none { p -> p.dishes.any { it in c.dishes } }) picks += c
            if (picks.size == PICKS) break
        }
        return MealSuggestions(meal, picks, cands.size, floorHit = fresh.isEmpty() && offered.isNotEmpty())
    }

    /** A meal's dishes as one stable string: what Settings stores for a hidden or skipped meal. */
    fun key(dishes: Set<String>): String = dishes.sorted().joinToString("+")

    /**
     * Which meal to suggest for at [now]: the first of today's meals, from the current one on, with no meal logged
     * yet ([today] = the log day's entries). Once dinner is in, tomorrow's breakfast.
     */
    fun nextMeal(now: LocalDateTime, today: List<LogEntry>): Pair<LocalDate, Meal> {
        val day = Days.logDay(now)
        val eaten = mainMeals(today.filter { it.day == day }).map { it.meal }.toSet()
        val from = Days.meal(now.toLocalTime())
        val open = Meal.entries.filter { it >= from && it !in eaten }
        return if (open.isNotEmpty()) day to open.first() else day.plusDays(1) to Meal.MORNING
    }

    // ---- the rules ----

    internal data class Eaten(val day: LocalDate, val meal: Meal, val items: List<LogEntry>, val blob: Boolean) {
        val kcal get() = items.sumOf { it.nutrients.kcal }
        val at: LocalDateTime get() = items.first().loggedAt
    }

    private fun kcalOf(o: List<LogEntry>) = o.sumOf { it.nutrients.kcal }

    /** One meal per (day, meal): its biggest occasion, if it's a meal at all. A lunch logged 16:00-16:59 on a day with
     *  no lunch was lunch (Days.meal puts it in the evening). */
    internal fun mainMeals(entries: List<LogEntry>): List<Eaten> {
        val occ = linkedMapOf<Pair<LocalDate, Meal>, MutableList<MutableList<LogEntry>>>()
        for (e in entries.sortedWith(compareBy({ it.loggedAt }, { it.id }))) {
            val list = occ.getOrPut(e.day to e.meal) { mutableListOf() }
            val last = list.lastOrNull()
            if (last != null && Duration.between(last.last().loggedAt, e.loggedAt) <= GAP) last += e else list += mutableListOf(e)
        }
        for ((key, list) in occ.entries.toList()) {
            val (day, meal) = key
            if (meal == Meal.EVENING && (day to Meal.AFTERNOON) !in occ && list.first().first().loggedAt.hour == 16 &&
                kcalOf(list.first()) >= MEAL_KCAL
            ) {
                occ[day to Meal.AFTERNOON] = mutableListOf(list.removeAt(0))
                if (list.isEmpty()) occ.remove(key)
            }
        }
        return occ.mapNotNull { (key, list) ->
            val o = list.maxBy { kcalOf(it) }
            if (kcalOf(o) >= MEAL_KCAL) Eaten(key.first, key.second, o, blob = o.size >= BLOB_ITEMS) else null
        }.sortedBy { it.at }
    }

    /** What the window's log says: staples, when each dish was last had, and each meal's past meals by dishes. */
    internal class Knowledge(entries: List<LogEntry>, private val parts: (String) -> List<String>) {
        fun dishes(code: String) = parts(code).ifEmpty { listOf(code) }

        val meals = mainMeals(entries)
        val last = HashMap<String, LocalDateTime>()
        private val eaten = HashMap<String, Int>()
        val staples: Set<String>
        private val bySig = LinkedHashMap<Meal, LinkedHashMap<Set<String>, MutableList<Eaten>>>()

        init {
            for (e in entries) for (c in dishes(e.foodCode)) last.merge(c, e.loggedAt) { a, b -> maxOf(a, b) }
            val days = entries.map { it.day }.toSet().size
            val on = HashMap<String, MutableSet<LocalDate>>()
            for (e in entries) for (c in dishes(e.foodCode)) on.getOrPut(c) { HashSet() } += e.day
            val with = HashMap<String, MutableSet<String>>()
            for (m in meals) {
                val codes = m.items.flatMap { dishes(it.foodCode) }.toSet()
                for (c in codes) eaten.merge(c, 1, Int::plus)
                if (!m.blob) for (c in codes) with.getOrPut(c) { HashSet() } += codes - c
            }
            staples = on.filter { (c, ds) ->
                ds.size.toDouble() / days >= STAPLE_SHARE && (with[c]?.size ?: 0) >= STAPLE_COMPANIONS
            }.keys
            for (m in meals) {
                if (m.blob) continue
                val sig = signature(m)
                if (sig.isNotEmpty()) bySig.getOrPut(m.meal) { LinkedHashMap() }.getOrPut(sig) { mutableListOf() } += m
            }
        }

        fun signature(m: Eaten): Set<String> = mainItems(m).flatMap { dishes(it.foodCode) }.filter { it !in staples }.toSet()

        /** The items that make the meal what it is: not a side, and not only staples. */
        fun mainItems(m: Eaten): List<LogEntry> {
            val kcal = m.kcal
            return m.items.filter { e ->
                (kcal <= 0 || e.nutrients.kcal / kcal >= SIDE_SHARE) && dishes(e.foodCode).any { it !in staples }
            }
        }

        /** Past meals worth cooking again: every dish eaten at least twice (a one-off pizza isn't), or a home recipe. */
        fun pool(meal: Meal, recipes: Set<String>): Map<Set<String>, List<Eaten>> =
            bySig[meal].orEmpty().filter { (sig, _) -> sig.any { it in recipes } || sig.all { (eaten[it] ?: 0) >= 2 } }
    }
}
