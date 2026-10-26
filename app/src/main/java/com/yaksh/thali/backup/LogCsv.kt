package com.yaksh.thali.backup

import com.yaksh.thali.log.LogEntry
import com.yaksh.thali.log.Repeats
import com.yaksh.thali.log.WeightEntry
import java.time.LocalDate
import java.util.Locale

/**
 * The log as CSV (chunk 33), for a spreadsheet: one row per item, every tracked nutrient a column.
 * An unknown figure is an empty cell, never 0. Numbers use a point and no grouping, whatever the
 * phone's language, so any spreadsheet reads them.
 */
object LogCsv {

    val HEADER = listOf(
        "date", "time", "meal", "food", "quantity", "unit", "grams", "kcal", "protein_g", "carbs_g", "fat_g",
        "free_sugar_g", "fibre_g", "cholesterol_mg", "food_code", "said", "typed",
    )

    fun entries(entries: List<LogEntry>): String = table(HEADER, entries.sortedWith(compareBy({ it.day }, { it.loggedAt }, { it.id })).map { e ->
        val n = e.nutrients
        listOf(
            e.day.toString(), e.loggedAt.toLocalTime().withNano(0).toString(), Repeats.mealName(e.meal), e.foodName,
            num(e.quantity), e.unit, num(e.grams), num(n.kcal), num(n.proteinG), num(n.carbG), num(n.fatG),
            num(n.freeSugarG), num(n.fibreG), num(n.cholesterolMg), e.foodCode, e.said, e.input,
        )
    })

    fun weights(weights: List<WeightEntry>): String =
        table(listOf("date", "kg"), weights.sortedBy { it.day }.map { listOf(it.day.toString(), num(it.kg)) })

    fun water(water: Map<LocalDate, Double>): String =
        table(listOf("date", "ml"), water.toSortedMap().map { (d, ml) -> listOf(d.toString(), num(ml)) })

    private fun table(header: List<String>, rows: List<List<String>>) =
        (listOf(header) + rows).joinToString("\r\n", postfix = "\r\n") { r -> r.joinToString(",", transform = ::cell) }

    /** Up to 2 decimals, trailing zeros dropped; empty for unknown. */
    private fun num(x: Double?): String =
        x?.let { "%.2f".format(Locale.ROOT, it).trimEnd('0').trimEnd('.') }.orEmpty()

    /** RFC 4180: quoted when it holds a comma, quote or line break; quotes doubled. */
    private fun cell(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
}
