package com.yaksh.thali.food

import org.json.JSONArray
import org.json.JSONObject

/**
 * A home recipe (chunk 35): foods from the list with amounts, made into one of the user's foods.
 * Its numbers are [Nutrition.whole] over the parts, the same arithmetic as a composite plate, so
 * every number still comes from the food data. Kept on the [MyFood] so it can be opened and edited.
 *
 * Per 100 g uses the [cookedGrams] when given: a dal that took up water or a sabzi that lost it
 * weighs differently from its raw parts, and a katori of it is a katori of the cooked dish.
 */
data class Recipe(val parts: List<Part>, val servings: Double, val cookedGrams: Double? = null) {

    data class Part(val code: String, val name: String, val quantity: Double, val unit: String)

    /** What the recipe comes to; null while a part's food or amount can't be resolved. */
    data class Made(val rawGrams: Double, val totalGrams: Double, val per100g: Nutrients, val servingGrams: Double, val whole: Nutrients)

    /** [foods] by code (a food since deleted is absent: the recipe can't be made). */
    fun make(foods: Map<String, Food>, sizes: Map<String, Double> = Portions.HOUSEHOLD_ML): Made? {
        if (parts.isEmpty() || servings <= 0) return null
        val estimates = parts.map { p -> Nutrition.estimate(foods[p.code] ?: return null, p.quantity, p.unit, sizes = sizes) ?: return null }
        val whole = Nutrition.whole(estimates)
        val total = cookedGrams?.takeIf { it > 0 } ?: whole.grams
        if (total <= 0) return null
        return Made(whole.grams, total, whole.nutrients * (100 / total), total / servings, whole.nutrients)
    }

    fun encode(): String = JSONObject()
        .put("servings", servings)
        .put("cookedGrams", cookedGrams ?: JSONObject.NULL)
        .put("parts", JSONArray(parts.map { JSONObject().put("code", it.code).put("name", it.name).put("quantity", it.quantity).put("unit", it.unit) }))
        .toString()

    companion object {
        /** Null for anything unreadable: the food stays usable, just not editable as a recipe. */
        fun decode(text: String?): Recipe? = text?.let {
            runCatching {
                val j = JSONObject(it)
                val a = j.getJSONArray("parts")
                Recipe(
                    parts = (0 until a.length()).map { i ->
                        a.getJSONObject(i).let { p -> Part(p.getString("code"), p.getString("name"), p.getDouble("quantity"), p.getString("unit")) }
                    },
                    servings = j.getDouble("servings"),
                    cookedGrams = if (j.isNull("cookedGrams")) null else j.getDouble("cookedGrams"),
                )
            }.getOrNull()
        }
    }
}
