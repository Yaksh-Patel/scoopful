package com.yaksh.thali.parse

/**
 * Sugar on drinks, read from the user's words in code rather than asked of the model.
 *
 * As a schema field (p1) the model wrote "none" on 304 of 372 items, roti included, and could
 * not leave it null. The vocabulary here is small and fixed, so plain matching is both more
 * reliable and free: no output tokens, no quota.
 */
object SugarRules {

    private val NONE = listOf(
        "no sugar", "without sugar", "sugar free", "sugarfree", "sugarless", "zero sugar",
        "unsweetened", "bina cheeni", "bina chini", "bina shakkar", "bina sugar", "fika", "feeka",
    )
    private val LESS = listOf(
        "less sugar", "low sugar", "half sugar", "little sugar", "kam cheeni", "kam chini", "kam sugar",
    )
    private val EXTRA = listOf(
        "extra sugar", "more sugar", "double sugar", "zyada cheeni", "jyada cheeni",
        "zyada chini", "jyada chini", "zyada sugar", "extra cheeni",
    )

    /** "2 teaspoon sugar in chai": the sugar is logged as its own item, so the drink gets none. */
    private val MEASURED_SUGAR = Regex(
        """\b\d+(\.\d+)?\s*(tsp|teaspoons?|tbsp|tablespoons?|spoons?|chammach|chamach)\s+(sugar|cheeni|chini|shakkar)\b"""
    )

    private val DRINKS = listOf(
        "chai", "tea", "coffee", "lassi", "milk", "doodh", "juice", "shake", "smoothie",
        "chaas", "buttermilk", "sharbat", "nimbu pani", "lemonade",
    )

    fun isDrink(name: String) = DRINKS.any { name.contains(it) }

    fun detect(input: String): Sugar? {
        val text = input.lowercase()
        return when {
            NONE.any { text.contains(it) } -> Sugar.NONE
            MEASURED_SUGAR.containsMatchIn(text) -> Sugar.NONE
            LESS.any { text.contains(it) } -> Sugar.LESS
            EXTRA.any { text.contains(it) } -> Sugar.EXTRA
            else -> null
        }
    }

    /** Sets [Sugar] on the drinks in [items] when the text mentions sugar; leaves food alone. */
    fun apply(input: String, items: List<ParsedItem>): List<ParsedItem> {
        val sugar = detect(input) ?: return items
        return items.map { if (isDrink(it.name)) it.copy(sugar = sugar) else it }
    }
}
