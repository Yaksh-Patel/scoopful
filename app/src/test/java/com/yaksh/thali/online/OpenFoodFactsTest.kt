package com.yaksh.thali.online

import com.yaksh.thali.food.MyFood
import com.yaksh.thali.net.Http
import com.yaksh.thali.net.HttpResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

/** On real hits recorded 2026-10-22 (`test/resources/off/`), never the network. */
class OpenFoodFactsTest {

    private val recorded = javaClass.getResource("/off/search-2026-10-22.json")!!.readText()

    private class FakeHttp(private val answer: () -> HttpResponse) : Http {
        val urls = mutableListOf<String>()
        val headers = mutableListOf<Map<String, String>>()
        override fun send(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
            urls += url
            this.headers += headers
            return answer()
        }
    }

    private fun off(http: Http, online: Boolean = true, clock: () -> Long = { 0L }) =
        OpenFoodFacts("Scoopful/0.1 (personal)", online = { online }, http = http, io = Dispatchers.Unconfined, now = clock)

    private fun found(r: OnlineSearch) = r as? OnlineSearch.Found ?: error("expected Found, got $r")

    private fun failed(r: OnlineSearch) = (r as? OnlineSearch.Failed ?: error("expected Failed, got $r")).message

    private val foods by lazy { OpenFoodFacts.read(recorded).foods.associateBy { it.code } }

    @Test fun skipsHitsWithoutNameEnergyOrMacros() {
        val r = OpenFoodFacts.read(recorded)
        // No energy (Tikka Masala), no name, empty nutriments.
        assertEquals(3, r.skipped)
        assertFalse("5011308901499" in foods)
        assertFalse("8901262174114" in foods)
        assertFalse("8901719255151" in foods)
        // Consistent ones first, in search order; then the rest, in search order.
        assertEquals(
            listOf("8908005144359", "8904335602385", "8901262010030", "8901719120800", "8901262202046", "8904063240248"),
            r.foods.map { it.code },
        )
    }

    @Test fun completeProductIsPer100gAndAddsUp() {
        val bar = foods.getValue("8904335602385")
        assertEquals("Yoga Bar Protein Bar", bar.displayName)  // brand already in the name
        assertEquals(380.0, bar.kcal, 0.0)
        assertEquals(20.2, bar.proteinG!!, 0.0)
        assertEquals(53.8, bar.carbG!!, 0.0)
        assertEquals(9.4, bar.fatG!!, 0.0)
        assertTrue(bar.complete && bar.addsUp)
        // Total sugars (43 g) are not added sugar.
        assertNull(bar.addedSugarG)
    }

    @Test fun kcalPreferredOverKj() {
        assertEquals(740.0, foods.getValue("8901262010030").kcal, 0.0)  // has both
    }

    @Test fun kjOnlyIsConverted_andAMislabelledOneDoesNotAddUp() {
        // Parle-G with "energy-kj_100g": 454. That's really kcal mistyped as kJ; converted it's
        // 108.5, and the macros (≈454 kcal) say so. It's offered, flagged, and the form's hint asks.
        val parle = foods.getValue("8901719120800")
        assertEquals(454 / 4.184, parle.kcal, 1e-9)
        assertFalse(parle.addsUp)
        val form = parle.toForm()
        assertTrue(form.hints().any { "454 kcal" in it })
    }

    @Test fun genericEnergyFieldIsKj() {
        val r = OpenFoodFacts.read("""{"hits":[{"code":"1","product_name":"x","nutriments":{"energy_100g":1000,"fat_100g":5}}]}""")
        assertEquals(1000 / 4.184, r.foods.single().kcal, 1e-9)
    }

    @Test fun partialMacrosOfferedAndLeftEmptyInTheForm() {
        val lassi = foods.getValue("8901262202046")  // no carbs
        assertFalse(lassi.complete)
        assertNull(lassi.carbG)
        val form = lassi.toForm()
        assertEquals("", form.carbs)
        assertEquals(listOf("carbs"), form.missing())
        assertNull(form.toMyFood())
    }

    @Test fun formCarriesTheSourceIntoMyFoods() {
        val bar = foods.getValue("8908005144359")
        assertEquals("Yoga Bar Breakfast protein bar", bar.displayName)  // brand added
        val food = bar.toForm().toMyFood()!!
        assertEquals("openfoodfacts:8908005144359", food.source)
        assertEquals("https://world.openfoodfacts.org/product/8908005144359", MyFood.sourceLink(food.source))
        assertEquals(458.0, food.per100g.kcal, 1e-9)
        assertEquals(15.8, food.per100g.proteinG, 1e-9)
        assertNull(food.servingGrams)
        assertNull(MyFood.sourceLink(MyFood.SOURCE_LABEL))
    }

