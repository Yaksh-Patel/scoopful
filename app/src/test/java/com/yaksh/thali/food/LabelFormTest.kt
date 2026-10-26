package com.yaksh.thali.food

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelFormTest {

    private val biscuit = LabelForm(name = " Marie biscuit ", kcal = "445", protein = "7", carbs = "76", fat = "12.5", sugar = "22")

    @Test
    fun `per 100 g is saved as typed`() {
        val f = biscuit.toMyFood()!!
        assertEquals("Marie biscuit", f.name)
        assertEquals(Nutrients(445.0, 7.0, 76.0, 12.5, 22.0), f.per100g)
        assertNull(f.servingUnit)
        assertNull(f.servingGrams)
        assertEquals(MyFood.SOURCE_LABEL, f.source)
    }

    @Test
    fun `per serving is converted to per 100 g`() {
        // A 30 g packet: 150 kcal → 500 kcal per 100 g.
        val f = LabelForm(name = "Chips", perServing = true, servingGrams = "30", servingUnit = "packet",
            kcal = "150", protein = "2.1", carbs = "15", fat = "9", sugar = "").toMyFood()!!
        assertEquals(500.0, f.per100g.kcal, 1e-9)
        assertEquals(7.0, f.per100g.proteinG, 1e-9)
        assertEquals(50.0, f.per100g.carbG, 1e-9)
        assertEquals(30.0, f.per100g.fatG, 1e-9)
        assertNull(f.per100g.freeSugarG)
        assertEquals("packet", f.servingUnit)
        assertEquals(30.0, f.servingGrams!!, 1e-9)
        // Logged back as 1 packet, it's the label's numbers again.
        assertEquals(150.0, Nutrition.estimate(f.toFood(), 1.0, "packet")!!.nutrients.kcal, 1e-9)
    }

    @Test
    fun `fibre and cholesterol are optional, converted like the rest, and blank is unknown`() {
        // A 50 g bar: 4 g fibre, 2 mg cholesterol → 8 g and 4 mg per 100 g.
        val form = LabelForm(name = "Bar", perServing = true, servingGrams = "50", kcal = "180", protein = "10",
            carbs = "27", fat = "4.4", fibre = "4", cholesterol = "2")
        val f = form.toMyFood()!!
        assertEquals(8.0, f.per100g.fibreG!!, 1e-9)
        assertEquals(4.0, f.per100g.cholesterolMg!!, 1e-9)
        assertEquals("8", LabelForm.of(f).fibre)   // back in the form per 100 g
        val blank = biscuit.toMyFood()!!.per100g
        assertNull(blank.fibreG)
        assertNull(blank.cholesterolMg)
        assertEquals(listOf("a number for fibre"), biscuit.copy(fibre = "x").missing())
        // Grams typed where mg belong: more than egg yolk.
        assertTrue(biscuit.copy(cholesterol = "1500").hints().any { "mg" in it })
        assertTrue(biscuit.copy(cholesterol = "40").hints().none { "mg" in it })
    }

    @Test
    fun `a serving given with per 100 g numbers is kept, not used to convert`() {
        val f = biscuit.copy(servingGrams = "8", servingUnit = "piece").toMyFood()!!
        assertEquals(445.0, f.per100g.kcal, 1e-9)
        assertEquals(8.0, f.servingGrams!!, 1e-9)
    }

    @Test
    fun `missing and unreadable fields stop Save`() {
        assertEquals(listOf("a name", "energy", "protein", "carbs", "fat"), LabelForm().missing())
        assertEquals(listOf("the serving size in grams"), biscuit.copy(perServing = true).missing())
        assertEquals(listOf("fat"), biscuit.copy(fat = "-3").missing())
        assertEquals(listOf("a number for added sugar"), biscuit.copy(sugar = "lots").missing())
        assertEquals(listOf("a number for the serving size"), biscuit.copy(servingGrams = "0").missing())
        assertNull(LabelForm(name = "x").toMyFood())
    }

    @Test
    fun `a decimal comma reads as a point`() {
        assertEquals(12.5, biscuit.copy(fat = "12,5").toMyFood()!!.per100g.fatG, 1e-9)
    }

    @Test
    fun `hints are shown, not enforced`() {
        assertEquals(emptyList<String>(), biscuit.hints())
        // Energy far from 4P + 4C + 9F (the build_db.py gate): hinted, still saveable.
        val off = biscuit.copy(kcal = "200")
        assertTrue(off.hints().single().startsWith("Protein, carbs and fat come to about 445 kcal, not 200"))
        assertTrue(off.toMyFood() != null)
        // Per-serving numbers typed as per 100 g.
        assertTrue(LabelForm(name = "x", kcal = "900", protein = "40", carbs = "60", fat = "40").hints().any { "per serving" in it })
        assertTrue(biscuit.copy(sugar = "80").hints().any { "Added sugar" in it })
    }

    @Test
    fun `the Atwater hint speaks in the label's own terms`() {
        val serving = LabelForm(name = "x", perServing = true, servingGrams = "50", kcal = "100", protein = "5", carbs = "30", fat = "5")
        // Per serving: 4·5 + 4·30 + 9·5 = 185 kcal.
        assertTrue(serving.hints().single().contains("about 185 kcal, not 100"))
    }

    @Test
    fun `a saved food goes back into the form per 100 g`() {
        val f = MyFood(3, "Chips", Nutrients(500.0, 7.0, 50.0, 30.0, null), "packet", 30.0, "label", java.time.LocalDate.of(2026, 10, 22))
        val form = LabelForm.of(f)
        assertEquals(LabelForm(name = "Chips", servingGrams = "30", servingUnit = "packet", kcal = "500", protein = "7", carbs = "50", fat = "30"), form)
        assertEquals(f, form.toMyFood(f.id, f.source, f.created))
        assertEquals("0.33", LabelForm.plain(1.0 / 3))
    }
}
