package com.yaksh.thali.online

import com.yaksh.thali.net.Http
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
 * 2026-10-22. OFF asks for at most 10 searches a minute per IP and no search-as-you-type, so this
 * counts its own calls and refuses an 11th without touching the network.
 *
 * Data is ODbL: attribution in Settings. **Main-safe:** every call hops to [io].
 */
class OpenFoodFacts(
    /** `Thali/<version> (personal)`: OFF asks every app to name itself. */
    private val userAgent: String,
    /** Checked first, so offline costs no timeout. */
    private val online: () -> Boolean = { true },
    private val http: Http = UrlConnectionHttp(CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Long = System::currentTimeMillis,
) : OnlineFoods {

    /** When the last searches were sent, oldest first; at most [PER_MINUTE]. */
    private val sent = ArrayDeque<Long>()

    override suspend fun search(query: String): OnlineSearch = withContext(io) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext OnlineSearch.Found(emptyList(), 0)
        if (!online()) return@withContext OnlineSearch.Failed(OFFLINE)
        waitSeconds()?.let { s ->
            return@withContext OnlineSearch.Failed("Open Food Facts allows $PER_MINUTE searches a minute. Try again in $s s.")
        }
        val r = try {
            http.send("GET", url(q), mapOf("User-Agent" to userAgent, "Accept" to "application/json"), null)
        } catch (e: SocketTimeoutException) {
            return@withContext OnlineSearch.Failed("Open Food Facts didn't answer in time. Try again in a moment.")
        } catch (e: IOException) {
            return@withContext OnlineSearch.Failed("Couldn't reach Open Food Facts. Check the connection and try again.")
        }
        when (r.code) {
            200 -> try {
                read(r.body)
            } catch (e: JSONException) {
                OnlineSearch.Failed("Open Food Facts sent something unreadable. Try again later.")
            }
            429 -> OnlineSearch.Failed("Open Food Facts says that's too many searches. Try again in a minute.")
            else -> OnlineSearch.Failed("Open Food Facts isn't answering right now (error ${r.code}). Try again later.")
        }
    }

    /** Seconds until another search is allowed, or null (and the search is counted) if it is now. */
    private fun waitSeconds(): Long? = synchronized(sent) {
        val t = now()
        while (sent.isNotEmpty() && t - sent.first() >= MINUTE_MS) sent.removeFirst()
        if (sent.size >= PER_MINUTE) return (MINUTE_MS - (t - sent.first()) + 999) / 1000
        sent.addLast(t)
        null
    }

    private fun url(q: String) =
        "$BASE?q=${URLEncoder.encode(q, "UTF-8")}&page_size=$PAGE_SIZE&fields=$FIELDS"

    companion object {
        private const val BASE = "https://search.openfoodfacts.org/search"
        private const val FIELDS = "code,product_name,product_name_en,brands,nutriments,quantity"
        private const val PAGE_SIZE = 24
        const val PER_MINUTE = 10
        private const val MINUTE_MS = 60_000L
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 10_000
        private const val KJ_PER_KCAL = 4.184
        /** Fat is 9 kcal/g, so nothing has more per 100 g: above it, the field holds something else. */
        private const val MAX_KCAL = 900.0
        const val OFFLINE = "You're offline. Search the food list, or add the food from its label."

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
                product(code, h) ?: run { skipped++; null }
            }
            return OnlineSearch.Found(foods.sortedBy { !it.addsUp }, skipped)
        }

        private fun product(code: String, h: JSONObject): OnlineFood? {
            val name = listOf("product_name", "product_name_en").map { h.optString(it).trim() }.firstOrNull(String::isNotEmpty)
                ?: return null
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
