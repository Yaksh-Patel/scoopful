package com.yaksh.thali.parse

import com.yaksh.thali.parse.PortionBasis.ASSUMED
import com.yaksh.thali.parse.PortionBasis.STATED
import com.yaksh.thali.parse.PortionBasis.VAGUE
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BasisRulesTest {

    private fun check(text: String, vararg expected: Pair<String, PortionBasis>) =
        assertEquals(text, expected.map { it.second }, BasisRules.derive(text, expected.map { it.first }))

    @Test
    fun `amount attaches to the food it sits next to`() {
        check("2 roti aur dal", "roti" to STATED, "dal" to ASSUMED)
        check("do idli ek vada sambar ke saath", "idli" to STATED, "vada" to STATED, "sambar" to ASSUMED)
        check("2 teaspoon sugar in chai", "sugar" to STATED, "chai" to ASSUMED)
    }

    @Test
    fun `trailing amounts, corrections and counts`() {
        check("chicken biryani, one plate", "chicken biryani" to STATED)
        check("mom made aloo paratha, I ate 2", "aloo paratha" to STATED)
        check("3 roti, sorry 2 roti", "roti" to STATED)
        check("had chai twice today", "chai" to STATED)
        check("200g paneer", "paneer" to STATED)
    }

    @Test
    fun `vague and assumed cases`() {
        check("a bowl of oats with milk", "oats" to STATED, "milk" to VAGUE)
        check("rice with dal", "rice" to ASSUMED, "dal" to ASSUMED)  // a side dish has a normal portion
        check("teen-chaar biscuit", "biscuit" to ASSUMED)           // midpoint taken, user confirms
        check("around 4pm ate some bhel puri", "bhel puri" to VAGUE)
        check("roti sabzi", "roti" to VAGUE, "sabzi" to ASSUMED)
        check("post workout: 1 banana and a protein shake", "banana" to STATED, "protein shake" to ASSUMED)
        check("omlet", "omelette" to ASSUMED)
        check("ek omelette 2 ande ka", "omelette" to STATED)
    }

    /** Written from CONVENTIONS.md before the rules ever ran on them (out-of-sample). */
    @Test
    fun `unseen phrasings`() {
        check("3 chapati with ghee", "roti" to STATED, "ghee" to VAGUE)
        check("dal makhani aur 2 naan", "dal makhani" to ASSUMED, "naan" to STATED)
        check("ek katori rajma, chawal", "rajma" to STATED, "rice" to ASSUMED)
        check("chai and 4 marie biscuits", "chai" to ASSUMED, "biscuit" to STATED)
        check("2 glass lassi", "lassi" to STATED)
        check("khichdi with dahi", "khichdi" to ASSUMED, "curd" to ASSUMED)
        check("paneer tikka 6 pieces", "paneer tikka" to STATED)
        check("bread with jam", "bread" to ASSUMED, "jam" to VAGUE)
        check("some namkeen", "namkeen" to VAGUE)
        check("dosa aur chutney", "dosa" to ASSUMED, "chutney" to ASSUMED)
        check("cornflakes with milk, 1 banana", "cornflakes" to ASSUMED, "milk" to VAGUE, "banana" to STATED)
        check("half plate biryani aur raita", "biryani" to STATED, "raita" to ASSUMED)
        check("kuch biscuit", "biscuit" to VAGUE)
        check("1 cup coffee without sugar", "coffee" to STATED)
        check("upma, 2 idli", "upma" to ASSUMED, "idli" to STATED)
    }

    /** Parity with the Python prototype: 356/362 (98.3%); 359/365 since the two protein-powder rows (2026-10-28), all 3 items right. */
    @Test
    fun `golden set accuracy holds`() = assertGolden { it }

    /** p5 derives basis from normalised text ("do kele" -> "2 kele"); accuracy must survive that. */
    @Test
    fun `golden set accuracy holds on p5-normalised text`() = assertGolden {
        TextRules.normalizePhrases(TextRules.normalizeHindiIntegers(TextRules.normalizeNumbers(it)))
    }

    private fun assertGolden(prepare: (String) -> String) {
        val golden = File("../evals/golden.jsonl")
        var ok = 0
        var total = 0
        // Fresh rows are the out-of-sample test set: never part of a tuned threshold.
        golden.readLines().filter { it.isNotBlank() }.map(::JSONObject).filter { !it.optBoolean("fresh") }.forEach { row ->
            val expect = row.getJSONArray("expect")
            if (expect.length() == 0) return@forEach
            val names = (0 until expect.length()).map { expect.getJSONObject(it).getString("name") }
            val want = (0 until expect.length()).map { expect.getJSONObject(it).getString("basis").uppercase() }
            BasisRules.derive(prepare(row.getString("input")), names).zip(want).forEach { (got, w) ->
                total++
                if (got.name == w) ok++
            }
        }
        assertTrue("basis accuracy $ok/$total", ok >= 359 && total == 365)
    }
}
