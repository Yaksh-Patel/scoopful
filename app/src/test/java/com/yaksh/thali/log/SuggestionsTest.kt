package com.yaksh.thali.log

import com.yaksh.thali.food.Nutrients
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** Next-meal suggestions' rules, one at a time (chunk 36). SuggestionsParityTest checks them together. */
class SuggestionsTest {

    private var id = 0L
    private fun e(code: String, at: LocalDateTime, kcal: Double = 300.0, protein: Double = 10.0) = LogEntry(
        id = ++id, day = Days.logDay(at), loggedAt = at, foodCode = code, foodName = code, said = code, quantity = 1.0,
        unit = "katori", sugar = null, grams = 100.0, nutrients = Nutrients(kcal, protein, 0.0, 0.0, null), input = code,
    )

    private val start = LocalDate.parse("2026-10-01")
    private fun day(n: Int) = start.plusDays(n.toLong())
    private fun meal(n: Int, h: Int, m: Int, vararg codes: String) = codes.map { e(it, day(n).atTime(h, m)) }
    private fun dinner(n: Int, vararg codes: String) = meal(n, 20, 30, *codes)

    /** Roti with a different dish every night, [rounds] times over: roti is a staple, the dishes rotate. */
    private fun nights(dishes: List<String>, rounds: Int) =
        (0 until dishes.size * rounds).flatMap { i -> dinner(i, "roti", dishes[i % dishes.size]) }

    private fun picks(s: MealSuggestions) = s.picks.map { it.dishes }

    @Test fun `the dish not had for the longest comes first, and staples don't count`() {
        val log = nights(listOf("a", "b", "c", "d", "e", "f"), 2)
        val s = Suggestions.next(log, day(12).atTime(18, 0), Meal.EVENING)
        assertEquals(listOf(setOf("a"), setOf("b"), setOf("c")), picks(s))
        assertEquals(6, s.pool)
        assertEquals(listOf("roti", "a"), s.picks[0].entries.map { it.foodCode })   // "Ate this" copies the roti too
        assertEquals(6L, s.picks[0].daysAgo(day(12).atTime(21, 0)))
    }

    @Test fun `the whole pool comes round before anything repeats`() {
        val log = nights(listOf("a", "b", "c", "d", "e", "f"), 2).toMutableList()
        val eaten = mutableListOf<String>()
        for (i in 12 until 25) {
            val now = day(i).atTime(20, 0)
            val pick = Suggestions.next(log, now, Meal.EVENING).picks.first()
            eaten += pick.dishes.single()
            log += pick.entries.map { it.copy(id = ++id, day = day(i), loggedAt = now) }
        }
        assertEquals(listOf("a", "b", "c", "d", "e", "f", "a", "b", "c", "d", "e", "f", "a"), eaten)
    }

    @Test fun `a dish had in another meal is just as recent`() {
        val log = nights(listOf("a", "b", "c", "d", "e", "f"), 2) + meal(11, 13, 0, "roti", "a")
        val s = Suggestions.next(log, day(12).atTime(18, 0), Meal.EVENING)
        assertEquals(setOf("b"), s.picks.first().dishes)
    }

    @Test fun `nothing from the last three days, unless that's all there is`() {
        val log = dinner(0, "a") + dinner(1, "b") + dinner(8, "a") + dinner(9, "b") + dinner(4, "c") + dinner(6, "c")
        val s = Suggestions.next(log, day(10).atTime(18, 0), Meal.EVENING)
        assertEquals(listOf(setOf("c")), picks(s))   // c: 4 days; a (2) and b (1) are inside the floor
        assertFalse(s.floorHit)

        val recent = Suggestions.next(log.filter { it.foodCode != "c" }, day(10).atTime(18, 0), Meal.EVENING)
        assertTrue(recent.floorHit)
        assertEquals(listOf(setOf("a"), setOf("b")), picks(recent))
    }

    @Test fun `one-offs stay out, a dish eaten twice in other company is in, a home recipe from the first time`() {
        val log = dinner(0, "dal", "bhindi") + dinner(1, "dal", "aloo") + dinner(2, "bhindi") + dinner(3, "pizza") +
            dinner(4, "MY:1")
        val pool = Suggestions.Knowledge(log) { emptyList() }.pool(Meal.EVENING, recipes = setOf("MY:1")).keys
        assertEquals(setOf(setOf("dal", "bhindi"), setOf("bhindi"), setOf("MY:1")), pool)
    }

    @Test fun `a plate counts as its parts`() {
        val parts = mapOf("CMP:rajma_chawal" to listOf("rajma", "rice"))
        val log = dinner(0, "CMP:rajma_chawal") + dinner(5, "CMP:rajma_chawal") + dinner(1, "x") + dinner(6, "x") +
            meal(12, 13, 0, "rajma", "rice")
        val now = day(13).atTime(18, 0)
        // Rajma curry with rice at yesterday's lunch: the plate is too recent.
        assertEquals(listOf(setOf("x")), picks(Suggestions.next(log, now, Meal.EVENING, { parts[it].orEmpty() })))
        // Without its parts, the plate looks like a dish of its own and comes back.
        assertEquals(setOf("CMP:rajma_chawal"), Suggestions.next(log, now, Meal.EVENING).picks.first().dishes)
    }

