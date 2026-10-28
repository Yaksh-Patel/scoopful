package com.yaksh.thali.food

import java.time.LocalDate

/**
 * A food the user added, from a nutrition label or Open Food Facts. Kept in the log DB, not
 * the bundled food DB: it's user data, so it's backed up and survives a food-DB rebuild.
 *
 * Its code is `MY:<id>`, so log entries, choice memory and recents treat it like any other food.
 * Ids are never reused (AUTOINCREMENT): a remembered `MY:3` must not come back as a different food.
 */
data class MyFood(
    /** 0 until saved. */
    val id: Long = 0,
    val name: String,
    val per100g: Nutrients,
    /** One of [SERVING_UNITS], or null when the label gives no serving. */
    val servingUnit: String?,
    val servingGrams: Double?,
    /** [SOURCE_LABEL]; [SOURCE_OFF] + barcode; [SOURCE_BARCODE] + barcode (typed from a scanned packet's label); or [SOURCE_RECIPE]. */
    val source: String,
    val created: LocalDate,
    /** A home recipe's ingredients ([SOURCE_RECIPE]); its numbers above are what they came to when saved. */
    val recipe: Recipe? = null,
) {
    val code get() = PREFIX + id

    /**
     * The serving goes in [Food.unitGrams], so it holds whatever its size: the user read it off the
     * packet, so [Portions]' one-item limits (meant for INDB recipe yields) don't apply.
     */
    fun toFood() = Food(
        code = code,
        name = name,
        servingUnit = servingUnit,
        servingGrams = servingGrams,
        per100g = per100g,
        unitGrams = if (servingUnit != null && servingGrams != null) mapOf(servingUnit to servingGrams) else emptyMap(),
    )

    companion object {
        const val PREFIX = "MY:"
        const val SOURCE_LABEL = "label"
        const val SOURCE_OFF = "openfoodfacts:"
        const val SOURCE_BARCODE = "barcode:"
        const val SOURCE_RECIPE = "recipe"
        /** USDA FoodData Central: `usda:<fdcId>`, plus `@<barcode>` for a branded packet (chunk follow-up, 2026-10-28). */
        const val SOURCE_USDA = "usda:"

        /** The barcode a food was saved from, so scanning the packet again finds it. Leading zeros dropped (UPC-A = EAN-13 with a 0). */
        fun barcodeOf(source: String): String? =
            if (source.startsWith(SOURCE_USDA)) source.substringAfter('@', "").takeIf { it.isNotEmpty() }?.let(::normalBarcode)
            else listOf(SOURCE_OFF, SOURCE_BARCODE).firstOrNull(source::startsWith)
                ?.let { normalBarcode(source.removePrefix(it)) }

        fun normalBarcode(code: String): String = code.trim().trimStart('0')

        /** The page for a food from Open Food Facts or USDA; null for anything else. */
        fun sourceLink(source: String): String? = when {
            source.startsWith(SOURCE_OFF) -> source.removePrefix(SOURCE_OFF).takeIf { it.isNotEmpty() }
                ?.let { "https://world.openfoodfacts.org/product/$it" }
            source.startsWith(SOURCE_USDA) -> source.removePrefix(SOURCE_USDA).substringBefore('@').takeIf { it.isNotEmpty() }
                ?.let { "https://fdc.nal.usda.gov/food-details/$it/nutrients" }
            else -> null
        }

        /**
         * Units a serving can be called. All in the parser's vocabulary, so "2 packets" finds it.
         * No katori/glass/cup/spoon: those are the user's own containers ([Portions.HOUSEHOLD_ML]),
         * and a food-specific size would override them.
         */
        val SERVING_UNITS = listOf("piece", "packet", "slice", "plate")

        fun isMine(code: String) = code.startsWith(PREFIX)
    }
}

/** Where [FoodDatabase] gets the user's foods. [MyFoodSource.myFoodsVersion] changes on every write. */
interface MyFoodSource {
    val myFoodsVersion: Long
    suspend fun myFoods(): List<MyFood>
}