    @Test fun implausibleValuesTreatedAsMissing() {
        val r = OpenFoodFacts.read(
            """{"hits":[
              {"code":"1","product_name":"a","nutriments":{"energy-kcal_100g":1500,"fat_100g":5}},
              {"code":"2","product_name":"b","nutriments":{"energy-kcal_100g":"","proteins_100g":3}},
              {"code":"3","product_name":"c","nutriments":{"energy-kcal_100g":300,"proteins_100g":120,"fat_100g":-1,"carbohydrates_100g":"70"}},
              {"code":"3","product_name":"c again","nutriments":{"energy-kcal_100g":300,"carbohydrates_100g":70}},
              {"code":"4","product_name":"d","brands":"Brand A, Brand B","nutriments":{"energy-kcal_100g":0,"carbohydrates_100g":0,"proteins_100g":0,"fat_100g":0}}
            ]}""",
        )
        assertEquals(listOf("4", "3"), r.foods.map { it.code })  // dup code dropped, not counted
        assertEquals(2, r.skipped)
        val c = r.foods.single { it.code == "3" }
        assertNull(c.proteinG)
        assertNull(c.fatG)
        assertEquals(70.0, c.carbG!!, 0.0)  // numeric strings are read
        val water = r.foods.single { it.code == "4" }
        assertTrue(water.addsUp)
        assertEquals("Brand A d", water.displayName)
    }

    @Test fun searchSendsUserAgentAndEncodedQuery() = runBlocking {
        val http = FakeHttp { HttpResponse(200, recorded) }
        val r = found(off(http).search("  parle g  "))
        assertEquals(6, r.foods.size)
        assertTrue(http.urls.single().startsWith("https://search.openfoodfacts.org/search?q=parle+g&"))
        assertEquals("Scoopful/0.1 (personal)", http.headers.single()["User-Agent"])
    }

    @Test fun failuresAreMessagesNotExceptions() = runBlocking {
        val none = FakeHttp { error("must not be called") }
        assertEquals(OpenFoodFacts.OFFLINE, failed(off(none, online = false).search("maggi")))
        assertTrue(none.urls.isEmpty())
        assertEquals(OnlineSearch.Found(emptyList(), 0), off(none).search("  "))

        assertTrue("in time" in failed(off(FakeHttp { throw SocketTimeoutException() }).search("maggi")))
        assertTrue("reach" in failed(off(FakeHttp { throw IOException("dns") }).search("maggi")))
        assertTrue("too many" in failed(off(FakeHttp { HttpResponse(429, "") }).search("maggi")))
        assertTrue("503" in failed(off(FakeHttp { HttpResponse(503, "<html>") }).search("maggi")))
        assertTrue("unreadable" in failed(off(FakeHttp { HttpResponse(200, "<html>") }).search("maggi")))
    }

    private fun recordedProduct(name: String) = javaClass.getResource("/off/product-$name.json")!!.readText()

    @Test fun productWithServing() {
        val found = OpenFoodFacts.readProduct("8904335602385", recordedProduct("yogabar")) as BarcodeLookup.Found
        val bar = found.food
        // The product API is newer than the search index: 362 kcal here, 380 there.
        assertEquals(362.0, bar.kcal, 0.0)
        assertEquals(26.6, bar.addedSugarG!!, 0.0)  // added sugar is used; total sugars never
        assertEquals("piece", bar.servingUnit)       // "1 bar (50 g)"
        assertEquals(50.0, bar.servingGrams!!, 0.0)
        val food = bar.toForm().toMyFood()!!
        assertEquals("piece", food.servingUnit)
        assertEquals(50.0, food.servingGrams!!, 0.0)
        assertEquals("8904335602385", MyFood.barcodeOf(food.source))
        // OFF keeps cholesterol in grams (0.0042): the form gets mg, as labels print it.
        assertEquals(8.0, bar.fibreG!!, 0.0)
        assertEquals(4.2, bar.cholesterolMg!!, 1e-9)
        assertEquals(4.2, food.per100g.cholesterolMg!!, 1e-9)
    }

    @Test fun productWithoutUsableServing() {
        // serving_size "70" with no unit word and no serving_quantity: no serving guessed.
        val maggi = (OpenFoodFacts.readProduct("8901058851304", recordedProduct("maggi")) as BarcodeLookup.Found).food
        assertNull(maggi.servingUnit)
        assertEquals(3.6, maggi.fibreG!!, 0.0)
        assertNull(maggi.cholesterolMg)               // not on the page: unknown, never 0
        assertEquals("", maggi.toForm().cholesterol)
        assertNull(maggi.servingGrams)
        assertEquals("Maggi Noodles Masala 140Grm Pc", maggi.displayName)  // brand already in the name
        assertEquals("", maggi.toForm().servingGrams)
        // A partial one is still Found: for a scanned packet the form asks for what's missing.
        val lassi = (OpenFoodFacts.readProduct("8901262202046", recordedProduct("lassi")) as BarcodeLookup.Found).food
        assertNull(lassi.carbG)
    }