    @Test fun `a skipped or hidden meal isn't offered, and the next one steps up`() {
        val log = nights(listOf("a", "b", "c", "d", "e", "f"), 2)
        val s = Suggestions.next(log, day(12).atTime(18, 0), Meal.EVENING, skip = { it == Suggestions.key(setOf("a")) })
        assertEquals(listOf(setOf("b"), setOf("c")), picks(s))   // d (2.9 days) is inside the floor
        assertEquals(6, s.pool)
        assertEquals("dal+roti", Suggestions.key(setOf("roti", "dal")))
    }

    @Test fun `the suggestions share no dish`() {
        val log = dinner(0, "chole") + dinner(1, "chole", "dal") + dinner(2, "paneer") + dinner(3, "chole") +
            dinner(4, "chole", "dal") + dinner(5, "paneer")
        assertEquals(listOf(setOf("chole"), setOf("paneer")), picks(Suggestions.next(log, day(10).atTime(18, 0), Meal.EVENING)))
    }

    @Test fun `five o'clock chai isn't dinner, and a lunch logged at four is lunch`() {
        val chai = listOf(e("chai", day(0).atTime(17, 0), 30.0), e("biscuit", day(0).atTime(17, 0), 80.0))
        val late = listOf(e("dal", day(1).atTime(16, 20), 500.0))
        val meals = Suggestions.mainMeals(chai + dinner(0, "a") + late + dinner(1, "c"))
        assertEquals(
            listOf(Meal.EVENING to listOf("a"), Meal.AFTERNOON to listOf("dal"), Meal.EVENING to listOf("c")),
            meals.map { it.meal to it.items.map { i -> i.foodCode } },
        )
        // With a lunch already that day, four o'clock is the evening's.
        val both = Suggestions.mainMeals(meal(1, 13, 0, "x") + late)
        assertEquals(listOf(Meal.AFTERNOON, Meal.EVENING), both.map { it.meal })
    }

    @Test fun `a whole day typed at night counts for freshness but is never offered`() {
        val blob = (1..8).map { e("food$it", day(9).atTime(22, 40)) } + e("a", day(9).atTime(22, 40))
        val log = dinner(0, "a") + dinner(2, "a") + dinner(1, "b") + dinner(3, "b") + blob
        val k = Suggestions.Knowledge(log) { emptyList() }
        assertTrue(k.meals.single { it.day == day(9) }.blob)
        assertEquals(setOf(setOf("a"), setOf("b")), k.pool(Meal.EVENING, emptySet()).keys)
        assertEquals(listOf(setOf("b")), picks(Suggestions.next(log, day(10).atTime(18, 0), Meal.EVENING)))
    }

    @Test fun `poha most mornings is still a dish, chai with everything is a staple`() {
        val dishes = listOf("poha", "upma", "poha", "idli", "poha", "dosa", "poha", "paratha", "poha", "thepla")
        val log = dishes.flatMapIndexed { i, d -> listOf(e("chai", day(i).atTime(8, 0), 30.0), e(d, day(i).atTime(8, 0))) } +
            (0 until 10).flatMap { dinner(it, "roti", "x$it") }
        assertEquals(setOf("chai", "roti"), Suggestions.Knowledge(log) { emptyList() }.staples)
    }

    @Test fun `nutrition fit only decides between picks within twelve hours`() {
        val log = listOf(e("a", day(0).atTime(20, 30), protein = 30.0), e("b", day(1).atTime(20, 30), protein = 5.0),
            e("a", day(5).atTime(20, 30), protein = 30.0), e("b", day(5).atTime(13, 0), protein = 5.0))
        val now = day(12).atTime(18, 0)
        val protein: (Nutrients) -> Double = { it.proteinG }
        assertEquals(setOf("b"), Suggestions.next(log, now, Meal.EVENING).picks.first().dishes)      // older by 7.5 h
        assertEquals(setOf("a"), Suggestions.next(log, now, Meal.EVENING, fit = protein).picks.first().dishes)

        val withC = log + dinner(3, "c") + dinner(-5, "c")                                            // older by 2 days
        assertEquals(setOf("c"), Suggestions.next(withC, now, Meal.EVENING, fit = protein).picks.first().dishes)
    }

    @Test fun `the next meal is the first one today with nothing logged, from now on`() {
        val breakfast = meal(0, 8, 0, "poha")
        assertEquals(day(0) to Meal.MORNING, Suggestions.nextMeal(day(0).atTime(9, 0), emptyList()))
        assertEquals(day(0) to Meal.AFTERNOON, Suggestions.nextMeal(day(0).atTime(11, 0), breakfast))
        assertEquals(day(0) to Meal.AFTERNOON, Suggestions.nextMeal(day(0).atTime(14, 0), emptyList()))
        // Chai alone isn't breakfast.
        assertEquals(day(0) to Meal.MORNING, Suggestions.nextMeal(day(0).atTime(9, 0), listOf(e("chai", day(0).atTime(8, 0), 30.0))))
        val all = breakfast + meal(0, 13, 0, "dal") + dinner(0, "a")
        assertEquals(day(1) to Meal.MORNING, Suggestions.nextMeal(day(0).atTime(21, 30), all))
        assertEquals(day(1) to Meal.MORNING, Suggestions.nextMeal(day(1).atTime(1, 30), all))     // 1:30 a.m. is still the 1st's evening
    }
}
