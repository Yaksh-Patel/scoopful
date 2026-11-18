package com.yaksh.thali.food

import com.yaksh.thali.parse.Sugar

/**
 * Energy and macros for some amount of food. [freeSugarG] is null when the source has none
 * (USDA reports total sugar; fruit's and milk's sugar isn't free sugar). [fibreG] and
 * [cholesterolMg] are null when unknown: logged before chunk 28, a label without them, or an INDB
 * dish whose cholesterol left out its milk, paneer or mutton (tools/cholesterol_gaps.csv).
 * [satFatG] (chunk 44) the same way: unknown for entries logged before it, My foods and online foods.
 */
data class Nutrients(
    val kcal: Double,
    val proteinG: Double,
    val carbG: Double,
    val fatG: Double,
    val freeSugarG: Double?,
    val fibreG: Double? = null,
    val cholesterolMg: Double? = null,
    val satFatG: Double? = null,
) {
    operator fun times(k: Double) = Nutrients(
        kcal * k, proteinG * k, carbG * k, fatG * k, freeSugarG?.times(k), fibreG?.times(k), cholesterolMg?.times(k),
        satFatG?.times(k),
    )

    /**
     * A sum over items: the optional figures add up the items that have one, so a day's fibre is
     * what's known of it ([com.yaksh.thali.log.Days.unknowns] says how many items had none).
     * A food made of parts must not be summed this way: see [FoodLoader]'s composites.
     */
    operator fun plus(o: Nutrients) = Nutrients(
        kcal + o.kcal, proteinG + o.proteinG, carbG + o.carbG, fatG + o.fatG,
        known(freeSugarG, o.freeSugarG), known(fibreG, o.fibreG), known(cholesterolMg, o.cholesterolMg),
        known(satFatG, o.satFatG),
    )

    private fun known(a: Double?, b: Double?) = if (a == null && b == null) null else (a ?: 0.0) + (b ?: 0.0)

    /**
     * Where the energy comes from: protein, carbs, fat as whole percentages summing to 100, or null
     * when there's none. Atwater 4/4/9 over the macros themselves rather than [kcal], so the three
     * parts always make a whole (fibre and alcohol aren't tracked).
     */
    fun energySplit(): List<Int>? = percentages(listOf(proteinG * 4, carbG * 4, fatG * 9))

    companion object {
        val ZERO = Nutrients(0.0, 0.0, 0.0, 0.0, null)
        const val MG_PER_G = 1000.0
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

    /**
     * Parts made into one food (a composite plate, a home recipe): grams and numbers added up. One
     * part without a fibre, cholesterol or saturated-fat figure makes the whole one's unknown, since a sum of the
     * rest would undercount it (unlike a day's total, [Nutrients.plus]).
     */
    fun whole(parts: List<Estimate>): Estimate {
        val sum = parts.fold(Nutrients.ZERO) { acc, e -> acc + e.nutrients }
        return Estimate(
            parts.sumOf { it.grams },
            sum.copy(
                fibreG = sum.fibreG.takeIf { parts.all { it.nutrients.fibreG != null } },
                cholesterolMg = sum.cholesterolMg.takeIf { parts.all { it.nutrients.cholesterolMg != null } },
                satFatG = sum.satFatG.takeIf { parts.all { it.nutrients.satFatG != null } },
            ),
        )
    }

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
