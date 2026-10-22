package com.yaksh.thali.parse

/**
 * The unit to use when the user didn't name one: a fixed convention (evals/CONVENTIONS.md), so a
 * table rather than a model judgement. In the p3 dev run, 8 of 14 failures were the model picking
 * a default unit ("chawal" → katori instead of plate, "dahi" → piece).
 *
 * Longest keyword contained in the name wins, so "masala dosa" (piece) beats "masala" and
 * "curd rice" (plate) beats "curd".
 */
object DefaultUnits {

    private val TABLE: List<Pair<String, String>> = buildList {
        fun unit(u: String, vararg foods: String) = foods.forEach { add(it to u) }
        unit("piece", "roti", "chapati", "chapatti", "phulka", "paratha", "parantha", "puri", "poori",
            "naan", "bhatura", "dosa", "masala dosa", "idli", "vada", "uttapam", "appam", "egg",
            "boiled egg", "samosa", "kachori", "tikki", "ladoo", "laddu", "gulab jamun", "jalebi",
            "barfi", "banana", "apple", "orange", "guava", "chikoo", "pomegranate", "papaya", "biscuit",
            "cookie", "rusk", "papad", "sandwich", "almond", "walnut", "cashew", "coconut water",
            "pani puri", "butter naan", "garlic naan")
        unit("katori", "dal", "sabzi", "sabji", "curry", "rajma", "chole", "kadhi", "sambar", "rasam",
            "raita", "curd", "dahi", "kheer", "halwa", "paneer", "tofu", "chutney", "coconut chutney",
            "salan", "korma", "makhani", "butter masala", "aloo", "gobhi", "bhindi", "palak", "matar")
        unit("plate", "rice", "chawal", "biryani", "pulao", "khichdi", "poha", "upma", "pav bhaji",
            "chole bhature", "momos", "momo", "bhel", "bhel puri", "fried rice", "curd rice",
            "sambar rice", "pasta", "french fries", "fries")
        unit("bowl", "soup", "salad", "sprouts", "maggi", "noodles", "oats", "cornflakes", "porridge")
        unit("glass", "milk", "doodh", "haldi doodh", "lassi", "chaas", "buttermilk", "juice", "shake",
            "smoothie", "cold coffee")
        unit("cup", "chai", "tea", "green tea", "coffee", "filter coffee", "black coffee")
        unit("slice", "bread", "toast", "pizza", "cake", "watermelon")
        unit("tablespoon", "ghee", "butter", "honey", "peanut butter", "jam", "green chutney")
        unit("teaspoon", "sugar", "pickle", "achar")
        unit("egg", "omelette", "omelet")
    }.sortedByDescending { it.first.length }

    private val WORD_CACHE = HashMap<String, Regex>()

    fun forFood(name: String): String? {
        val n = name.lowercase()
        return TABLE.firstOrNull { (food, _) ->
            WORD_CACHE.getOrPut(food) { Regex("""\b${Regex.escape(food)}s?\b""") }.containsMatchIn(n)
        }?.second
    }
}
