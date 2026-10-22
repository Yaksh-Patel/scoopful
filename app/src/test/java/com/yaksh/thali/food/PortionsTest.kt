package com.yaksh.thali.food

import com.yaksh.thali.parse.Sugar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Portion and nutrition rules on hand-built foods. FoodDataTest runs them on the real database. */
class PortionsTest {

    private fun food(unit: String?, grams: Double?, kcal: Double = 100.0, sugar: Double? = null, units: Map<String, Double> = emptyMap()) =
        Food("X", "x", unit, grams, Nutrients(kcal, 1.0, 10.0, 1.0, sugar), units)

    @Test fun `katori bowl glass and cup are household volumes, never the source's bowl`() {
        val curry = food("bowl", 700.0)   // INDB "bowl" = a whole pot
        assertEquals(150.0, Portions.grams(curry, 1.0, "katori")!!, 0.0)
        assertEquals(300.0, Portions.grams(curry, 1.0, "bowl")!!, 0.0)
        assertEquals(125.0, Portions.grams(curry, 0.5, "glass")!!, 0.0)
        assertEquals(150.0, Portions.grams(curry, 1.0, "cup")!!, 0.0)
    }

    @Test fun `a countable source unit gives one piece`() {
        assertEquals(64.0, Portions.grams(food("poori", 32.0), 2.0, "piece")!!, 0.0)
        assertEquals(300.0, Portions.grams(food("plate", 300.0), 1.0, "plate")!!, 0.0)
        assertEquals(40.0, Portions.grams(food("large slice", 40.0), 1.0, "slice")!!, 0.0)
    }

    @Test fun `a whole-recipe serving is never one piece`() {
        assertNull(Portions.grams(food("chicken", 1441.0), 1.0, "piece"))   // tandoori chicken
        assertNull(Portions.grams(food("slice", 513.0), 1.0, "slice"))      // over MAX_ITEM_GRAMS
        assertNull(Portions.grams(food("plate", 460.0, kcal = 308.0), 1.0, "plate"))  // bhel: over MAX_ITEM_KCAL
        assertNull(Portions.grams(food("cake", 300.0), 1.0, "piece"))
        assertNull(Portions.grams(food("plate", 300.0), 1.0, "piece"))      // a plate isn't a piece
        assertNull(Portions.grams(food(null, null), 1.0, "piece"))
    }

    @Test fun `spoons use the food's own measured spoon when it has one`() {
        assertEquals(12.8, Portions.grams(food("tablespoon", 12.8), 1.0, "tablespoon")!!, 0.0)   // ghee
        assertEquals(15.0, Portions.grams(food("bowl", 200.0), 1.0, "tablespoon")!!, 0.0)
        assertEquals(5.0, Portions.grams(food(null, null), 1.0, "teaspoon")!!, 0.0)
    }

    @Test fun `per-food overrides win`() {
        val coconutWater = food("cup", 240.0, units = mapOf("piece" to 206.0))
        assertEquals(206.0, Portions.grams(coconutWater, 1.0, "piece")!!, 0.0)
        val omelette = food("omelette", 143.0, units = mapOf("egg" to 71.5))
        assertEquals(143.0, Portions.grams(omelette, 2.0, "egg")!!, 0.0)
        assertNull(Portions.grams(food("omelette", 143.0), 2.0, "egg"))
    }

    @Test fun `egg dishes counted per egg take piece`() {
        assertEquals(115.6, Portions.grams(food("egg", 57.8), 2.0, "piece")!!, 1e-9)
    }

    @Test fun `grams and millilitres are taken as said`() {
        assertEquals(500.0, Portions.grams(food("plate", 300.0), 500.0, "gram")!!, 0.0)
        assertEquals(200.0, Portions.grams(food(null, null), 200.0, "millilitre")!!, 0.0)
    }

    @Test fun `estimate scales per-100 g numbers`() {
        val e = Nutrition.estimate(food("poori", 32.0, kcal = 260.0), 2.0, "piece")!!
        assertEquals(64.0, e.grams, 0.0)
        assertEquals(166.4, e.nutrients.kcal, 1e-9)
        assertNull(Nutrition.estimate(food("cake", 300.0), 1.0, "piece"))
    }

    @Test fun `no sugar removes the recipe's free sugar, less removes half, extra adds a teaspoon a cup`() {
        val chai = food("tea cup", 210.0, kcal = 16.0, sugar = 2.5)   // per 100 g
        val plain = Nutrition.estimate(chai, 1.0, "cup")!!.nutrients   // 150 g
        assertEquals(24.0, plain.kcal, 1e-9)
        assertEquals(3.75, plain.freeSugarG!!, 1e-9)
        assertEquals(24.0 - 15.0, Nutrition.estimate(chai, 1.0, "cup", Sugar.NONE)!!.nutrients.kcal, 1e-9)
        assertEquals(24.0 - 7.5, Nutrition.estimate(chai, 1.0, "cup", Sugar.LESS)!!.nutrients.kcal, 1e-9)
        val extra = Nutrition.estimate(chai, 2.0, "cup", Sugar.EXTRA)!!.nutrients
        assertEquals(48.0 + 2 * 4 * Nutrition.SUGAR_TEASPOON_G, extra.kcal, 1e-9)
        assertEquals(7.5 + 2 * Nutrition.SUGAR_TEASPOON_G, extra.freeSugarG!!, 1e-9)
    }

    @Test fun `no sugar on a drink with no free-sugar data changes nothing`() {
        val milk = food("cup", 244.0, kcal = 61.0, sugar = null)
        assertEquals(152.5, Nutrition.estimate(milk, 1.0, "glass", Sugar.NONE)!!.nutrients.kcal, 1e-9)
    }

    @Test fun `the user's own container sizes replace the household ones`() {
        val dal = food("bowl", 450.0)
        val mine = Portions.HOUSEHOLD_ML + ("bowl" to 450.0)
        assertEquals(450.0, Portions.grams(dal, 1.0, "bowl", mine)!!, 0.0)
        assertEquals(150.0, Portions.grams(dal, 1.0, "katori", mine)!!, 0.0)
        assertEquals(450.0, Nutrition.estimate(dal, 1.0, "bowl", sizes = mine)!!.nutrients.kcal, 1e-9)
    }

    @Test fun `the picker offers only units that resolve`() {
        val poori = food("poori", 32.0)
        assertEquals("piece", Portions.unitsFor(poori).first())
        assertTrue("katori" in Portions.unitsFor(poori))
        assertTrue("plate" !in Portions.unitsFor(poori))
        val nuts = food(null, null, units = mapOf("handful" to 28.0))
        assertTrue("handful" in Portions.unitsFor(nuts))
        assertTrue("piece" !in Portions.unitsFor(nuts))
    }
}
