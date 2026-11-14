package com.yaksh.thali.ui.today

import com.yaksh.thali.Headline
import com.yaksh.thali.food.Nutrients
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The figures every tracker style shows (chunk 40): one source, so the styles and the screen reader agree. */
class DayFiguresTest {

    @Test fun `counting up, eaten is the number, what's left is the rest`() {
        val f = dayFigures(1240.0, 2000, Headline.EATEN)
        assertEquals(1240.0, f.big, 0.0)
        assertEquals("of 2,000 kcal", f.caption)
        assertEquals("760 left", f.other)
        assertEquals(0.62f, f.fraction, 1e-6f)
        assertEquals(62, f.percent)
        assertFalse(f.over)
    }

    @Test fun `counting down, what's left is the number, eaten is the rest`() {
        val f = dayFigures(1240.0, 2000, Headline.LEFT)
        assertEquals(760.0, f.big, 0.0)
        assertEquals("kcal left of 2,000", f.caption)
        assertEquals("1,240 eaten", f.other)
    }

    @Test fun `past the target, a full picture, over in words, never a negative big number`() {
        val up = dayFigures(2240.0, 2000, Headline.EATEN)
        assertEquals("240 over", up.other)
        assertEquals(1f, up.fraction, 0f)
        assertEquals(112, up.percent)
        assertTrue(up.over)
        val down = dayFigures(2240.0, 2000, Headline.LEFT)
        assertEquals(240.0, down.big, 0.0)
        assertEquals("kcal over 2,000", down.caption)
        assertEquals("2,240 eaten", down.other)
    }

    @Test fun `on target either way within half a kcal`() {
        assertEquals("Right on target", dayFigures(1999.6, 2000, Headline.EATEN).other)
        val down = dayFigures(2000.4, 2000, Headline.LEFT)
        assertEquals(0.0, down.big, 0.0)
        assertEquals("Right on target", down.other)
        assertFalse(down.over)
    }

    @Test fun `an empty day`() {
        val f = dayFigures(0.0, 2000, Headline.EATEN)
        assertEquals(0f, f.fraction, 0f)
        assertEquals("2,000 left", f.other)
        assertEquals("0 of 2,000 kcal, 2,000 left", f.words)
    }

    @Test fun `the screen reader hears the same words whatever the headline`() {
        listOf(0.0, 1240.0, 2000.0, 2240.0).forEach { kcal ->
            assertEquals(dayFigures(kcal, 2000, Headline.EATEN).words, dayFigures(kcal, 2000, Headline.LEFT).words)
        }
        assertEquals("1,240 of 2,000 kcal, 760 left", dayFigures(1240.0, 2000, Headline.LEFT).words)
        assertEquals("2,240 of 2,000 kcal, 240 over", dayFigures(2240.0, 2000, Headline.EATEN).words)
        assertEquals("2,000 of 2,000 kcal, right on target", dayFigures(2000.0, 2000, Headline.EATEN).words)
    }

    @Test fun `bars share the target's scale, so the macros add up to the kcal bar`() {
        // 48 g protein, 160 g carbs, 38 g fat = 192 + 640 + 342 = 1,174 kcal of a 2,000 target.
        val day = Nutrients(kcal = 1174.0, proteinG = 48.0, carbG = 160.0, fatG = 38.0, freeSugarG = null)
        val bars = macroBars(day, 2000)
        assertEquals(listOf(0.096f, 0.32f, 0.171f), bars.map { Math.round(it * 1000) / 1000f })
        assertEquals(dayFigures(day.kcal, 2000, Headline.EATEN).fraction, bars.sum(), 1e-4f)
        // A huge day stops each bar at full.
        assertEquals(1f, macroBars(day.copy(carbG = 900.0), 2000)[1], 0f)
    }

    @Test fun `seven-segment digits have no comma`() {
        assertEquals("1240", segments(1240.4))
        assertEquals("12500", segments(12_500.0))
        assertEquals("0", segments(0.0))
    }

    @Test fun `inner rings are shares of the kcal eaten, protein's the goal once there is one`() {
        // 48 g protein, 160 g carbs, 38 g fat = 192 + 640 + 342 = 1,174 kcal from macros.
        val day = Nutrients(kcal = 1174.0, proteinG = 48.0, carbG = 160.0, fatG = 38.0, freeSugarG = null)
        val shares = innerRings(day, proteinGoal = 0)
        assertEquals(listOf(0.164f, 0.545f, 0.291f), shares.map { Math.round(it * 1000) / 1000f })
        assertEquals(1f, shares.sum(), 1e-5f)
        val goal = innerRings(day, proteinGoal = 60)
        assertEquals(0.8f, goal[0], 1e-6f)
        assertEquals(shares[1], goal[1], 0f)
        assertEquals(1f, innerRings(day.copy(proteinG = 90.0), 60)[0], 0f)
        assertEquals(listOf(0f, 0f, 0f), innerRings(Nutrients.ZERO, 0))
    }

    @Test fun `the timeline holds the whole day`() {
        assertEquals(2000.0, timelineScale(1240.0, 2000), 0.0)
        assertEquals(2649.0, timelineScale(2649.0, 2000), 0.0)
        assertEquals(1.0, timelineScale(0.0, 0), 0.0)
    }
}
