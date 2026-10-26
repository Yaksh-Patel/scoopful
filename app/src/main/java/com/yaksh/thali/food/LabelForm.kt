package com.yaksh.thali.food

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * The "add a food" form, as typed: a nutrition label read per 100 g or per serving. Strings, so
 * the form shows exactly what was typed; [toMyFood] turns it into per-100 g numbers.
 *
 * [hints] are shown, never enforced: a label can be odd and still right.
 */
data class LabelForm(
    val name: String = "",
    val perServing: Boolean = false,
    /** Grams in one serving. Required when [perServing]; optional otherwise. */
    val servingGrams: String = "",
    val servingUnit: String = MyFood.SERVING_UNITS.first(),
    val kcal: String = "",
    val protein: String = "",
    val carbs: String = "",
    val fat: String = "",
    /** "Added sugar" on Indian labels; optional. */
    val sugar: String = "",
    /** Dietary fibre in g; optional: many Indian labels leave it out, and then it's unknown, never 0. */
    val fibre: String = "",
    /** Cholesterol in mg, as labels give it; optional. */
    val cholesterol: String = "",
    /** Where the numbers came from: [MyFood.SOURCE_LABEL], or a product on Open Food Facts. */
    val source: String = MyFood.SOURCE_LABEL,
) {
    private val serving: Double? get() = number(servingGrams)?.takeIf { it > 0 }

    /** What the typed numbers are multiplied by to make them per 100 g. Null until it can be known. */
    private val scale: Double?
        get() = if (perServing) serving?.let { 100 / it } else 1.0

    /** Per 100 g, or null while something required is missing or unreadable. */
    fun per100g(): Nutrients? {
        val k = scale ?: return null
        val values = listOf(kcal, protein, carbs, fat).map { number(it) ?: return null }
        val (s, fb, ch) = listOf(sugar, fibre, cholesterol).map { if (it.isBlank()) null else number(it) ?: return null }
        return Nutrients(values[0], values[1], values[2], values[3], s, fb, ch) * k
    }

    /** What still stops Save, in form order; empty when it can be saved. */
    fun missing(): List<String> = buildList {
        if (name.isBlank()) add("a name")
        if (perServing && serving == null) add("the serving size in grams")
        listOf("energy" to kcal, "protein" to protein, "carbs" to carbs, "fat" to fat)
            .filter { number(it.second) == null }.forEach { add(it.first) }
        if (sugar.isNotBlank() && number(sugar) == null) add("a number for added sugar")
        if (fibre.isNotBlank() && number(fibre) == null) add("a number for fibre")
        if (cholesterol.isNotBlank() && number(cholesterol) == null) add("a number for cholesterol")
        if (!perServing && servingGrams.isNotBlank() && serving == null) add("a number for the serving size")
    }

    /** Things worth a second look. The Atwater check is the one `build_db.py` gates INDB rows on. */
    fun hints(): List<String> {
        val n = per100g() ?: return emptyList()
        return buildList {
            val atwater = 4 * n.proteinG + 4 * n.carbG + 9 * n.fatG
            if (atwater > 0 && (n.kcal == 0.0 || abs(atwater / n.kcal - 1) > ATWATER_TOLERANCE)) {
                // In the label's own terms: per serving when typed per serving.
                val said = number(kcal)!!.roundToLong()
                add("Protein, carbs and fat come to about ${(atwater / scale!!).roundToLong()} kcal, not $said. Worth checking the label.")
            }
            if (n.proteinG + n.carbG + n.fatG > 100.5) {
                add(
                    if (perServing) "That's more than 100 g of protein, carbs and fat in every 100 g. Is the serving size right?"
                    else "That's more than 100 g of protein, carbs and fat in 100 g. Are these numbers per serving?",
                )
            }
            if ((n.freeSugarG ?: 0.0) > n.carbG + 0.05) add("Added sugar is more than total carbs.")
            // Egg yolk, the richest everyday food, has about 1,100 mg per 100 g.
            if ((n.cholesterolMg ?: 0.0) > MAX_CHOLESTEROL_MG) add("That's more cholesterol than egg yolk. Labels give it in mg: is it?")
        }
    }

    /** The food to save, or null while [missing] isn't empty. */
    fun toMyFood(id: Long = 0, source: String = this.source, created: LocalDate = LocalDate.now()): MyFood? {
        if (missing().isNotEmpty()) return null
        val n = per100g() ?: return null
        val g = serving
        return MyFood(id, name.trim(), n, servingUnit.takeIf { g != null }, g, source, created)
    }

    companion object {
        /** Same as `ATWATER_GATE` in tools/build_db.py. */
        const val ATWATER_TOLERANCE = 0.25

        /** Per 100 g: above egg yolk's ~1,100 mg (USDA), the label was probably read in the wrong unit. */
        const val MAX_CHOLESTEROL_MG = 1200.0

        /** A saved food, back in the form for editing: per 100 g, its serving kept. */
        fun of(f: MyFood) = LabelForm(
            name = f.name,
            perServing = false,
            servingGrams = f.servingGrams?.let(::plain).orEmpty(),
            servingUnit = f.servingUnit ?: MyFood.SERVING_UNITS.first(),
            kcal = plain(f.per100g.kcal),
            protein = plain(f.per100g.proteinG),
            carbs = plain(f.per100g.carbG),
            fat = plain(f.per100g.fatG),
            sugar = f.per100g.freeSugarG?.let(::plain).orEmpty(),
            fibre = f.per100g.fibreG?.let(::plain).orEmpty(),
            cholesterol = f.per100g.cholesterolMg?.let(::plain).orEmpty(),
            source = f.source,
        )

        /** "12", "12.5", "0.25": no trailing zeros, at most 2 decimals. */
        fun plain(x: Double): String = "%.2f".format(java.util.Locale.ROOT, x).trimEnd('0').trimEnd('.')

        /** A non-negative number; a decimal comma is read as a point. */
        fun number(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 && it.isFinite() }
    }
}
