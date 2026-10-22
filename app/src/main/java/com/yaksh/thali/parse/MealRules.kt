package com.yaksh.thali.parse

/** What a model reports for one item before the code-side rules run. */
data class RawItem(val name: String, val quantity: Double, val unit: String)

/**
 * The code-side half of every parser since p6-final: text normalised before the model sees it,
 * then basis, default units, measures, omelette eggs, corrections, junk and sugar decided in code.
 * Nano and the cloud parser share it, so an eval difference between them is the model's alone.
 */
object MealRules {

    /** The text a model should see, or null for a question: answer empty without calling one. */
    fun prepare(raw: String): String? =
        if (JunkRules.isQuestion(raw)) null
        else TextRules.normalizePhrases(TextRules.normalizeHindiIntegers(TextRules.normalizeNumbers(raw)))

    /** [t] is what [prepare] returned; [raw] is the model's items in order of mention. */
    fun finish(t: String, raw: List<RawItem>): List<ParsedItem> {
        val names = raw.map { TextRules.cleanName(it.name) }
        val bases = BasisRules.derive(t, names)
        var items = raw.mapIndexed { i, it ->
            val unit = if (BasisRules.hasExplicitUnit(t, names[i])) it.unit
            else DefaultUnits.forFood(names[i]) ?: it.unit
            repairedItem(names[i], it.quantity, unit, bases[i].name.lowercase(), null)
        }
        items = TextRules.fixMeasures(t, items)
        items = TextRules.fixOmelette(t, items)
        items = TextRules.applyCorrections(t, items)
        return SugarRules.apply(t, JunkRules.dropNonFood(items))
    }
}
