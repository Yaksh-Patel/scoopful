package com.yaksh.thali.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The repair rules in [toDomain]: the model decides what was eaten, never nonsense numbers. */
class NanoSchemaTest {

    private fun item(
        name: String = "Roti",
        quantity: Double = 2.0,
        unit: String = "piece",
        basis: String = "stated",
        sugar: String? = null,
    ) = NanoItem(name, quantity, unit, basis, sugar)

    @Test
    fun `clean answer maps straight through, normalised`() {
        val p = item(name = "  Dal Tadka ", quantity = 0.5, unit = "Katori", basis = "Assumed").toDomain()
        assertEquals(ParsedItem("dal tadka", 0.5, "katori", PortionBasis.ASSUMED), p)
    }

    @Test
    fun `nonsense quantity becomes 1 and the portion is flagged for confirmation`() {
        for (bad in listOf(0.0, -3.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            val p = item(quantity = bad, basis = "stated").toDomain()
            assertEquals(1.0, p.quantity, 0.0)
            assertEquals(PortionBasis.ASSUMED, p.basis)
        }
    }

    @Test
    fun `unknown basis defaults to assumed, so the app asks instead of logging silently`() {
        assertEquals(PortionBasis.ASSUMED, item(basis = "definitely").toDomain().basis)
        assertEquals(PortionBasis.VAGUE, item(basis = "vague").toDomain().basis)
    }

    @Test
    fun `sugar maps when present and is null otherwise`() {
        assertEquals(Sugar.NONE, item(sugar = "none").toDomain().sugar)
        assertEquals(Sugar.EXTRA, item(sugar = " Extra ").toDomain().sugar)
        assertNull(item(sugar = null).toDomain().sugar)
        assertNull(item(sugar = "lots").toDomain().sugar)
    }
}
