package com.yaksh.thali.log

import com.yaksh.thali.food.Food
import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.food.Portions
import com.yaksh.thali.parse.Sugar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** "Same as yesterday's lunch" and the usual-food chips on Today. */
class RepeatsTest {

    private var id = 0L
    private fun e(code: String, at: String, q: Double = 1.0, unit: String = "piece", sugar: Sugar? = null) = LogEntry(
        id = ++id, day = Days.logDay(LocalDateTime.parse(at)), loggedAt = LocalDateTime.parse(at), foodCode = code,
        foodName = code, said = code, quantity = q, unit = unit, sugar = sugar, grams = 0.0,
        nutrients = Nutrients(999.0, 0.0, 0.0, 0.0, null), input = "2 $code",
    )

    private val day = LocalDate.parse("2026-10-24")
    private val yesterday = listOf(
        e("poha", "2026-10-23T08:10"),
        e("roti", "2026-10-23T13:05", 3.0), e("dal", "2026-10-23T13:05", 1.0, "katori"),
        e("chai", "2026-10-23T17:30", sugar = Sugar.LESS), e("khichdi", "2026-10-23T21:00", 1.0, "bowl"),
        e("biscuit", "2026-10-24T01:30", 2.0),  // after midnight: still the 23rd's evening
    )

    @Test fun `the meal a save would land in, from the day before`() {
        val c = Repeats.mealCopy(day, LocalDateTime.parse("2026-10-24T13:40"), yesterday, emptyList())!!
        assertEquals(Meal.AFTERNOON, c.meal)
        assertEquals(day.minusDays(1), c.from)
        assertEquals(listOf("roti", "dal"), c.entries.map { it.foodCode })
    }

    @Test fun `across 04 00 the evening is still the evening, with its 1 am snack`() {
        // 02:00 on the 25th is the 24th's evening: copy the 23rd's evening, biscuits included.
        val c = Repeats.mealCopy(day, LocalDateTime.parse("2026-10-25T02:00"), yesterday, emptyList())!!
        assertEquals(Meal.EVENING, c.meal)
        assertEquals(listOf("chai", "khichdi", "biscuit"), c.entries.map { it.foodCode })
        // 04:30 is a new day's morning: from the 24th, which has nothing logged here.
        assertNull(Repeats.mealCopy(day.plusDays(1), LocalDateTime.parse("2026-10-25T04:30"), yesterday, emptyList()))
    }

    @Test fun `a past day copies from the day before it, in the meal of now`() {
        val c = Repeats.mealCopy(day, LocalDateTime.parse("2026-10-27T09:00"), yesterday, emptyList())!!
        assertEquals(Meal.MORNING, c.meal)
        assertEquals(listOf("poha"), c.entries.map { it.foodCode })
    }

    @Test fun `nothing to offer once the meal is already there`() {
        val now = LocalDateTime.parse("2026-10-24T13:40")
        val copied = listOf(e("roti", "2026-10-24T13:41", 3.0), e("dal", "2026-10-24T13:41"))
        assertNull(Repeats.mealCopy(day, now, yesterday, copied))
        // Half of it eaten again is still worth offering.
        assertEquals(2, Repeats.mealCopy(day, now, yesterday, copied.take(1))!!.entries.size)
        // The same foods in another meal don't count.
        val atBreakfast = listOf(e("roti", "2026-10-24T08:00"), e("dal", "2026-10-24T08:00"))
        assertEquals(2, Repeats.mealCopy(day, now, yesterday, atBreakfast)!!.entries.size)
        // An empty meal yesterday: no chip.
        assertNull(Repeats.mealCopy(day, now, yesterday.filter { it.meal != Meal.AFTERNOON }, emptyList()))
    }

    @Test fun `a copied item keeps food, amount and sugar, recomputes numbers, and records where it came from`() {
        val roti = Food("roti", "Plain roti/chapati", "roti", 40.0, Nutrients(300.0, 10.0, 50.0, 5.0, null))
        val chai = Food("chai", "Tea (with milk)", "tea cup", 150.0, Nutrients(40.0, 1.0, 6.0, 1.0, 4.0))
        val items = listOf(
            DraftItem.copied(1, yesterday[1], roti, Portions.HOUSEHOLD_ML),
            DraftItem.copied(2, yesterday[3], chai, Portions.HOUSEHOLD_ML),
        )
        assertEquals(3.0, items[0].quantity, 0.0)
        assertEquals("piece", items[0].unit)
        assertEquals(360.0, items[0].estimate!!.nutrients.kcal, 1e-9)  // today's numbers, not the snapshot's 999
        assertEquals(Sugar.LESS, items[1].parsed.sugar)
        assertEquals(DraftState.OK, items[0].state)
        assertFalse(items[0].teachesMemory)
        val d = Draft().add(*items.toTypedArray())
        assertEquals(DraftItem.COPIED_INPUT, d.inputFor(items[0]))
        val saved = items[0].toEntry(LocalDateTime.parse("2026-10-24T13:40"), d.inputFor(items[0]))
        assertEquals(day, saved.day)
        assertEquals("roti", saved.said)
    }

    @Test fun `usuals put this meal's foods first, then the rest, each once`() {
        val log = listOf(
            e("chai", "2026-10-22T08:00"), e("chai", "2026-10-23T08:00"), e("chai", "2026-10-24T08:00"),
            e("roti", "2026-10-22T13:00"), e("roti", "2026-10-23T13:00"), e("roti", "2026-10-24T13:00"),
            e("roti", "2026-10-24T20:00"), e("dal", "2026-10-23T13:00"), e("khichdi", "2026-10-23T21:00"),
        )
        assertEquals(listOf("roti", "dal", "chai", "khichdi"), Recents.usuals(log, Meal.AFTERNOON).map { it.code })
        assertEquals(listOf("chai", "roti"), Recents.usuals(log, Meal.MORNING, limit = 2).map { it.code })
    }
}
