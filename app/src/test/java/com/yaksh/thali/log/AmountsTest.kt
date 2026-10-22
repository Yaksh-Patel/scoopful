package com.yaksh.thali.log

import org.junit.Assert.assertEquals
import org.junit.Test

class AmountsTest {

    @Test fun `quantities read as people say them`() {
        assertEquals("½", Amounts.quantity(0.5))
        assertEquals("1½", Amounts.quantity(1.5))
        assertEquals("¾", Amounts.quantity(0.75))
        assertEquals("2", Amounts.quantity(2.0))
        assertEquals("0.3", Amounts.quantity(0.3))
        assertEquals("1¼", Amounts.quantity(1.25))   // sawa
        assertEquals("1.2", Amounts.quantity(1.2))
    }

    @Test fun `labels`() {
        assertEquals("2 × Plain roti", Amounts.label(2.0, "piece", "Plain roti"))
        assertEquals("½ katori Bhindi sabzi", Amounts.label(0.5, "katori", "Bhindi sabzi/sabji"))
        assertEquals("200 g Poha", Amounts.label(200.0, "gram", "Poha"))
        assertEquals("1 piece", Amounts.measure(1.0, "piece"))
        assertEquals("100 g", Amounts.measure(100.0, "gram"))
    }

    @Test fun `slash alternatives collapse to the first spelling only`() {
        assertEquals("Potato parantha", Amounts.foodLabel("Potato parantha/paratha"))
        assertEquals("Tea (with milk)", Amounts.foodLabel("Tea (with milk)"))
    }

    @Test fun `numbers`() {
        assertEquals("1,240", Amounts.kcal(1239.6))
        assertEquals("4.5", Amounts.grams(4.46))
        assertEquals("42", Amounts.grams(41.7))
    }
}
