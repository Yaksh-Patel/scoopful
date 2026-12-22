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
 * [OnlineFoods] from Open Food Facts: no key, no account. Full-text search is the
 * search-a-licious API (`search.openfoodfacts.org`); the old `/cgi/search.pl` answered 503 on
 * 2026-10-22. A barcode is the product API (`/api/v2/product/<code>`). OFF asks for at most 10
 * searches and 15 product reads a minute per IP, and no search-as-you-type, so this counts its
 * own calls and refuses one over the limit without touching the network.
 *
 * Data is ODbL: attribution in Settings. **Main-safe:** every call hops to [io].
 */
class OpenFoodFacts(
    /** `Scoopful/<version> (personal)`: OFF asks every app to name itself. */
    private val userAgent: String,
    /** Checked first, so offline costs no timeout. */
    private val online: () -> Boolean = { true },
    private val http: Http = UrlConnectionHttp(CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Long = System::currentTimeMillis,
) : OnlineFoods {

    private val searches = PerMinute(SEARCHES_PER_MINUTE)
    private val reads = PerMinute(READS_PER_MINUTE)

    override suspend fun search(query: String): OnlineSearch = withContext(io) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext OnlineSearch.Found(emptyList(), 0)
        val r = when (val f = fetch(searchUrl(q), searches, "searches")) {
            is Fetched.Failed -> return@withContext OnlineSearch.Failed(f.message)
            is Fetched.Ok -> f.response
        }
        when (r.code) {
            200 -> try {
                read(r.body)
            } catch (e: JSONException) {
                OnlineSearch.Failed(UNREADABLE)
            }
            else -> OnlineSearch.Failed(httpProblem(r.code))
        }
    }

    override suspend fun product(code: String): BarcodeLookup = withContext(io) {
        val c = code.trim()
        if (c.length !in 8..14 || !c.all { it in '0'..'9' }) {
            return@withContext BarcodeLookup.Failed("“$c” isn't a product barcode.")
        }
        val r = when (val f = fetch(productUrl(c), reads, "lookups")) {
            is Fetched.Failed -> return@withContext BarcodeLookup.Failed(f.message)
            is Fetched.Ok -> f.response
        }
        // Unknown: 404 with status 0. A code it can't parse: 200 with status 0.
        if (r.code == 404) return@withContext BarcodeLookup.NotFound(c)
        if (r.code != 200) return@withContext BarcodeLookup.Failed(httpProblem(r.code))
        try {
            readProduct(c, r.body)
        } catch (e: JSONException) {
            BarcodeLookup.Failed(UNREADABLE)
        }
    }

    private sealed interface Fetched {
        data class Ok(val response: HttpResponse) : Fetched
        data class Failed(val message: String) : Fetched
    }

    private fun fetch(url: String, limit: PerMinute, what: String): Fetched {
        if (!online()) return Fetched.Failed(OFFLINE)
        limit.waitSeconds(now())?.let { s ->
            return Fetched.Failed("Open Food Facts allows ${limit.max} $what a minute. Try again in $s s.")
        }
        return try {
            Fetched.Ok(http.send("GET", url, mapOf("User-Agent" to userAgent, "Accept" to "application/json"), null))
        } catch (e: SocketTimeoutException) {
            Fetched.Failed("Open Food Facts didn't answer in time. Try again in a moment.")
        } catch (e: IOException) {
            Fetched.Failed("Couldn't reach Open Food Facts. Check the connection and try again.")
        }
    }

    private fun httpProblem(code: Int) =
        if (code == 429) "Open Food Facts says that's too many requests. Try again in a minute."
        else "Open Food Facts isn't answering right now (error $code). Try again later."

    /** The last calls' times, oldest first; at most [max] within a minute. */
    private class PerMinute(val max: Int) {
        private val sent = ArrayDeque<Long>()

        /** Seconds until another call is allowed, or null (and the call is counted) if it is now. */
        fun waitSeconds(t: Long): Long? = synchronized(sent) {
            while (sent.isNotEmpty() && t - sent.first() >= MINUTE_MS) sent.removeFirst()
            if (sent.size >= max) return (MINUTE_MS - (t - sent.first()) + 999) / 1000
            sent.addLast(t)
            null
        }
    }

    private fun searchUrl(q: String) =
        "$SEARCH?q=${URLEncoder.encode(q, "UTF-8")}&page_size=$PAGE_SIZE&fields=$SEARCH_FIELDS"

    private fun productUrl(code: String) = "$PRODUCT/$code?fields=$PRODUCT_FIELDS"

    companion object {
        private const val SEARCH = "https://search.openfoodfacts.org/search"
        private const val PRODUCT = "https://world.openfoodfacts.org/api/v2/product"
        private const val SEARCH_FIELDS = "code,product_name,product_name_en,brands,nutriments,quantity"
        /** The product API also has the serving; the search index doesn't. */
        private const val PRODUCT_FIELDS = "$SEARCH_FIELDS,serving_size,serving_quantity,serving_quantity_unit"
        private const val PAGE_SIZE = 24
        const val SEARCHES_PER_MINUTE = 10
        const val READS_PER_MINUTE = 15
        private const val MINUTE_MS = 60_000L
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 10_000
        private const val KJ_PER_KCAL = 4.184
        /** Fat is 9 kcal/g, so nothing has more per 100 g: above it, the field holds something else. */
        private const val MAX_KCAL = 900.0
        /** 3,000 mg: well above egg yolk (~1,100), so a figure past it is a unit mix-up. */
        private const val MAX_CHOLESTEROL_G = 3.0
        /** A serving bigger than this is a whole pack or a typo, not "one". */
        private const val MAX_SERVING_G = 1000.0
        const val OFFLINE = "You're offline. Search the food list, or add the food from its label."
        private const val UNREADABLE = "Open Food Facts sent something unreadable. Try again later."

        private val NON_LETTERS = Regex("[^a-z]+")

        /** Words in a serving description ("1 bar (50 g)") → the unit a serving is called. */
        private val SERVING_WORDS = mapOf(
            "piece" to setOf("piece", "pieces", "pc", "pcs", "biscuit", "biscuits", "cookie", "cookies", "bar", "bars", "cake", "unit", "units"),
            "slice" to setOf("slice", "slices"),
            "packet" to setOf("packet", "packets", "pack", "pkt", "sachet", "pouch", "bottle", "can", "tetra"),
        )

        /**
         * A search response → products worth offering, complete and consistent ones first (the
         * database often has the same packet several times, with different typing errors).
         * Defensive: a hit in any unexpected shape is skipped, never a crash.
         */
        internal fun read(body: String): OnlineSearch.Found {
            val hits = JSONObject(body).optJSONArray("hits") ?: JSONArray()
            val seen = HashSet<String>()
            var skipped = 0
            val foods = (0 until hits.length()).mapNotNull { i ->
                val h = hits.optJSONObject(i) ?: return@mapNotNull null
                val code = h.optString("code").trim()
                if (code.isEmpty() || !seen.add(code)) return@mapNotNull null
                food(code, h) ?: run { skipped++; null }
            }
            return OnlineSearch.Found(foods.sortedBy { !it.addsUp }, skipped)
        }

        /**
         * A product response → the food, with its serving when the page names one. A product with
         * no usable numbers still comes back by name: for a scanned packet, the user has the label.
         */
        internal fun readProduct(code: String, body: String): BarcodeLookup {
            val root = JSONObject(body)
            val p = root.optJSONObject("product")
            if (root.optInt("status") != 1 || p == null) return BarcodeLookup.NotFound(code)
            val food = food(code, p) ?: return BarcodeLookup.NoNumbers(code, name(p)?.let { n -> withBrand(n, brand(p.opt("brands"))) })
            val grams = p.optDouble("serving_quantity").takeIf { it.isFinite() && it > 0 && it <= MAX_SERVING_G }
                ?.takeIf { p.optString("serving_quantity_unit", "g").lowercase() in setOf("g", "ml", "") }
            val unit = servingUnit(p.optString("serving_size"))
            return BarcodeLookup.Found(
                if (grams != null && unit != null) food.copy(servingUnit = unit, servingGrams = grams) else food,
            )
        }

        /** The unit a serving description names, or null ("70", "30 g", "1 portion"). */
        internal fun servingUnit(description: String): String? {
            val words = description.lowercase().split(NON_LETTERS).filter(String::isNotEmpty)
            return words.firstNotNullOfOrNull { w -> SERVING_WORDS.entries.firstOrNull { w in it.value }?.key }
                ?.also { check(it in MyFood.SERVING_UNITS) }
        }

        private fun name(h: JSONObject) =
            listOf("product_name", "product_name_en").map { h.optString(it).trim() }.firstOrNull(String::isNotEmpty)

        private fun food(code: String, h: JSONObject): OnlineFood? {
            val name = name(h) ?: return null
            val n = h.optJSONObject("nutriments") ?: return null
            fun num(key: String, max: Double): Double? =
                n.optDouble(key).takeIf { it.isFinite() && it >= 0 && it <= max }
            // energy_100g is OFF's kJ field; energy-kj_100g the explicit one.
            val kcal = num("energy-kcal_100g", MAX_KCAL)
                ?: listOf("energy-kj_100g", "energy_100g").firstNotNullOfOrNull { num(it, MAX_KCAL * KJ_PER_KCAL) }
                    ?.div(KJ_PER_KCAL)
                ?: return null
            val p = num("proteins_100g", 100.0)
            val c = num("carbohydrates_100g", 100.0)
            val f = num("fat_100g", 100.0)
            if (p == null && c == null && f == null) return null
            return OnlineFood(
                code = code,
                name = name,
                brand = brand(h.opt("brands")),
                quantity = h.optString("quantity").trim().takeIf(String::isNotEmpty),
                kcal = kcal,
                proteinG = p,
                carbG = c,
                fatG = f,
                addedSugarG = num("added-sugars_100g", 100.0),
                fibreG = num("fiber_100g", 100.0),
                // OFF keeps every _100g figure in grams; labels and the app say mg.
                cholesterolMg = num("cholesterol_100g", MAX_CHOLESTEROL_G)?.times(Nutrients.MG_PER_G),
            )
        }

        /** search-a-licious gives a list; the product API a comma-separated string. */
        private fun brand(b: Any?): String? = when (b) {
            is JSONArray -> (0 until b.length()).map { b.optString(it).trim() }.firstOrNull(String::isNotEmpty)
            is String -> b.split(',').map(String::trim).firstOrNull(String::isNotEmpty)
            else -> null
        }
    }
}
