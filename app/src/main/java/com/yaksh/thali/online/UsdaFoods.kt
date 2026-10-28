package com.yaksh.thali.online

import com.yaksh.thali.food.MyFood
import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.net.Http
import com.yaksh.thali.net.HttpResponse
import com.yaksh.thali.net.UrlConnectionHttp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLEncoder

/**
 * [OnlineFoods] from USDA FoodData Central (2026-10-28): the same public-domain data behind most
 * web "nutrition facts" boxes for plain foods. A search looks in its general sets (Foundation, SR
 * Legacy and the survey of foods as eaten, FNDDS), per 100 g; a barcode looks in its branded US
 * packets. One call each.
 *
 * Key: the user's own free one ([key]), else the shared `DEMO_KEY` (10 calls an hour per phone's IP).
 * The key goes in the URL, as the API requires; never logged. **Main-safe:** every call hops to [io].
 */
class UsdaFoods(
    private val key: () -> String?,
    private val online: () -> Boolean = { true },
    private val http: Http = UrlConnectionHttp(CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : OnlineFoods {

    override suspend fun search(query: String): OnlineSearch = withContext(io) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext OnlineSearch.Found(emptyList(), 0)
        val body = JSONObject().put("query", q).put("dataType", JSONArray(GENERAL)).put("pageSize", PAGE_SIZE)
        when (val r = post(body)) {
            is Answer.Failed -> OnlineSearch.Failed(r.message)
            is Answer.Ok -> try { read(r.body) } catch (e: JSONException) { OnlineSearch.Failed(UNREADABLE) }
        }
    }

    override suspend fun product(code: String): BarcodeLookup = withContext(io) {
        val c = code.trim()
        if (c.length !in 8..14 || !c.all { it in '0'..'9' }) return@withContext BarcodeLookup.Failed("“$c” isn't a product barcode.")
        val body = JSONObject().put("query", c).put("dataType", JSONArray(listOf("Branded"))).put("pageSize", 5)
        when (val r = post(body)) {
            is Answer.Failed -> BarcodeLookup.Failed(r.message)
            is Answer.Ok -> try { readProduct(c, r.body) } catch (e: JSONException) { BarcodeLookup.Failed(UNREADABLE) }
        }
    }

    private sealed interface Answer {
        data class Ok(val body: String) : Answer
        data class Failed(val message: String) : Answer
    }

    private fun post(body: JSONObject): Answer {
        if (!online()) return Answer.Failed(OpenFoodFacts.OFFLINE)
        val k = key()?.trim()?.takeIf { it.isNotEmpty() } ?: DEMO_KEY
        val r: HttpResponse = try {
            http.send("POST", "$SEARCH?api_key=${URLEncoder.encode(k, "UTF-8")}", mapOf("Content-Type" to "application/json", "Accept" to "application/json"), body.toString())
        } catch (e: SocketTimeoutException) {
            return Answer.Failed("USDA didn't answer in time. Try again in a moment.")
        } catch (e: IOException) {
            return Answer.Failed("Couldn't reach USDA. Check the connection and try again.")
        }
        return when (r.code) {
            200 -> Answer.Ok(r.body)
            429 -> Answer.Failed(
                if (k == DEMO_KEY) "USDA's shared key is used up for this hour. Add your own free key in You → Food data."
                else "USDA says that's too many searches. Try again in a while.",
            )
            401, 403 -> Answer.Failed("USDA didn't accept the key. Check it in You → Food data.")
            else -> Answer.Failed("USDA isn't answering right now (error ${r.code}). Try again later.")
        }
    }

    companion object {
        private const val SEARCH = "https://api.nal.usda.gov/fdc/v1/foods/search"
        const val DEMO_KEY = "DEMO_KEY"
        /** Where a free personal key is made (1,000 calls an hour); the key arrives on screen and by email. */
        const val KEY_URL = "https://api.data.gov/signup"
        private val GENERAL = listOf("Foundation", "SR Legacy", "Survey (FNDDS)")
        private const val PAGE_SIZE = 15
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 10_000
        private const val UNREADABLE = "USDA sent something unreadable. Try again later."

        // FoodData Central nutrient ids. Energy: Foundation foods often carry only the Atwater figures.
        private val KCAL = listOf(1008, 2047, 2048)
        private const val KJ = 1062
        private const val PROTEIN = 1003
        private const val FAT = 1004
        private const val CARBS = 1005
        private const val FIBRE = 1079
        private const val CHOLESTEROL = 1253
        private const val ADDED_SUGAR = 1235

        /** A search answer → foods worth offering, consistent ones first; anything malformed is skipped. */
        internal fun read(body: String): OnlineSearch.Found {
            val list = JSONObject(body).optJSONArray("foods") ?: JSONArray()
            var skipped = 0
            val foods = (0 until list.length()).mapNotNull { i ->
                list.optJSONObject(i)?.let(::food) ?: run { skipped++; null }
            }.distinctBy { it.code }
            return OnlineSearch.Found(foods.sortedBy { !it.addsUp }, skipped)
        }

        /** A barcode search: only a branded food whose UPC is the scanned code (search also matches text). */
        internal fun readProduct(code: String, body: String): BarcodeLookup {
            val list = JSONObject(body).optJSONArray("foods") ?: JSONArray()
            val hit = (0 until list.length()).mapNotNull { list.optJSONObject(it) }
                .firstOrNull { MyFood.normalBarcode(it.optString("gtinUpc")) == MyFood.normalBarcode(code) }
                ?: return BarcodeLookup.NotFound(code)
            return food(hit, barcode = code)?.let { BarcodeLookup.Found(it) }
                ?: BarcodeLookup.NoNumbers(code, name(hit))
        }

        private fun food(f: JSONObject, barcode: String? = null): OnlineFood? {
            val id = f.optLong("fdcId").takeIf { it > 0 } ?: return null
            val name = name(f) ?: return null
            val values = HashMap<Int, Pair<Double, String>>()
            val nutrients = f.optJSONArray("foodNutrients") ?: return null
            for (i in 0 until nutrients.length()) {
                val n = nutrients.optJSONObject(i) ?: continue
                val v = n.optDouble("value").takeIf { it.isFinite() && it >= 0 } ?: continue
                values.putIfAbsent(n.optInt("nutrientId"), v to n.optString("unitName").uppercase())
            }
            fun grams(id: Int) = values[id]?.let { (v, u) -> when (u) { "G" -> v; "MG" -> v / 1000; else -> null } }?.takeIf { it <= 100 }
            val kcal = KCAL.firstNotNullOfOrNull { values[it]?.takeIf { (_, u) -> u == "KCAL" }?.first }
                ?: values[KJ]?.first?.div(4.184)
                ?: return null
            if (kcal > 900) return null
            val p = grams(PROTEIN)
            val c = grams(CARBS)
            val fat = grams(FAT)
            if (p == null && c == null && fat == null) return null
            val cholesterol = values[CHOLESTEROL]?.let { (v, u) -> when (u) { "MG" -> v; "G" -> v * Nutrients.MG_PER_G; else -> null } }?.takeIf { it <= 3000 }
            val branded = f.optString("dataType") == "Branded"
            val servingGrams = f.optDouble("servingSize").takeIf { branded && it.isFinite() && it > 0 && it <= 1000 }
                ?.takeIf { f.optString("servingSizeUnit").lowercase() in setOf("g", "grm", "ml", "mlt") }
            val unit = servingGrams?.let { OpenFoodFacts.servingUnit(f.optString("householdServingFullText")) }
            return OnlineFood(
                code = "fdc$id",
                name = name,
                brand = if (branded) brand(f) else null,
                quantity = (if (branded) f.optString("householdServingFullText").trim().takeIf { it.isNotEmpty() }?.let { "serving: ${tidy(it).lowercase()}" } else null)
                    ?: f.optString("dataType").takeIf { it.isNotEmpty() }?.let(::setName),
                kcal = Math.round(kcal * 10) / 10.0,
                proteinG = p, carbG = c, fatG = fat,
                addedSugarG = grams(ADDED_SUGAR),
                fibreG = grams(FIBRE),
                cholesterolMg = cholesterol,
                servingUnit = unit,
                servingGrams = servingGrams.takeIf { unit != null },
                origin = FoodOrigin.USDA,
                sourceOverride = MyFood.SOURCE_USDA + id + (barcode ?: f.optString("gtinUpc").takeIf { it.isNotBlank() })?.let { "@" + MyFood.normalBarcode(it) }.orEmpty(),
            )
        }

        private fun name(f: JSONObject) = f.optString("description").trim().takeIf { it.isNotEmpty() }?.let(::tidy)

        private fun brand(f: JSONObject) = listOf("brandName", "brandOwner").map { f.optString(it).trim() }.firstOrNull(String::isNotEmpty)?.let(::tidy)

        private fun setName(dataType: String) = when (dataType) {
            "Survey (FNDDS)" -> "USDA · as eaten"
            "Foundation", "SR Legacy" -> "USDA · general"
            else -> "USDA"
        }

        /** Branded names come in capitals ("WHEY PROTEIN POWDER, CHOCOLATE"): "Whey protein powder, chocolate". */
        internal fun tidy(s: String): String {
            val letters = s.filter(Char::isLetter)
            if (letters.isEmpty() || letters.any(Char::isLowerCase)) return s
            return s.lowercase().replaceFirstChar(Char::uppercase)
        }
    }
}
