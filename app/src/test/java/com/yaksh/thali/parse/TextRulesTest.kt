package com.yaksh.thali.parse

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TextRulesTest {

    private fun item(name: String, q: Double = 1.0, unit: String = "piece") = ParsedItem(name, q, unit, PortionBasis.STATED)

    @Test
    fun `a sentence searched without its amounts and units`() {
        assertEquals("lassi", TextRules.searchQuery("ek glass lassi"))
        assertEquals("rajma chawal", TextRules.searchQuery("Aadha katori rajma chawal."))
        assertEquals("roti dal tadka", TextRules.searchQuery("2 roti, dal tadka"))
        assertEquals("paneer", TextRules.searchQuery("200g paneer"))
        assertEquals("poha", TextRules.searchQuery("1.5 bowls of poha"))
        assertEquals("bread", TextRules.searchQuery("do double roti"))
        assertEquals("2 katori", TextRules.searchQuery("2 katori"))  // nothing else left: the sentence
    }

    @Test
    fun `hindi fraction words become digits`() {
        assertEquals("2.5 roti aur sabzi", TextRules.normalizeNumbers("dhai roti aur sabzi"))
        assertEquals("1.75 glass doodh", TextRules.normalizeNumbers("paune do glass doodh"))
        assertEquals("2.25 roti", TextRules.normalizeNumbers("sawa do roti"))
        assertEquals("1.25 katori chawal", TextRules.normalizeNumbers("sawa katori chawal"))
        assertEquals("0.75 glass lassi", TextRules.normalizeNumbers("paune glass lassi"))
        assertEquals("0.5 katori dal", TextRules.normalizeNumbers("aadha katori dal"))
        assertEquals("0.75 katori dal", TextRules.normalizeNumbers("teen chauthai katori dal"))
        assertEquals("do kele khaye", TextRules.normalizeNumbers("do kele khaye"))  // plain numbers untouched
    }

    @Test
    fun `hindi integers and fixed phrases, p5`() {
        assertEquals("2 kele khaye", TextRules.normalizeHindiIntegers("do kele khaye"))
        assertEquals("1 glass doodh", TextRules.normalizeHindiIntegers("ek glass doodh"))
        assertEquals("do you have roti", TextRules.normalizeHindiIntegers("do you have roti"))  // English "do"
        assertEquals("1-2 idli", TextRules.normalizeHindiIntegers("ek-do idli"))  // range still a range
        assertEquals("bread 2 slice", TextRules.normalizePhrases("double roti 2 slice"))
    }

    /** Foods absent from the golden set, expected units written from CONVENTIONS.md first. */
    @Test
    fun `default units on unseen foods`() {
        val cases = mapOf(
            "uttapam" to "piece", "kachori" to "piece", "veg fried rice" to "plate", "tomato soup" to "bowl",
            "fruit salad" to "bowl", "masala chai" to "cup", "rose milk" to "glass", "mango juice" to "glass",
            "garlic naan" to "piece", "paneer bhurji" to "katori", "egg curry" to "katori",
            "veg pulao" to "plate", "chicken soup" to "bowl", "besan ladoo" to "piece", "aloo matar" to "katori",
        )
        val wrong = cases.filter { (food, unit) -> DefaultUnits.forFood(food) != unit }
            .map { (food, unit) -> "$food: ${DefaultUnits.forFood(food)} ≠ $unit" }
        assertTrue("unseen default units wrong: $wrong", wrong.isEmpty())
    }

    @Test
    fun `hindi filler words are stripped from names`() {
        assertEquals("doodh haldi", TextRules.cleanName("doodh haldi wala"))
        assertEquals("aloo paratha", TextRules.cleanName("Aloo ka Paratha"))
        assertEquals("ande", TextRules.cleanName("ande ka"))
        assertEquals("kadhi", TextRules.cleanName("kadhi"))  // "ka" inside a word is not a filler
    }

    @Test
    fun `litres and kilos are converted`() {
        assertEquals(1000.0, TextRules.fixMeasures("1 litre buttermilk", listOf(item("chaas", 1.0, "millilitre")))[0].quantity, 0.0)
        assertEquals(500.0, TextRules.fixMeasures("half kg watermelon", listOf(item("watermelon", 0.5, "gram")))[0].quantity, 0.0)
        assertEquals(300.0, TextRules.fixMeasures("300 ml milk", listOf(item("milk", 300.0, "millilitre")))[0].quantity, 0.0)
    }

    @Test
    fun `an omelette is counted in eggs`() {
        val out = TextRules.fixOmelette("ek omelette 2 ande ka", listOf(item("omelette"), item("ande", 2.0)))
        assertEquals(listOf(item("omelette", 2.0, "egg")), out)
        assertEquals(2.0, TextRules.fixOmelette("omlet", listOf(item("omelette")))[0].quantity, 0.0)
    }

    @Test
    fun `corrections keep the last version of a repeated food`() {
        val out = TextRules.applyCorrections("3 roti, sorry 2 roti", listOf(item("roti", 3.0), item("roti", 2.0)))
        assertEquals(listOf(item("roti", 2.0)), out)
        // no correction word: both kept
        assertEquals(2, TextRules.applyCorrections("2 roti and later 1 roti", listOf(item("roti", 2.0), item("roti"))).size)
    }

    @Test
    fun `do kele is a log, not a question`() {
        assertFalse(JunkRules.isQuestion("do kele khaye"))
        assertTrue(JunkRules.isQuestion("do I need protein?"))  // still caught by the question mark
    }

    /**
     * Default units vs the golden set, wherever the user didn't name a unit. The measurement is
     * the test: if a table edit makes it worse, this fails.
     */
    @Test
    fun `default unit table matches the conventions`() {
        var ok = 0
        var covered = 0
        var total = 0
        val misses = mutableListOf<String>()
        File("../evals/golden.jsonl").readLines().filter { it.isNotBlank() }.map(::JSONObject)
            .filter { !it.optBoolean("fresh") }  // out-of-sample rows never set a threshold
            .forEach { row ->
            val expect = row.getJSONArray("expect")
            for (i in 0 until expect.length()) {
                val e = expect.getJSONObject(i)
                if (e.isNull("unit")) continue
                val name = e.getString("name")
                if (BasisRules.hasExplicitUnit(row.getString("input"), name)) continue
                total++
                val got = DefaultUnits.forFood(name) ?: continue
                covered++
                if (got == e.getString("unit")) ok++ else misses += "$name: $got ≠ ${e.getString("unit")}"
            }
        }
        println("default units: $ok/$covered correct where covered, $covered/$total covered. misses: $misses")
        assertTrue("default units $ok/$covered, misses $misses", covered >= total * 0.9 && ok >= covered * 0.95)
    }
}
