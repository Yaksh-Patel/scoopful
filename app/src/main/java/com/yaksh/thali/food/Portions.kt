package com.yaksh.thali.food

/**
 * How many grams a logged amount is: "1 katori dal", "2 poori", "half plate chole bhature".
 *
 * Volume units use the household reference sizes from `evals/CONVENTIONS.md`, never the
 * database's own "bowl": INDB's bowls range from 120 g (chole) to 700 g (a pot of kofta curry),
 * because a recipe's serving is often its whole yield. A countable unit (piece, slice, plate)
 * uses the food's own serving, but only when the source's unit really is one item and isn't a
 * whole recipe. Anything else returns null and the UI asks, rather than logging a guess.
 */
object Portions {

    /** Reference sizes in ml (decided 2026-10-14). Density is taken as water's: 1 g/ml. */
    val HOUSEHOLD_ML = mapOf(
        "katori" to 150.0, "bowl" to 300.0, "glass" to 250.0, "cup" to 150.0,
        "tablespoon" to 15.0, "teaspoon" to 5.0,
    )

    /**
     * A source serving above either limit is a recipe yield, not one item: INDB's "1 chicken" of
     * tandoori chicken is 1,441 g, one "slice" of pineapple cake 513 g, one "plate" of bhel puri
     * 1,417 kcal. Not applied to composites, whose serving we define ourselves.
     */
    const val MAX_ITEM_GRAMS = 500.0
    const val MAX_ITEM_KCAL = 1000.0

    /** The containers whose size the user can set to their own (Settings): "learn this user's bowl". */
    val HOUSEHOLD_CONTAINERS = listOf("katori", "bowl", "glass", "cup")

    /**
     * Grams in [quantity] [unit]s of [food], or null when we can't know. [sizes] is the user's own
     * ml for katori/bowl/glass/cup, [HOUSEHOLD_ML] unless they've changed one.
     */
    fun grams(food: Food, quantity: Double, unit: String, sizes: Map<String, Double> = HOUSEHOLD_ML): Double? =
        gramsPerUnit(food, unit, sizes)?.times(quantity)

    fun gramsPerUnit(food: Food, unit: String, sizes: Map<String, Double> = HOUSEHOLD_ML): Double? {
        food.unitGrams[unit]?.let { return it }
        val own = canonicalUnit(food.servingUnit)
        val serving = food.servingGrams?.takeIf { it > 0 }
        if (food.isComposite && own == unit && serving != null) return serving
        when (unit) {
            "gram", "millilitre" -> return 1.0
            "katori", "bowl", "glass", "cup" -> return sizes[unit] ?: HOUSEHOLD_ML.getValue(unit)
            // Spoons: a food measured by the spoon knows its own density (ghee 12.8 g, honey 21 g).
            "tablespoon", "teaspoon" -> return if (own == unit && serving != null) serving else HOUSEHOLD_ML.getValue(unit)
        }
        if (sameItem(own, unit) && serving != null && (food.isComposite || isOneItem(serving, food.per100g))) return serving
        return null
    }

    private fun isOneItem(grams: Double, per100g: Nutrients?) =
        grams <= MAX_ITEM_GRAMS && (per100g == null || per100g.kcal * grams / 100 <= MAX_ITEM_KCAL)

    /** INDB counts egg dishes per egg ("Fried Egg": 1 egg); "2 fried eggs" parses as 2 piece. Omelettes
     *  are not equivalent: one omelette is several eggs, so they carry an "egg" row in portions.csv. */
    private fun sameItem(own: String?, unit: String) = own == unit || (own == "egg" && unit == "piece")

    /** The source's serving unit in the parser's vocabulary, or the raw name when it has none. */
    /**
     * Every unit [food] can be logged in, for the portion picker: its own serving unit (INDB's
     * servings_unit, when it's one item), its overrides (handful, egg), household measures, grams.
     */
    fun unitsFor(food: Food, sizes: Map<String, Double> = HOUSEHOLD_ML): List<String> =
        (listOfNotNull(canonicalUnit(food.servingUnit)) + food.unitGrams.keys + PICKER_UNITS)
            .distinct().filter { gramsPerUnit(food, it, sizes) != null }

    private val PICKER_UNITS = listOf("piece", "plate", "slice", "katori", "bowl", "glass", "cup", "tablespoon", "teaspoon", "gram")

    fun canonicalUnit(sourceUnit: String?): String? {
        val u = sourceUnit?.lowercase()?.trim() ?: return null
        return when (u) {
            in PIECES -> "piece"
            "slice", "large slice" -> "slice"
            "plate", "small plate" -> "plate"
            else -> u
        }
    }

    /**
     * INDB serving units that mean one countable item. Deliberately absent: units that name a
     * whole dish or container (cake, pie, flan, chicken, fish, dish, jar, box, large piece, joint,
     * kofta, fillet), where "1 piece" would log the whole recipe; "egg" and "omelette" (see [sameItem]).
     */
    private val PIECES = setOf(
        "piece", "biscuit", "cookie", "cookies", "cutlet", "poori", "ladoo", "vada", "tart", "cheela",
        "burfi", "samosa", "roti", "chapati", "parantha", "naan", "thepla", "khakhra", "dosa", "idli", "uttapam",
        "appam", "pesarattu", "puttu", "patty", "pakora", "kabab", "kebab", "kachori", "tikki", "bonda",
        "bhatura", "puff", "horn", "gunjia", "dhokla", "éclair", "tukra", "swan", "straw",
        "spring roll", "shell", "ribbon", "meringue", "malqura", "kulfi", "kaathi roll", "roll", "gushtaba",
        "gulab jamun", "gingerman", "finger", "chop", "chops", "chicken breast", "candy", "burger", "bun",
        "bread roll", "hot dog bun", "aigrette", "sandwich", "triangle", "toasted triangle", "square", "toast",
        "muthia", "mulik/fritter", "potato", "tomato", "stuffed tomato", "capsicum", "brinjal", "small",
    )
}
