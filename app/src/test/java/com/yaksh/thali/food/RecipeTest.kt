package com.yaksh.thali.food

import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/** Home recipes (chunk 35) on the real food DB: the same arithmetic as a composite plate. */
class RecipeTest {

    private fun foods(vararg codes: String) = codes.associateWith { loader.food(it)!! }

    @Test fun `a recipe of a composite's parts comes out as the composite`() {
        val plate = loader.food("CMP:dal_chawal")!!
        val recipe = Recipe(plate.parts.map { Recipe.Part(it.food.code, it.food.name, it.quantity, it.unit) }, servings = 1.0)
        val made = recipe.make(plate.parts.associate { it.food.code to it.food })!!
        assertEquals(plate.servingGrams!!, made.servingGrams, 1e-9)
        assertEquals(plate.per100g!!.kcal, made.per100g.kcal, 1e-9)
        assertEquals(plate.per100g!!.fibreG!!, made.per100g.fibreG!!, 1e-9)
    }

    @Test fun `servings split the pot, and a cooked weight sets per 100 g`() {
        // 2 katori dal + 1 plate rice, 4 servings.
        val parts = listOf(Recipe.Part("ASC155", "dal", 2.0, "katori"), Recipe.Part("ASC113", "rice", 1.0, "plate"))
        val raw = Recipe(parts, servings = 4.0).make(foods("ASC155", "ASC113"))!!
        assertEquals(raw.totalGrams / 4, raw.servingGrams, 1e-9)
        // Same pot weighed at 20% more after cooking: a serving holds the same food, so the same kcal.
        val cooked = Recipe(parts, servings = 4.0, cookedGrams = raw.rawGrams * 1.2).make(foods("ASC155", "ASC113"))!!
        assertEquals(raw.per100g.kcal / 1.2, cooked.per100g.kcal, 1e-9)
        assertEquals(raw.per100g.kcal * raw.servingGrams, cooked.per100g.kcal * cooked.servingGrams, 1e-6)
    }

    @Test fun `one ingredient with unknown cholesterol makes the recipe's unknown, not lower`() {
        val parts = listOf(Recipe.Part("ASC096", "roti", 2.0, "piece"), Recipe.Part("ASC195", "paneer curry", 1.0, "katori"))
        val made = Recipe(parts, servings = 1.0).make(foods("ASC096", "ASC195"))!!
        assertNull(made.per100g.cholesterolMg)
        assertNotNull(made.per100g.fibreG)
    }

    @Test fun `nothing to make without every food, an amount, or a serving`() {
        val dal = listOf(Recipe.Part("ASC155", "dal", 1.0, "katori"))
        assertNull(Recipe(dal, servings = 1.0).make(emptyMap()))              // food deleted since
        assertNull(Recipe(dal, servings = 0.0).make(foods("ASC155")))
        assertNull(Recipe(emptyList(), servings = 1.0).make(emptyMap()))
    }

    @Test fun `a recipe survives its stored form`() {
        val r = Recipe(listOf(Recipe.Part("ASC155", "Dal \"tadka\"", 1.5, "katori")), servings = 3.0, cookedGrams = 900.0)
        assertEquals(r, Recipe.decode(r.encode()))
        assertEquals(r.copy(cookedGrams = null), Recipe.decode(r.copy(cookedGrams = null).encode()))
        assertNull(Recipe.decode("not json"))
    }

    companion object {
        private lateinit var conn: Connection
        private lateinit var loader: FoodLoader

        @BeforeClass @JvmStatic
        fun open() {
            conn = DriverManager.getConnection("jdbc:sqlite:${File("src/main/assets/thali-foods.db").path}")
            loader = FoodLoader { sql, args ->
                conn.prepareStatement(sql).use { st ->
                    args.forEachIndexed { i, a -> st.setString(i + 1, a) }
                    st.executeQuery().use { rs -> buildList { while (rs.next()) add((1..rs.metaData.columnCount).map { rs.getObject(it) }) } }
                }
            }
        }

        @AfterClass @JvmStatic
        fun close() = conn.close()
    }
}
