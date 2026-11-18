package com.yaksh.thali.food

import com.yaksh.thali.log.LogEntry

/**
 * Health conditions the user can tick (chunk 44; scope in docs/brainstorming/health-conditions.md). A tick does two
 * things only: it marks the foods worth watching when they're logged ([Mark]), and it adds that condition's figures to
 * the day ([WatchDay]). The app never sets a limit or interprets anything medical: not medical advice.
 */
enum class Condition(val label: String, val turnsOn: String) {
    DIABETES("Diabetes or prediabetes", "Marks high-sugar foods and sugary drinks, and adds the day's free sugar."),
    HIGH_BP("High blood pressure", "Marks salty foods, and counts them through the day."),
    HIGH_CHOLESTEROL("High cholesterol", "Marks fried and high saturated-fat foods, and adds the day's saturated fat."),
}

/** Why a food is marked, and which condition cares. Said as "to watch", never "wrong". */
enum class Mark(val label: String, val condition: Condition) {
    HIGH_SUGAR("High sugar", Condition.DIABETES),
    SALTY("Salty", Condition.HIGH_BP),
    FRIED("Fried", Condition.HIGH_CHOLESTEROL),
    HIGH_SAT_FAT("High sat fat", Condition.HIGH_CHOLESTEROL),
}

/**
 * The marks, from fixed numbers in code and the food database's tags, never from the model (CLAUDE.md, the one
 * architectural rule). It's the kind of food that's marked, not the amount: thresholds are per 100 g (per 100 ml for a
 * drink), so a spoon of pickle is still salty.
 */
object Watch {
    /** Free sugar above this per 100 g is "high": the UK front-of-pack traffic light (FSA, total sugars > 22.5 g). */
    const val SUGAR_FOOD_G = 22.5

    /**
     * A drink with this much free sugar per 100 ml or more is a sugary drink: the UK Soft Drinks Industry Levy's lower
     * band (5 g / 100 ml). The traffic light's 11.25 would leave cola (9.9) unmarked, which a diabetic would rightly
     * call wrong. Plain chai (2.6) stays unmarked.
     */
    const val SUGAR_DRINK_G = 5.0

    /** Saturated fat above this per 100 g (food) or 100 ml (drink) is "high": the FSA traffic light. */
    const val SAT_FAT_FOOD_G = 5.0
    const val SAT_FAT_DRINK_G = 2.5

    /** How a drink is logged: these units are poured. A cup of rice is rare enough to accept. */
    val DRINK_UNITS = setOf("glass", "cup", "millilitre")

    const val SALTY = "salty"
    const val FRIED = "fried"

    /** Every mark a food carries, whatever's ticked. [per100g] per 100 g; [tags] from food_tags; [unit] as logged. */
    fun marks(per100g: Nutrients?, tags: Set<String>, unit: String?): Set<Mark> {
        val drink = unit in DRINK_UNITS
        return buildSet {
            val sugar = per100g?.freeSugarG
            if (sugar != null && (if (drink) sugar >= SUGAR_DRINK_G else sugar > SUGAR_FOOD_G)) add(Mark.HIGH_SUGAR)
            if (SALTY in tags) add(Mark.SALTY)
            if (FRIED in tags) add(Mark.FRIED)
            val sat = per100g?.satFatG
            if (sat != null && sat > (if (drink) SAT_FAT_DRINK_G else SAT_FAT_FOOD_G)) add(Mark.HIGH_SAT_FAT)
        }
    }

    /**
     * A logged entry's marks, from the numbers it was saved with (so "kam cheeni" chai is judged by its sugar as drunk)
     * and its food's [tags].
     */
    fun marks(entry: LogEntry, tags: Set<String>): Set<Mark> =
        marks(entry.nutrients.takeIf { entry.grams > 0 }?.times(100 / entry.grams), tags, entry.unit)

    /** Only the marks a ticked condition cares about, in [Mark] order. */
    fun shown(marks: Set<Mark>, ticked: Set<Condition>): List<Mark> = Mark.entries.filter { it in marks && it.condition in ticked }

    /** The day's figures the ticked conditions add ([WatchDay]); [tags] by food code. */
    fun day(entries: List<LogEntry>, tags: (String) -> Set<String>): WatchDay = WatchDay(
        freeSugarG = entries.mapNotNull { it.nutrients.freeSugarG }.takeIf { it.isNotEmpty() || entries.isEmpty() }?.sum(),
        satFatG = entries.mapNotNull { it.nutrients.satFatG }.takeIf { it.isNotEmpty() || entries.isEmpty() }?.sum(),
        satFatUnknown = entries.count { it.nutrients.satFatG == null },
        saltyItems = entries.count { SALTY in tags(it.foodCode) },
    )
}

/**
 * What the ticked conditions add to the day. A sum is over the items that have the figure ([satFatUnknown] counts the
 * rest, as for fibre); null when there are items and none has it. An empty day is 0.
 */
data class WatchDay(val freeSugarG: Double?, val satFatG: Double?, val satFatUnknown: Int, val saltyItems: Int)