    @Test fun productNotFoundOrWithoutNumbers() {
        assertEquals(BarcodeLookup.NotFound("00000017"), OpenFoodFacts.readProduct("00000017", recordedProduct("invalid")))
        assertEquals(
            BarcodeLookup.NoNumbers("123456789", "Haldiram's Moong dal"),
            OpenFoodFacts.readProduct("123456789", """{"status":1,"product":{"product_name":"Moong dal","brands":"Haldiram's","nutriments":{}}}"""),
        )
        assertEquals(
            BarcodeLookup.NoNumbers("123456789", null),
            OpenFoodFacts.readProduct("123456789", """{"status":1,"product":{"nutriments":{"energy-kcal_100g":100,"fat_100g":1}}}"""),
        )
    }

    @Test fun servingUnitFromItsDescription() {
        assertEquals("piece", OpenFoodFacts.servingUnit("2 biscuits (12.5 g)"))
        assertEquals("slice", OpenFoodFacts.servingUnit("1 slice (25g)"))
        assertEquals("packet", OpenFoodFacts.servingUnit("1 sachet (20g)"))
        assertNull(OpenFoodFacts.servingUnit("30 g"))
        assertNull(OpenFoodFacts.servingUnit("1 portion"))
        assertNull(OpenFoodFacts.servingUnit(""))
    }

    @Test fun barcodeSources() {
        assertEquals("8901719120800", MyFood.barcodeOf("openfoodfacts:8901719120800"))
        assertEquals("12345678", MyFood.barcodeOf("barcode:0012345678"))  // UPC-A read as EAN-13
        assertNull(MyFood.barcodeOf(MyFood.SOURCE_LABEL))
        assertNull(MyFood.sourceLink("barcode:12345678"))  // typed from the label: no OFF page
    }

    @Test fun productLookupOverHttp() = runBlocking {
        val http = FakeHttp { HttpResponse(404, recordedProduct("unknown-404")) }
        assertEquals(BarcodeLookup.NotFound("8909999999993"), off(http).product(" 8909999999993 "))
        assertTrue(http.urls.single().startsWith("https://world.openfoodfacts.org/api/v2/product/8909999999993?fields="))
        assertTrue("serving_quantity" in http.urls.single())

        val none = FakeHttp { error("must not be called") }
        assertTrue(off(none).product("not-a-code") is BarcodeLookup.Failed)
        assertTrue(off(none).product("1234567") is BarcodeLookup.Failed)  // too short
        assertEquals(BarcodeLookup.Failed(OpenFoodFacts.OFFLINE), off(none, online = false).product("8909999999993"))
        assertTrue(none.urls.isEmpty())
        assertTrue(off(FakeHttp { HttpResponse(503, "") }).product("8909999999993") is BarcodeLookup.Failed)
        assertTrue(off(FakeHttp { HttpResponse(200, "<html>") }).product("8909999999993") is BarcodeLookup.Failed)
    }

    @Test fun productReadsHaveTheirOwnLimit() = runBlocking {
        val http = object : Http {
            val urls = mutableListOf<String>()
            override fun send(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
                urls += url
                return if ("/search?" in url) HttpResponse(200, """{"hits":[]}""") else HttpResponse(404, recordedProduct("unknown-404"))
            }
        }
        val api = off(http)
        repeat(10) { found(api.search("q$it")) }  // searches don't use up product reads
        repeat(15) { assertTrue(api.product("8909999999993") is BarcodeLookup.NotFound) }
        val over = api.product("8909999999993") as BarcodeLookup.Failed
        assertTrue("15 lookups a minute" in over.message)
        assertEquals(25, http.urls.size)
    }

    @Test fun tenSearchesAMinuteThenWaitsWithoutCalling() = runBlocking {
        var t = 0L
        val http = FakeHttp { HttpResponse(200, """{"hits":[]}""") }
        val api = off(http, clock = { t })
        repeat(10) { i -> t = i * 1_000L; found(api.search("q$i")) }
        t = 30_000
        assertTrue("Try again in 30 s" in failed(api.search("one more")))
        assertEquals(10, http.urls.size)
        t = 60_000  // the first search is a minute old
        found(api.search("now"))
        assertEquals(11, http.urls.size)
    }
}
