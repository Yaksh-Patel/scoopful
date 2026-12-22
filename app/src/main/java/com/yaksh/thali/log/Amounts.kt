package com.yaksh.thali.log

import kotlin.math.abs
import kotlin.math.roundToLong

/** How amounts and food names read on screen: "2 × Plain roti", "½ katori Dal tadka", "200 g Poha". */
object Amounts {

    private val FRACTIONS = mapOf(0.25 to "¼", 0.5 to "½", 0.75 to "¾")
    private val SPELLING_ALTERNATIVE = Regex("""(\p{L}+)/\p{L}+""")

    /** 0.5 → "½", 1.5 → "1½", 2 → "2", 0.3 → "0.3". */
    fun quantity(q: Double): String {
        val whole = q.toLong()
        val frac = q - whole
        FRACTIONS.entries.firstOrNull { abs(it.key - frac) < 1e-6 }?.let { return (if (whole > 0) "$whole" else "") + it.value }
        if (abs(frac) < 1e-6) return "$whole"
        return "%.2f".format(q).trimEnd('0').trimEnd('.')
    }

    /** The amount part of a label. Counted things read "2 ×"; measures keep their unit. */
    fun amount(quantity: Double, unit: String): String = when (unit) {
        "piece" -> "${quantity(quantity)} ×"
        "gram" -> "${quantity(quantity)} g"
        "millilitre" -> "${quantity(quantity)} ml"
        else -> "${quantity(quantity)} $unit"
    }

    /** The amount on its own, unit spelled out: "1 piece", "100 g", "1 katori". */
    fun measure(quantity: Double, unit: String): String = if (unit == "piece") "${quantity(quantity)} piece" else amount(quantity, unit)

    fun label(quantity: Double, unit: String, foodName: String) = "${amount(quantity, unit)} ${foodLabel(foodName)}"

    /**
     * Database name → display name. INDB lists spelling alternatives with a slash
     * ("Potato parantha/paratha", "Bhindi sabzi/sabji"); show the first.
     */
    fun foodLabel(name: String): String = name.replace(SPELLING_ALTERNATIVE, "$1").trim()

    fun kcal(kcal: Double): String = "%,d".format(kcal.roundToLong())

    fun grams(g: Double): String = if (g < 10) "%.1f".format(g) else "%,d".format(g.roundToLong())

    /** Whole milligrams: cholesterol. */
    fun mg(mg: Double): String = "%,d".format(mg.roundToLong())

    /** "4.2 g", or "–" when unknown: never a guess. */
    fun fibre(g: Double?): String = g?.let { "${if (it < 0.05) "0" else grams(it)} g" } ?: UNKNOWN

    /** "120 mg", or "–" when unknown. */
    fun cholesterol(mg: Double?): String = mg?.let { "${mg(it)} mg" } ?: UNKNOWN

    const val UNKNOWN = "–"

    /** "1 item", "3 items". */
    fun plural(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"
}
