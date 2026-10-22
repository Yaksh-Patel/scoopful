package com.yaksh.thali.online

import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.food.MyFood
import kotlin.math.abs

/**
 * Packaged foods from an online database, found by name. Behind an interface like `MealParser`,
 * so no network type reaches the UI. A pick is never logged straight from here: it becomes a
 * [LabelForm] the user confirms, saved to My foods, so it works offline from then on.
 */
interface OnlineFoods {
    /** Never throws (except cancellation): any failure is [OnlineSearch.Failed] with a sentence to show. */
    suspend fun search(query: String): OnlineSearch
}

sealed interface OnlineSearch {
    /** [skipped] = hits left out: no name, no energy, or none of the three macros. */
    data class Found(val foods: List<OnlineFood>, val skipped: Int) : OnlineSearch
    data class Failed(val message: String) : OnlineSearch
}

/** One product, per 100 g, as the database has it. A missing macro is null, never 0. */
data class OnlineFood(
    val code: String,
    val name: String,
    val brand: String?,
    /** Pack size as written on it, e.g. "80g". */
    val quantity: String?,
    val kcal: Double,
    val proteinG: Double?,
    val carbG: Double?,
    val fatG: Double?,
    /** Added sugar only; total sugars are not free sugar, so they're not used. */
    val addedSugarG: Double?,
) {
    val complete get() = proteinG != null && carbG != null && fatG != null

    /** Energy agrees with 4P + 4C + 9F, the same check as the label form and `build_db.py`. */
    val addsUp: Boolean
        get() {
            if (!complete) return false
            val atwater = 4 * proteinG!! + 4 * carbG!! + 9 * fatG!!
            if (atwater == 0.0) return kcal < 5
            return kcal > 0 && abs(atwater / kcal - 1) <= LabelForm.ATWATER_TOLERANCE
        }

    /** The brand in front unless the name already says it ("Breakfast protein bar" → "Yoga Bar Breakfast protein bar"). */
    val displayName: String
        get() = if (brand == null || squash(brand) in squash(name)) name else "$brand $name"

    val source get() = MyFood.SOURCE_OFF + code

    /** The add-a-food form, filled per 100 g. A missing macro stays empty, so the form asks for it. */
    fun toForm() = LabelForm(
        name = displayName,
        perServing = false,
        kcal = LabelForm.plain(kcal),
        protein = proteinG?.let(LabelForm::plain).orEmpty(),
        carbs = carbG?.let(LabelForm::plain).orEmpty(),
        fat = fatG?.let(LabelForm::plain).orEmpty(),
        sugar = addedSugarG?.let(LabelForm::plain).orEmpty(),
        source = source,
    )

    private fun squash(s: String) = s.lowercase().filter(Char::isLetterOrDigit)
}
