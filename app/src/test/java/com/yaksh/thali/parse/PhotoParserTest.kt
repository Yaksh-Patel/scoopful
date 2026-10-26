package com.yaksh.thali.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoParserTest {

    @Test fun `a photo's items are all assumed, cleaned, and sane`() {
        val items = GeminiPhotoMealParser.items(
            true to listOf(
                RawItem("Idli", 3.0, "piece"), RawItem("sambar", 1.0, "katori"), RawItem("idli", 2.0, "piece"),
                RawItem("dal", 400.0, "katori"), RawItem("jeera rice", 1.0, "heap"),
            ),
        )
        assertEquals(listOf("idli", "sambar", "dal", "jeera rice"), items.map { it.name })   // the repeat dropped
        assertTrue(items.all { it.basis == PortionBasis.ASSUMED })                          // every chip to confirm
        assertEquals(1.0, items[2].quantity, 0.0)                                          // 400 katori is a misread
        assertEquals("plate", items[3].unit)                                               // unknown unit → the food's usual
    }

    @Test fun `no food in the photo is no items`() {
        assertEquals(emptyList<ParsedItem>(), GeminiPhotoMealParser.items(false to listOf(RawItem("menu", 1.0, "piece"))))
    }

    @Test fun `the request carries the photo inline and never asks for numbers`() {
        val r = GeminiPhotoMealParser({ "k" }).request(byteArrayOf(1, 2, 3))
        val parts = r.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals("AQID", parts.getJSONObject(0).getJSONObject("inlineData").getString("data"))
        assertTrue("Never report calories" in PhotoVariants.DEFAULT.instructions)
    }
}
