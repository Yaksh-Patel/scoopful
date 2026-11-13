package com.yaksh.thali.log

import com.yaksh.thali.food.Nutrients
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.sql.DriverManager
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * [Suggestions] against its reference, `tools/suggest_dryrun.py`, on the same 8-week made-up log
 * (`test/resources/suggest/`, from `tools/fake_log.py`) and the real food DB's plates. Today's picks for every meal
 * and 21 days of following them must match the script's exactly. After changing a rule in the script, regenerate:
 *
 *     python3 -I tools/suggest_dryrun.py app/src/main/assets/thali-foods.db app/src/test/resources/suggest/fake-log.csv \
 *       --codes > app/src/test/resources/suggest/expected.json
 */
class SuggestionsParityTest {

    private val meals = listOf("breakfast" to Meal.MORNING, "lunch" to Meal.AFTERNOON, "dinner" to Meal.EVENING)
    private val times = listOf(LocalTime.of(8, 30), LocalTime.of(13, 30), LocalTime.of(20, 30))

    @Test fun `the engine picks what the dry-run script picks`() {
        val log = readLog()
        val parts = plateParts()
        val recipes = log.map { it.foodCode }.filter { it.startsWith("MY:") }.toSet()   // the script's stand-in
        val expected = JSONObject(javaClass.getResource("/suggest/expected.json")!!.readText())
        val now = LocalDateTime.parse(expected.getString("now"))
        val slots = expected.getJSONObject("slots")

        for ((name, meal) in meals) {
            val want = slots.getJSONObject(name)
            val s = Suggestions.next(log, now, meal, { parts[it].orEmpty() }, recipes)
            assertEquals("$name pool", want.getInt("pool"), s.pool)
            assertEquals("$name picks", sets(want.getJSONArray("picks")), s.picks.map { it.dishes })
            assertEquals("$name days", (0 until want.getJSONArray("days").length()).map { want.getJSONArray("days").getLong(it) },
                s.picks.map { it.daysAgo(now) })
        }

        // 21 days of eating every top pick, all three meals in turn, as the script does.
        val sim = log.toMutableList()
        var id = sim.maxOf { it.id }
        val eaten = meals.associate { it.second to mutableListOf<Set<String>>() }
        for (i in 0 until 21) {
            val day = now.toLocalDate().plusDays(i.toLong())
            for ((k, pair) in meals.withIndex()) {
                val at = day.atTime(times[k])
                val pick = Suggestions.next(sim, at, pair.second, { parts[it].orEmpty() }, recipes).picks.firstOrNull() ?: continue
                eaten.getValue(pair.second) += pick.dishes
                sim += pick.entries.map { it.copy(id = ++id, day = day, loggedAt = at) }
            }
        }
        for ((name, meal) in meals) {
            assertEquals("$name simulation", sets(slots.getJSONObject(name).getJSONArray("simulation")), eaten.getValue(meal))
        }
    }

    private fun sets(a: JSONArray) = (0 until a.length()).map { i ->
        val s = a.getJSONArray(i); (0 until s.length()).map { s.getString(it) }.toSet()
    }

    private fun plateParts(): Map<String, List<String>> {
        val db = File("src/main/assets/thali-foods.db")
        require(db.exists()) { "missing $db" }
        DriverManager.getConnection("jdbc:sqlite:${db.path}").use { c ->
            val out = linkedMapOf<String, MutableList<String>>()
            c.createStatement().executeQuery("SELECT composite_code, part_code FROM composite_parts ORDER BY composite_code, seq").use { r ->
                while (r.next()) out.getOrPut(r.getString(1)) { mutableListOf() } += r.getString(2)
            }
            return out
        }
    }

    /** The CSV export (backup/LogCsv.kt) back into entries. */
    private fun readLog(): List<LogEntry> {
        val rows = csv(javaClass.getResource("/suggest/fake-log.csv")!!.readText())
        val h = rows.first().withIndex().associate { (i, n) -> n to i }
        return rows.drop(1).mapIndexed { i, r ->
            fun d(col: String) = r[h.getValue(col)].toDoubleOrNull()
            val date = LocalDate.parse(r[h.getValue("date")])
            val time = LocalTime.parse(r[h.getValue("time")])
            val at = (if (time.hour < 4) date.plusDays(1) else date).atTime(time)
            LogEntry(
                id = i + 1L, day = date, loggedAt = at, foodCode = r[h.getValue("food_code")], foodName = r[h.getValue("food")],
                said = r[h.getValue("said")], quantity = d("quantity")!!, unit = r[h.getValue("unit")], sugar = null,
                grams = d("grams")!!, input = r[h.getValue("typed")],
                nutrients = Nutrients(d("kcal") ?: 0.0, d("protein_g") ?: 0.0, d("carbs_g") ?: 0.0, d("fat_g") ?: 0.0,
                    d("free_sugar_g"), d("fibre_g"), d("cholesterol_mg")),
            )
        }
    }

    /** RFC 4180, enough for LogCsv: quoted cells, doubled quotes, CRLF rows. */
    private fun csv(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                quoted && ch == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                ch == '"' -> quoted = !quoted
                !quoted && ch == ',' -> { row += cell.toString(); cell.clear() }
                !quoted && ch == '\n' -> { row += cell.toString().trimEnd('\r'); cell.clear(); rows += row; row = mutableListOf() }
                else -> cell.append(ch)
            }
            i++
        }
        return rows
    }
}
