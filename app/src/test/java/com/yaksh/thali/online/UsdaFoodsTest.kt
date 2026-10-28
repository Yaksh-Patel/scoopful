package com.yaksh.thali.online

import com.yaksh.thali.food.MyFood
import com.yaksh.thali.net.Http
import com.yaksh.thali.net.HttpResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** USDA FoodData Central on responses recorded 2026-10-28 (`test/resources/usda/`). */
class UsdaFoodsTest {

    private fun recorded(name: String) = javaClass.getResource("/usda/$name.json")!!.readText()

    private class FakeHttp(private val answer: () -> HttpResponse) : Http {
        val urls = mutableListOf<String>()
        val bodies = mutableListOf<String?>()
        override fun send(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
            urls += url; bodies += body
            return answer()
        }
    }

    private fun usda(http: Http, key: String? = null, online: Boolean = true) =
        UsdaFoods({ key }, online = { online }, http = http, io = Dispatchers.Unconfined)

    @Test fun `a general food comes per 100 g with every figure USDA has`() {
        val banana = UsdaFoods.read(recorded("search-banana")).foods.first { it.code == "fdc173944" }
        assertEquals("Bananas, raw", banana.name)
        assertEquals(89.0, banana.kcal, 0.0)
        assertEquals(1.09, banana.proteinG!!, 1e-9)
        assertEquals(22.8, banana.carbG!!, 1e-9)
        assertEquals(0.33, banana.fatG!!, 1e-9)
        assertEquals(2.6, banana.fibreG!!, 1e-9)
        assertEquals(0.0, banana.cholesterolMg!!, 1e-9)
        assertNull(banana.addedSugarG)                 // total sugars are never free sugar
        assertEquals(FoodOrigin.USDA, banana.origin)
        assertEquals("usda:173944", banana.source)
        assertEquals("https://fdc.nal.usda.gov/food-details/173944/nutrients", MyFood.sourceLink(banana.source))
        assertTrue(banana.addsUp)
    }

    @Test fun `a dish from the survey of foods as eaten`() {
        val dal = UsdaFoods.read(recorded("search-dal")).foods.single()
        assertEquals("Dal", dal.name)
        assertEquals(145.0, dal.kcal, 0.0)
        assertEquals(10.0, dal.cholesterolMg!!, 1e-9)
        assertEquals("USDA · as eaten", dal.quantity)
    }

    @Test fun `a barcode finds the branded packet with its serving, and the saved food remembers the code`() {
        val r = UsdaFoods.readProduct("791083647304", recorded("search-branded-whey")) as BarcodeLookup.Found
        val f = r.food
        assertEquals("Whey + casein protein powder", f.name)        // capitals tidied
        assertEquals(60.6, f.proteinG!!, 1e-9)                       // per 100 g, not per scoop
        assertEquals(152.0, f.cholesterolMg!!, 1e-9)
        assertNull(f.servingUnit)                                    // "1 SCOOP" isn't one of the app's serving units
        val saved = f.toForm().toMyFood()!!
        assertEquals("791083647304", MyFood.barcodeOf(saved.source))
        // A code that isn't any hit's UPC (search also matches text) is not found.
        assertTrue(UsdaFoods.readProduct("123456789012", recorded("search-branded-whey")) is BarcodeLookup.NotFound)
    }

    @Test fun `the shared key by default, the user's own when saved, and one call a search`() = runBlocking {
        val http = FakeHttp { HttpResponse(200, recorded("search-dal")) }
        usda(http).search("dal")
        usda(http, key = "abc").search("dal")
        assertTrue(http.urls[0].endsWith("api_key=DEMO_KEY"))
        assertTrue(http.urls[1].endsWith("api_key=abc"))
        val body = JSONObject(http.bodies[0]!!)
        assertEquals("dal", body.getString("query"))
        assertEquals("[\"Foundation\",\"SR Legacy\",\"Survey (FNDDS)\"]", body.getJSONArray("dataType").toString())
    }

    @Test fun `failures are sentences, and the shared key's limit says what to do`() = runBlocking {
        fun failed(r: OnlineSearch) = (r as OnlineSearch.Failed).message
        assertTrue("own free key" in failed(usda(FakeHttp { HttpResponse(429, "") }).search("x")))
        assertTrue("too many" in failed(usda(FakeHttp { HttpResponse(429, "") }, key = "abc").search("x")))
        assertEquals(OpenFoodFacts.OFFLINE, failed(usda(FakeHttp { error("no call offline") }, online = false).search("x")))
    }

    @Test fun `both sources are shown, USDA's general foods first, and one failing still shows the other`() {
        val usda = UsdaFoods.read(recorded("search-dal"))
        val off = OnlineSearch.Found(listOf(OnlineFood("890", "Dal makhani", "Haldiram", null, 120.0, 5.0, 15.0, 4.0, null)), 1)
        val both = OnlineSources.merge(off, usda) as OnlineSearch.Found
        assertEquals(listOf(FoodOrigin.USDA, FoodOrigin.OFF), both.foods.map { it.origin })
        val one = OnlineSources.merge(off, OnlineSearch.Failed("USDA's shared key is used up")) as OnlineSearch.Found
        assertEquals(listOf("USDA's shared key is used up"), one.unavailable)
        assertEquals(1, one.foods.size)
    }

    @Test fun `capitals are tidied, mixed case is left alone`() {
        assertEquals("Whey protein powder, chocolate", UsdaFoods.tidy("WHEY PROTEIN POWDER, CHOCOLATE"))
        assertEquals("Bananas, raw", UsdaFoods.tidy("Bananas, raw"))
    }
}
