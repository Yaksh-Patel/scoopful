package com.yaksh.thali.log

import com.yaksh.thali.food.Candidate
import com.yaksh.thali.food.Estimate
import com.yaksh.thali.food.Food
import com.yaksh.thali.food.MatchResult
import com.yaksh.thali.food.MyFood
import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.food.Nutrition
import com.yaksh.thali.food.Portions
import com.yaksh.thali.food.Via
import com.yaksh.thali.parse.DefaultUnits
import com.yaksh.thali.parse.ParsedItem
import com.yaksh.thali.parse.PortionBasis
import java.time.LocalDateTime

/** How a confirmation chip looks, and whether Save can take it. */
enum class DraftState {
    /** Stated amount, confidently matched food. Plain chip. */
    OK,

    /** Saveable, but something was assumed (amount, or which of several foods). Highlighted. */
    CHECK,

    /** No food, or no way to know the grams. Blocks Save until fixed or removed. */
    NEEDS_INPUT,
}

/**
 * One parsed item waiting on the confirmation strip. Immutable: every correction is a [copy].
 *
 * [food] is the food that will be logged: the confident match, or for an ambiguous name the
 * candidate shown (the first, until the user picks). Numbers come only from it and [Nutrition].
 */
data class DraftItem(
    /** Stable across corrections, for list keys. */
    val key: Long,
    val parsed: ParsedItem,
    val match: MatchResult,
    val food: Food?,
    val quantity: Double = parsed.quantity,
    val unit: String = parsed.unit,
    /** The user touched this chip (picked a food or an amount), so nothing on it is assumed any more. */
    val confirmed: Boolean = false,
    /** The user's katori/bowl/glass/cup in ml (Settings). */
    val sizes: Map<String, Double> = Portions.HOUSEHOLD_ML,
    /**
     * What the entry records as its sentence when the item wasn't parsed from one: [LIST_INPUT]
     * (picked from the food list) or [COPIED_INPUT]. Null: the strip's sentence.
     */
    val ownInput: String? = null,
) {
    val estimate: Estimate? = food?.let { Nutrition.estimate(it, quantity, unit, parsed.sugar, sizes) }

    val candidates: List<Candidate> get() = (match as? MatchResult.Ambiguous)?.candidates.orEmpty()

    val state: DraftState
        get() = when {
            food == null || estimate == null -> DraftState.NEEDS_INPUT
            confirmed -> DraftState.OK
            match is MatchResult.Ambiguous || parsed.basis != PortionBasis.STATED -> DraftState.CHECK
            else -> DraftState.OK
        }

    /** What the chip asks, when it needs something. */
    val question: String?
        get() = when {
            food == null -> "Not in the food list"
            estimate == null -> "How much is 1 $unit?"
            else -> null
        }

    /**
     * Whether saving this item should teach [com.yaksh.thali.food.ChoiceMemory] its food: when the
     * matcher asked, found nothing, or the user overrode it. Not for an untouched confident match
     * (no memory needed) or a remembered one (already in it). Saving with the preselected candidate
     * counts as choosing it; the chip showed its name.
     */
    val teachesMemory: Boolean
        get() = food != null && when (match) {
            is MatchResult.Ambiguous, MatchResult.NotFound -> true
            is MatchResult.Matched -> match.food.code != food.code
        }

    fun pick(newFood: Food) = copy(food = newFood, confirmed = true)

    fun amount(quantity: Double, unit: String = this.unit) = copy(quantity = quantity, unit = unit, confirmed = true)

    /** Every unit this food can be logged in ([Portions.unitsFor]), for the portion picker. */
    fun units(): List<String> = food?.let { Portions.unitsFor(it, sizes) }.orEmpty()

    /** The other units, for a chip that can't resolve its own. */
    fun unitChoices(): List<String> = units().filter { it != unit }

    fun gramsPerUnit(u: String = unit): Double? = food?.let { Portions.gramsPerUnit(it, u, sizes) }

    /** Switching unit resets the amount: 2 piece → 1 katori, not 2. */
    fun switchUnit(u: String) = amount(defaultQuantity(u), u)

    fun step(up: Boolean) = amount(stepped(quantity, unit, up))

    /** One-tap amounts offered on the chip. */
    fun quantityChoices(): List<Double> =
        if (unit == "gram" || unit == "millilitre") listOf(50.0, 100.0, 150.0, 200.0, 300.0)
        else listOf(0.5, 1.0, 1.5, 2.0, 3.0)

    fun toEntry(at: LocalDateTime, input: String): LogEntry = applyTo(
        LogEntry(
            day = Days.logDay(at), loggedAt = at, foodCode = "", foodName = "", said = parsed.name, quantity = 0.0,
            unit = "", sugar = parsed.sugar, grams = 0.0, nutrients = Nutrients.ZERO, input = input,
        ),
    )

    /** [entry] with this item's food, amount and freshly computed numbers; id, day, time and input kept. */
    fun applyTo(entry: LogEntry): LogEntry {
        val f = checkNotNull(food) { "unresolved item saved" }
        val e = checkNotNull(estimate) { "unresolved item saved" }
        return entry.copy(
            foodCode = f.code, foodName = Amounts.foodLabel(f.name), quantity = quantity, unit = unit,
            grams = e.grams, nutrients = e.nutrients,
        )
    }

    companion object {
        /** Grams are logged as 100 g, not 1 g, when picked as a unit. */
        fun defaultQuantity(unit: String) = if (unit == "gram" || unit == "millilitre") 100.0 else 1.0

        private val COUNTED = setOf("piece", "slice", "egg", "plate")

        /**
         * The stepper: grams by 25; counted things by whole ones above 1 (a half roti is real, 2½ is
         * reachable from the chip menu); measures by halves. Never below the smallest step.
         */
        fun stepped(q: Double, unit: String, up: Boolean): Double {
            if (unit == "gram" || unit == "millilitre") return if (up) q + 25 else (q - 25).coerceAtLeast(25.0)
            val step = if (unit in COUNTED && (if (up) q >= 1 else q > 1)) 1.0 else 0.5
            return if (up) q + step else (q - step).coerceAtLeast(0.5)
        }

        /** What a list item's entry records as its sentence: there wasn't one. */
        const val LIST_INPUT = "[food list]"

        /** What a photo's entries record as their sentence (chunk 30). */
        const val PHOTO_INPUT = "[photo]"

        /** A meal copied from another day ([Repeats.mealCopy]). */
        const val COPIED_INPUT = "[copied]"

        /**
         * A food picked from the food list: chosen, so nothing is highlighted. In [last]'s amount
         * when the user has logged it before and that unit still works for it; otherwise in the
         * first unit the picker offers (the food's own serving when it's one item).
         */
        fun fromList(key: Long, food: Food, sizes: Map<String, Double>, last: RecentFood? = null): DraftItem {
            val units = Portions.unitsFor(food, sizes)
            val (q, u) = when {
                last != null && last.unit in units -> last.quantity to last.unit
                // A user's food with no serving (e.g. from Open Food Facts) is a packet we know
                // nothing about: "1 katori" of biscuits would be a guess, grams aren't.
                MyFood.isMine(food.code) && food.unitGrams.isEmpty() -> 100.0 to "gram"
                // INDB serves chutneys and pickles by the "jar" (24 g): offer the spoon people use.
                units.firstOrNull()?.endsWith("jar") == true ->
                    (DefaultUnits.forFood(food.name)?.takeIf { it in units } ?: units.first()).let { defaultQuantity(it) to it }
                else -> units.firstOrNull()?.let { defaultQuantity(it) to it } ?: (100.0 to "gram")
            }
            return DraftItem(
                key = key,
                parsed = ParsedItem(Amounts.foodLabel(food.name), q, u, PortionBasis.STATED, last?.sugar),
                match = MatchResult.Matched(Candidate(food.code, food.name), Via.EXACT),
                food = food,
                confirmed = true,
                sizes = sizes,
                ownInput = LIST_INPUT,
            )
        }

        /**
         * An entry from another day, copied onto the strip in the same food and amount. Numbers are
         * recomputed from today's database and the user's sizes, not copied from the old snapshot.
         */
        fun copied(key: Long, entry: LogEntry, food: Food, sizes: Map<String, Double>) = DraftItem(
            key = key,
            parsed = ParsedItem(entry.said, entry.quantity, entry.unit, PortionBasis.STATED, entry.sugar),
            match = MatchResult.Matched(Candidate(food.code, food.name), Via.MEMORY),
            food = food,
            confirmed = true,
            sizes = sizes,
            ownInput = COPIED_INPUT,
        )

        /** A logged entry, opened in the item sheet for editing. Nothing on it is "assumed" any more. */
        fun fromEntry(entry: LogEntry, food: Food?, sizes: Map<String, Double>) = DraftItem(
            key = -entry.id,
            parsed = ParsedItem(entry.said, entry.quantity, entry.unit, PortionBasis.STATED, entry.sugar),
            match = MatchResult.Matched(Candidate(entry.foodCode, entry.foodName), Via.MEMORY),
            food = food,
            confirmed = true,
            sizes = sizes,
        )
    }
}

