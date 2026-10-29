package com.yaksh.thali.log

import com.yaksh.thali.food.Candidate
import com.yaksh.thali.food.Food
import com.yaksh.thali.food.MatchResult
import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.food.Via
import com.yaksh.thali.parse.ParsedItem
import com.yaksh.thali.parse.PortionBasis
import com.yaksh.thali.parse.Sugar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** Confirmation-strip rules: what's highlighted, what blocks Save, what gets remembered. */
class DraftTest {

    private val roti = Food("R", "Plain roti/chapati", "roti", 40.0, Nutrients(300.0, 10.0, 50.0, 5.0, null))
    private val dal = Food("D1", "Dal tadka", "bowl", 450.0, Nutrients(100.0, 5.0, 12.0, 3.0, null))
    private val dalFry = Food("D2", "Dal fry", "bowl", 450.0, Nutrients(120.0, 5.0, 12.0, 5.0, null))
    private val cake = Food("C", "Pineapple cake", "cake", 900.0, Nutrients(350.0, 4.0, 50.0, 15.0, 30.0))
    private val chai = Food("T", "Tea (with milk)", "tea cup", 150.0, Nutrients(40.0, 1.0, 6.0, 1.0, 4.0))

    private fun parsed(name: String, q: Double, unit: String, basis: PortionBasis = PortionBasis.STATED, sugar: Sugar? = null) =
        ParsedItem(name, q, unit, basis, sugar)

    private fun matched(food: Food) = MatchResult.Matched(Candidate(food.code, food.name), Via.EXACT)
    private val dalAsk = MatchResult.Ambiguous(listOf(Candidate("D1", "Dal tadka"), Candidate("D2", "Dal fry")))

    @Test fun `stated and matched is a plain chip`() {
        val d = DraftItem(0, parsed("roti", 2.0, "piece"), matched(roti), roti)
        assertEquals(DraftState.OK, d.state)
        assertEquals(240.0, d.estimate!!.nutrients.kcal, 1e-9)
        assertFalse(d.teachesMemory)
    }

    @Test fun `an assumed amount or an ambiguous food is highlighted until touched`() {
        val assumed = DraftItem(0, parsed("dal", 1.0, "katori", PortionBasis.ASSUMED), matched(dal), dal)
        assertEquals(DraftState.CHECK, assumed.state)
        assertEquals(DraftState.OK, assumed.amount(1.0).state)

        val ask = DraftItem(1, parsed("dal", 1.0, "katori"), dalAsk, dal)
        assertEquals(DraftState.CHECK, ask.state)
        assertTrue(ask.teachesMemory)
        val picked = ask.pick(dalFry)
        assertEquals(DraftState.OK, picked.state)
        assertEquals(180.0, picked.estimate!!.nutrients.kcal, 1e-9)   // 150 g × 120/100
    }

    @Test fun `no food or no grams blocks save`() {
        val missing = DraftItem(0, parsed("chunda", 1.0, "tablespoon"), MatchResult.NotFound, null)
        assertEquals(DraftState.NEEDS_INPUT, missing.state)
        assertEquals("Not in the food list", missing.question)

        val wholeCake = DraftItem(1, parsed("cake", 1.0, "piece"), matched(cake), cake)
        assertEquals(DraftState.NEEDS_INPUT, wholeCake.state)
        assertEquals("How much is 1 piece?", wholeCake.question)
        assertTrue("piece" !in wholeCake.unitChoices())
        assertTrue("katori" in wholeCake.unitChoices())
        val fixed = wholeCake.amount(DraftItem.defaultQuantity("gram"), "gram")
        assertEquals(DraftState.OK, fixed.state)
        assertEquals(350.0, fixed.estimate!!.nutrients.kcal, 1e-9)

        val draft = Draft().append(listOf(DraftItem(2, parsed("roti", 1.0, "piece"), matched(roti), roti), wholeCake), "roti, cake")
        assertFalse(draft.canSave)
        assertTrue(draft.update(1) { it.amount(100.0, "gram") }.canSave)
        assertTrue(draft.remove(1).canSave)
    }

