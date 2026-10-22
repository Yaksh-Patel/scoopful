package com.yaksh.thali.food

import com.yaksh.thali.parse.Sugar

/** Energy and macros for some amount of food. [freeSugarG] is null when the source has none
 *  (USDA reports total sugar; fruit's and milk's sugar isn't free sugar). */
data class Nutrients(
    val kcal: Double,
    val proteinG: Double,
    val carbG: Double,
    val fatG: Double,
    val freeSugarG: Double?,
) {
    operator fun times(k: Double) = Nutrients(kcal * k, proteinG * k, carbG * k, fatG * k, freeSugarG?.times(k))

    operator fun plus(o: Nutrients) = Nutrients(
        kcal + o.kcal, proteinG + o.proteinG, carbG + o.carbG, fatG + o.fatG,
        if (freeSugarG == null && o.freeSugarG == null) null else (freeSugarG ?: 0.0) + (o.freeSugarG ?: 0.0),
    )

    /**
     * Where the energy comes from: protein, carbs, fat as whole percentages summing to 100, or null
     * when there's none. Atwater 4/4/9 over the macros themselves rather than [kcal], so the three
     * parts always make a whole (fibre and alcohol aren't tracked).
     */
    fun energySplit(): List<Int>? = percentages(listOf(proteinG * 4, carbG * 4, fatG * 9))

    companion object {
        val ZERO = Nutrients(0.0, 0.0, 0.0, 0.0, null)
    }
}

/** Whole percentages of [parts] that add up to exactly 100; null when there's nothing to split. */
fun percentages(parts: List<Double>): List<Int>? {
    val sum = parts.sum()
    if (sum <= 0) return null
    val exact = parts.map { it * 100 / sum }
    val split = exact.map { it.toInt() }.toMutableList()
    // Largest remainder: hand the rounding leftovers to the parts that lost the most.
    exact.indices.sortedByDescending { exact[it] - split[it] }.take(100 - split.sum()).forEach { split[it]++ }
    return split
}

/** What one logged item comes to. */
data class Estimate(val grams: Double, val nutrients: Nutrients)

/**
 * Logged amount → numbers. Pure arithmetic over database values: the model never supplies any
 * of these (CLAUDE.md, the one architectural rule).
 */
object Nutrition {

    /** One teaspoon of sugar: USDA:169655's "1 tsp" portion. FoodDataTest checks it against the DB. */
    const val SUGAR_TEASPOON_G = 4.2

    /** Null when the unit can't be resolved for this food (the UI asks for an amount instead). */
    fun estimate(
        food: Food, quantity: Double, unit: String, sugar: Sugar? = null,
        sizes: Map<String, Double> = Portions.HOUSEHOLD_ML,
    ): Estimate? {
        val per100 = food.per100g ?: return null
        val grams = Portions.grams(food, quantity, unit, sizes) ?: return null
        return Estimate(grams, adjustSugar(per100 * (grams / 100), sugar, quantity))
    }

    /**
     * "Chai without sugar": the recipe's free sugar comes out (half of it for "less"); "extra" adds
     * a teaspoon per cup or glass. Foods with no free-sugar data are left as they are, which is
     * right for milk and fruit and errs high for a drink we know nothing about.
     */
    fun adjustSugar(n: Nutrients, sugar: Sugar?, servings: Double): Nutrients {
        val removed = when (sugar) {
            null -> return n
            Sugar.NONE -> n.freeSugarG ?: 0.0
            Sugar.LESS -> (n.freeSugarG ?: 0.0) / 2
            Sugar.EXTRA -> -SUGAR_TEASPOON_G * servings
        }
        return n.copy(
            kcal = n.kcal - 4 * removed,
            carbG = n.carbG - removed,
            freeSugarG = n.freeSugarG?.minus(removed) ?: if (removed < 0) -removed else null,
        )
    }
}
