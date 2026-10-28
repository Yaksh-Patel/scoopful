package com.yaksh.thali.online

import com.yaksh.thali.food.Candidate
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

    /** One product by barcode. Never [BarcodeLookup.Mine]: that's for the caller to check first. Never throws. */
    suspend fun product(code: String): BarcodeLookup
}

sealed interface OnlineSearch {
    /**
     * [skipped] = hits left out: no name, no energy, or none of the three macros. [unavailable]: a
     * source that failed while another answered, as a sentence ("USDA's shared key is used up…").
     */
    data class Found(val foods: List<OnlineFood>, val skipped: Int, val unavailable: List<String> = emptyList()) : OnlineSearch
    data class Failed(val message: String) : OnlineSearch
}

/** A scanned barcode, looked up. */
sealed interface BarcodeLookup {
    /** Already in My foods from an earlier scan: no network needed. */
    data class Mine(val candidate: Candidate) : BarcodeLookup
    data class Found(val food: OnlineFood) : BarcodeLookup
    /** On Open Food Facts, but without energy or any macro: the user types them from the label. */
    data class NoNumbers(val code: String, val name: String?) : BarcodeLookup
    data class NotFound(val code: String) : BarcodeLookup
    data class Failed(val message: String) : BarcodeLookup
}

/** Where an [OnlineFood] came from: its licence and how its numbers were made differ. */
enum class FoodOrigin(val label: String) { OFF("Open Food Facts"), USDA("USDA") }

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
    val fibreG: Double? = null,
    val cholesterolMg: Double? = null,
    /** One of [MyFood.SERVING_UNITS], only when the product page names one ("1 bar (50 g)"). */
    val servingUnit: String? = null,
    val servingGrams: Double? = null,
    val origin: FoodOrigin = FoodOrigin.OFF,
    /** What a saved food records as its source, when not Open Food Facts' ([MyFood.SOURCE_USDA] + id). */
    val sourceOverride: String? = null,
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

    val displayName: String get() = withBrand(name, brand)

    val source get() = sourceOverride ?: (MyFood.SOURCE_OFF + code)

    /** The add-a-food form, filled per 100 g. A missing macro stays empty, so the form asks for it. */
    fun toForm() = LabelForm(
        name = displayName,
        perServing = false,
        kcal = LabelForm.plain(kcal),
        protein = proteinG?.let(LabelForm::plain).orEmpty(),
        carbs = carbG?.let(LabelForm::plain).orEmpty(),
        fat = fatG?.let(LabelForm::plain).orEmpty(),
        sugar = addedSugarG?.let(LabelForm::plain).orEmpty(),
        fibre = fibreG?.let(LabelForm::plain).orEmpty(),
        cholesterol = cholesterolMg?.let(LabelForm::plain).orEmpty(),
        servingGrams = servingGrams?.let(LabelForm::plain).orEmpty(),
        servingUnit = servingUnit ?: MyFood.SERVING_UNITS.first(),
        source = source,
    )
}

/** The brand in front unless the name already says it ("Breakfast protein bar" → "Yoga Bar Breakfast protein bar"). */
internal fun withBrand(name: String, brand: String?): String {
    fun squash(s: String) = s.lowercase().filter(Char::isLetterOrDigit)
    return if (brand == null || squash(brand) in squash(name)) name else "$brand $name"
}