    @Test fun `removing the last item empties the draft and its sentence`() {
        val d = Draft().append(listOf(DraftItem(0, parsed("roti", 1.0, "piece"), matched(roti), roti)), "roti")
        assertEquals(Draft(), d.remove(0))
    }

    @Test fun `later sentences join the same draft`() {
        val a = Draft().append(listOf(DraftItem(0, parsed("roti", 1.0, "piece"), matched(roti), roti)), "ek roti")
        val b = a.append(listOf(DraftItem(1, parsed("chai", 1.0, "cup", sugar = Sugar.NONE), matched(chai), chai)), "aur chai")
        assertEquals(2, b.items.size)
        assertEquals("ek roti; aur chai", b.input)
        // 40 g roti 120 kcal + 150 ml chai 60 kcal less its 6 g free sugar (24 kcal).
        assertEquals(156.0, b.total.kcal, 1e-9)
    }

    @Test fun `saving snapshots numbers and the display name`() {
        val at = LocalDateTime.parse("2026-10-23T01:15")
        val e = DraftItem(0, parsed("roti", 2.0, "piece"), matched(roti), roti).toEntry(at, "2 roti")
        assertEquals(LocalDate.parse("2026-10-22"), e.day)
        assertEquals("Plain roti", e.foodName)
        assertEquals(80.0, e.grams, 1e-9)
        assertEquals(240.0, e.nutrients.kcal, 1e-9)
        assertEquals("roti", e.said)
        assertNull(e.sugar)
    }

    @Test fun `the stepper moves pieces by whole ones, measures by halves, grams by 25`() {
        assertEquals(3.0, DraftItem.stepped(2.0, "piece", up = true), 0.0)
        assertEquals(1.5, DraftItem.stepped(1.0, "katori", up = true), 0.0)
        assertEquals(1.0, DraftItem.stepped(0.5, "piece", up = true), 0.0)
        assertEquals(0.5, DraftItem.stepped(1.0, "piece", up = false), 0.0)
        assertEquals(0.5, DraftItem.stepped(0.5, "katori", up = false), 0.0)
        assertEquals(125.0, DraftItem.stepped(100.0, "gram", up = true), 0.0)
        assertEquals(25.0, DraftItem.stepped(25.0, "gram", up = false), 0.0)
    }

    @Test fun `switching unit resets the amount`() {
        val d = DraftItem(0, parsed("roti", 2.0, "piece"), matched(roti), roti).switchUnit("gram")
        assertEquals(100.0, d.quantity, 0.0)
        assertEquals(300.0, d.estimate!!.nutrients.kcal, 1e-9)
    }

    @Test fun `memory learns asks, not-founds and overrides, not untouched matches`() {
        assertFalse(DraftItem(0, parsed("dal", 1.0, "katori"), matched(dal), dal).teachesMemory)
        assertTrue(DraftItem(0, parsed("dal", 1.0, "katori"), matched(dal), dal).pick(dalFry).teachesMemory)
        assertTrue(DraftItem(0, parsed("dal", 1.0, "katori"), dalAsk, dal).teachesMemory)
        assertTrue(DraftItem(0, parsed("chunda", 1.0, "katori"), MatchResult.NotFound, null).pick(dal).teachesMemory)
        assertFalse(DraftItem(0, parsed("chunda", 1.0, "katori"), MatchResult.NotFound, null).teachesMemory)
    }

    @Test fun `a bigger bowl changes unsaved numbers`() {
        val d = Draft().append(listOf(DraftItem(0, parsed("dal", 1.0, "bowl"), matched(dal), dal)), "dal")
        assertEquals(300.0, d.total.kcal, 1e-9)
        assertEquals(450.0, d.withSizes(com.yaksh.thali.food.Portions.HOUSEHOLD_ML + ("bowl" to 450.0)).total.kcal, 1e-9)
    }