/** Everything on the confirmation strip, with the sentence(s) it came from. */
data class Draft(
    val items: List<DraftItem> = emptyList(),
    val input: String = "",
    /** Set when a suggestion for an earlier meal today was taken ("Ate this" on breakfast at noon): saved into that meal. */
    val meal: Meal? = null,
) {
    val isEmpty get() = items.isEmpty()
    val canSave get() = items.isNotEmpty() && items.none { it.state == DraftState.NEEDS_INPUT }
    val total: Nutrients get() = items.mapNotNull { it.estimate?.nutrients }.fold(Nutrients.ZERO, Nutrients::plus)

    fun append(more: List<DraftItem>, sentence: String) =
        copy(items = items + more, input = if (input.isEmpty()) sentence else "$input; $sentence")

    /** Items from the food list or another day: no sentence to keep. */
    fun add(vararg item: DraftItem) = copy(items = items + item)

    /** The sentence an item's entry records: the typed one(s), or the item's own ([DraftItem.ownInput]). */
    fun inputFor(item: DraftItem) = item.ownInput ?: input

    fun update(key: Long, change: (DraftItem) -> DraftItem) =
        copy(items = items.map { if (it.key == key) change(it) else it })

    /** The user changed a container size: unsaved items recompute with it. */
    fun withSizes(sizes: Map<String, Double>) = copy(items = items.map { it.copy(sizes = sizes) })

    fun remove(key: Long) = copy(items = items.filterNot { it.key == key }).let { if (it.items.isEmpty()) Draft() else it }
}
