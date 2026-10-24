package com.yaksh.thali.goal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mifflin–St Jeor against worked examples, each one done by hand in the comment beside it. */
class TargetCalculatorTest {

    private fun work(sex: Sex, age: Int, cm: Double, kg: Double, a: Activity, p: Pace) =
        TargetCalculator.work(Body(sex, age, cm, kg), a, p)!!

    @Test
    fun `male, moderate, keep`() {
        // 10×80 + 6.25×180 − 5×30 + 5 = 800 + 1125 − 150 + 5 = 1780; ×1.55 = 2759 → 2760
        val w = work(Sex.MALE, 30, 180.0, 80.0, Activity.MODERATE, Pace.KEEP)
        assertEquals(1780.0, w.bmr, 1e-9)
        assertEquals(2759.0, w.maintenance, 1e-9)
        assertEquals(2760, w.suggested)
        assertFalse(w.raisedToBmr)
    }

    @Test
    fun `female, light, lose a quarter kilo`() {
        // 700 + 1000 − 200 − 161 = 1339; ×1.375 = 1841.125; − 275 = 1566.125 → 1570
        val w = work(Sex.FEMALE, 40, 160.0, 70.0, Activity.LIGHT, Pace.LOSE_QUARTER)
        assertEquals(1339.0, w.bmr, 1e-9)
        assertEquals(1841.125, w.maintenance, 1e-9)
        assertEquals(1566.125, w.raw, 1e-9)
        assertEquals(1570, w.suggested)
    }

    @Test
    fun `male, very active, gain a quarter kilo`() {
        // 900 + 1093.75 − 250 + 5 = 1748.75; ×1.725 = 3016.59375; + 275 = 3291.59 → 3290
        val w = work(Sex.MALE, 50, 175.0, 90.0, Activity.VERY, Pace.GAIN_QUARTER)
        assertEquals(1748.75, w.bmr, 1e-9)
        assertEquals(3291.59375, w.raw, 1e-9)
        assertEquals(3290, w.suggested)
    }

    @Test
    fun `average sits halfway between the two constants`() {
        // 650 + 1062.5 − 175 − 78 = 1459.5; ×1.2 = 1751.4 → 1750
        val w = work(Sex.AVERAGE, 35, 170.0, 65.0, Activity.SEDENTARY, Pace.KEEP)
        assertEquals(1459.5, w.bmr, 1e-9)
        assertEquals(1750, w.suggested)
        assertEquals((Sex.MALE.constant + Sex.FEMALE.constant) / 2, Sex.AVERAGE.constant, 1e-9)
    }

    @Test
    fun `a pace that would go below resting burn is raised to it`() {
        // 600 + 1031.25 − 125 − 161 = 1345.25; ×1.2 = 1614.3; − 550 = 1064.3 < 1345.25 → 1350
        val w = work(Sex.FEMALE, 25, 165.0, 60.0, Activity.SEDENTARY, Pace.LOSE_HALF)
        assertEquals(1064.3, w.raw, 1e-9)
        assertTrue(w.raisedToBmr)
        assertEquals(1350, w.suggested)
    }

    @Test
    fun `half a kilo a week is 550 kcal a day`() {
        assertEquals(-550.0, Pace.LOSE_HALF.kcalPerDay, 1e-9)
        assertEquals(-275.0, Pace.LOSE_QUARTER.kcalPerDay, 1e-9)
        assertEquals(275.0, Pace.GAIN_QUARTER.kcalPerDay, 1e-9)
    }

    @Test
    fun `rounds half up to the nearest ten`() {
        assertEquals(1990, TargetCalculator.roundTo10(1985.0))
        assertEquals(1980, TargetCalculator.roundTo10(1984.9))
    }

    @Test
    fun `out of range bodies get no suggestion`() {
        assertNull(TargetCalculator.work(Body(Sex.MALE, 12, 150.0, 40.0), Activity.LIGHT, Pace.KEEP))
        assertNull(TargetCalculator.work(Body(Sex.MALE, 30, 300.0, 70.0), Activity.LIGHT, Pace.KEEP))
        assertNull(TargetCalculator.work(Body(Sex.MALE, 30, 170.0, 20.0), Activity.LIGHT, Pace.KEEP))
    }

    @Test
    fun `protein from weight, to the nearest 5 g`() {
        assertEquals(85, TargetCalculator.protein(72.0)) // 86.4
        assertEquals(90, TargetCalculator.protein(75.0)) // 90
    }
}