    @Test fun `editing a saved entry keeps its id, day, time and sentence`() {
        val at = LocalDateTime.parse("2026-10-22T13:00")
        val saved = DraftItem(0, parsed("dal", 1.0, "katori"), matched(dal), dal).toEntry(at, "dal chawal").copy(id = 7)
        val edited = DraftItem.fromEntry(saved, dal, com.yaksh.thali.food.Portions.HOUSEHOLD_ML).pick(dalFry).step(up = true)
        assertEquals(DraftState.OK, edited.state)
        val e = edited.applyTo(saved)
        assertEquals(7L, e.id)
        assertEquals(saved.day, e.day)
        assertEquals(at, e.loggedAt)
        assertEquals("dal chawal", e.input)
        assertEquals("D2", e.foodCode)
        assertEquals(1.5, e.quantity, 0.0)
        assertEquals(270.0, e.nutrients.kcal, 1e-9)   // 225 g × 120/100
    }

    @Test fun `a food from the list is chosen, in its first unit or its usual amount`() {
        val sizes = com.yaksh.thali.food.Portions.HOUSEHOLD_ML
        val d = DraftItem.fromList(3, roti, sizes)
        assertEquals(DraftState.OK, d.state)
        assertFalse(d.teachesMemory)
        assertEquals("Plain roti", d.parsed.name)
        assertEquals("piece", d.unit)
        assertEquals(1.0, d.quantity, 0.0)

        val usual = DraftItem.fromList(4, roti, sizes, RecentFood("R", "Plain roti", 2.0, "piece", null))
        assertEquals(2.0, usual.quantity, 0.0)
        assertEquals(240.0, usual.estimate!!.nutrients.kcal, 1e-9)
        // A unit the food can no longer be logged in falls back to the first one.
        val stale = DraftItem.fromList(5, roti, sizes, RecentFood("R", "Plain roti", 3.0, "handful", null))
        assertEquals("piece", stale.unit)
        assertEquals(1.0, stale.quantity, 0.0)
        // Sugar comes along for drinks.
        assertEquals(Sugar.NONE, DraftItem.fromList(6, chai, sizes, RecentFood("T", "Tea", 1.0, "cup", Sugar.NONE)).parsed.sugar)
    }

    @Test fun `a chutney or pickle INDB serves by the jar starts in spoons`() {
        val sizes = com.yaksh.thali.food.Portions.HOUSEHOLD_ML
        val chutney = Food("OSR098", "Green chutney", "glass jar", 24.0, Nutrients(80.0, 5.0, 10.0, 2.0, null))
        assertEquals("tablespoon", DraftItem.fromList(7, chutney, sizes).unit)
        val pickle = Food("ASC507", "Mango pickle (Aam ka achaar)", "jar", 10.0, Nutrients(300.0, 2.0, 10.0, 25.0, null))
        assertEquals("teaspoon", DraftItem.fromList(8, pickle, sizes).unit)
    }

    @Test fun `a user's food starts in its serving, or in grams without one`() {
        val sizes = com.yaksh.thali.food.Portions.HOUSEHOLD_ML
        val n = com.yaksh.thali.food.Nutrients(454.0, 7.0, 77.3, 13.0, null)
        fun mine(unit: String?, grams: Double?) =
            com.yaksh.thali.food.MyFood(1, "Parle G", n, unit, grams, "openfoodfacts:1", java.time.LocalDate.of(2026, 10, 22)).toFood()
        val bare = DraftItem.fromList(7, mine(null, null), sizes)
        assertEquals("gram", bare.unit)
        assertEquals(100.0, bare.quantity, 0.0)
        assertEquals(454.0, bare.estimate!!.nutrients.kcal, 1e-9)
        val packet = DraftItem.fromList(8, mine("packet", 80.0), sizes)
        assertEquals("packet", packet.unit)
        assertEquals(1.0, packet.quantity, 0.0)
    }

    @Test fun `list items save without the typed sentence`() {
        val typed = DraftItem(0, parsed("dal", 1.0, "katori"), matched(dal), dal)
        val listed = DraftItem.fromList(1, roti, com.yaksh.thali.food.Portions.HOUSEHOLD_ML)
        val d = Draft().append(listOf(typed), "dal").add(listed)
        assertEquals("dal", d.input)
        assertEquals("dal", d.inputFor(typed))
        assertEquals(DraftItem.LIST_INPUT, d.inputFor(listed))
        assertTrue(d.canSave)
    }
}
