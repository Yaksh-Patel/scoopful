package com.yaksh.thali.parse

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

/**
 * [MealParser] backed by the Gemini API (Google AI Studio key), over plain HTTPS + JSON: no SDK,
 * no Firebase project. Structured output via `responseJsonSchema`; the model's answer then goes
 * through the same [MealRules] as Nano's, so it never supplies a basis, a sugar setting, or a
 * number other than the quantity the person said.
 *
 * **Main-safe:** every call hops to [io]. No Android types, so the eval runs it on the JVM.
 * The key goes in a header, never a URL, and is never logged or put in an exception message.
 */
class GeminiCloudMealParser(
    /** Read on every call, so removing the key in Settings takes effect at once. */
    private val key: () -> String?,
    val variant: CloudVariant = CloudVariants.DEFAULT,
    val model: String = DEFAULT_MODEL,
    /** Read timeout: the app gives up early (Nano's time comes on top); the eval waits. */
    private val readTimeoutMs: Int = READ_TIMEOUT_MS,
    private val http: Http = UrlConnectionHttp(readTimeoutMs),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** The app takes 0 and falls back to Nano; the eval waits out the rate limit instead. */
    private val busyRetries: Int = 0,
    private val now: () -> Long = System::currentTimeMillis,
) : MealParser {

    /** One HTTPS exchange. A seam so tests never touch the network. */
    fun interface Http {
        /** Throws IOException when the server can't be reached at all. */
        fun send(method: String, url: String, headers: Map<String, String>, body: String?): Response
    }

    data class Response(val code: Int, val body: String)

    override suspend fun parse(input: String): Result<List<ParsedItem>> = withContext(io) {
        val raw = input.trim()
        when {
            raw.isEmpty() -> Result.success(emptyList())
            raw.length > MAX_INPUT_CHARS -> Result.failure(ParseException.TooLong(raw.length))
            else -> runCatching {
                val t = MealRules.prepare(raw) ?: return@runCatching emptyList()  // no call, no quota
                val (isFoodLog, items) = askWithRetries(t)
                if (!isFoodLog) emptyList() else MealRules.finish(t, items)
            }.onFailure { if (it is CancellationException) throw it }
        }
    }

    sealed interface KeyCheck {
        data object Ok : KeyCheck
        data object Invalid : KeyCheck
        data object Offline : KeyCheck
        /** The key works but [model] is gone: the app needs an update, not a new key. */
        data object ModelMissing : KeyCheck
        data class Failed(val code: Int) : KeyCheck
    }

    /** Checks a key without sending any meal text or spending generation quota. */
    suspend fun check(candidate: String): KeyCheck = withContext(io) {
        val r = try {
            http.send("GET", "$BASE/models/$model", headers(candidate.trim()), null)
        } catch (e: IOException) {
            return@withContext KeyCheck.Offline
        }
        when {
            r.code == 200 -> KeyCheck.Ok
            r.code == 404 -> KeyCheck.ModelMissing
            r.code in 400..403 -> KeyCheck.Invalid
            else -> KeyCheck.Failed(r.code)
        }
    }

    /**
     * Until when the free tier's daily quota is spent (epoch ms). Calls before then fail at once,
     * without a network round trip, so the fallback to Nano costs nothing.
     */
    @Volatile private var quotaBackAt = 0L

    private suspend fun askWithRetries(t: String): Pair<Boolean, List<RawItem>> {
        if (now() < quotaBackAt) throw ParseException.QuotaExhausted(IOException("daily quota spent"))
        var busyLeft = busyRetries
        var badOutputLeft = 1
        while (true) {
            try {
                return askOnce(t)
            } catch (e: ParseException.Busy) {
                if (busyLeft-- <= 0) throw e
                delay((e.retryAfterMs ?: DEFAULT_BUSY_WAIT_MS).coerceIn(1_000, MAX_BUSY_WAIT_MS))
            } catch (e: ParseException.BadOutput) {
                if (badOutputLeft-- <= 0) throw e
            }
        }
    }

    private fun askOnce(t: String): Pair<Boolean, List<RawItem>> {
        val k = key()?.trim().takeUnless { it.isNullOrEmpty() } ?: throw ParseException.BadKey("no key saved")
        val r = try {
            http.send("POST", "$BASE/models/$model:generateContent", headers(k), request(t).toString())
        } catch (e: SocketTimeoutException) {
            throw ParseException.TimedOut(readTimeoutMs.toLong())
        } catch (e: IOException) {
            throw ParseException.Offline(e)
        }
        return when (r.code) {
            200 -> read(r.body)
            // 429: our rate limit. 503: Google's "high demand", common on the free tier (2026-10-22).
            429, 503 -> {
                val cause = IOException("HTTP ${r.code} ${status(r.body)} ${quotaIds(r.body).joinToString()}".trim())
                // Free tier: 20 requests a day per model for gemini-3.6-flash (2026-10-22).
                if (quotaIds(r.body).any { "PerDay" in it }) {
                    quotaBackAt = now() + (retryDelayMs(r.body) ?: DAY_MS)
                    throw ParseException.QuotaExhausted(cause)
                }
                throw ParseException.Busy(retryDelayMs(r.body), cause)
            }
            400, 401, 403 -> if (keyProblem(r.body)) throw ParseException.BadKey(status(r.body))
            else throw ParseException.Failed(IOException("HTTP ${r.code} ${message(r.body)}"))
            else -> throw ParseException.Failed(IOException("HTTP ${r.code} ${status(r.body)}"))
        }
    }

    internal fun request(t: String): JSONObject = JSONObject()
        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", variant.instructions))))
        .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", "Text: $t")))))
        .put(
            "generationConfig",
            JSONObject()
                .put("responseMimeType", "application/json")
                .put("responseJsonSchema", CloudVariants.SCHEMA)
                .put("candidateCount", 1)
                .put("maxOutputTokens", MAX_OUTPUT_TOKENS)
                .put("thinkingConfig", JSONObject().put("thinkingLevel", variant.thinking)),
        )

    /** Defensive: anything but the expected shape is BadOutput (retried once), never a crash. */
    internal fun read(body: String): Pair<Boolean, List<RawItem>> = try {
        val root = JSONObject(body)
        root.optJSONObject("promptFeedback")?.optString("blockReason")?.takeIf { it.isNotEmpty() }
            ?.let { throw ParseException.BadOutput("blocked: $it") }
        val candidate = root.optJSONArray("candidates")?.optJSONObject(0)
            ?: throw ParseException.BadOutput("no candidates")
        val parts = candidate.optJSONObject("content")?.optJSONArray("parts")
        val text = buildString {
            for (i in 0 until (parts?.length() ?: 0)) {
                val p = parts!!.getJSONObject(i)
                if (!p.optBoolean("thought")) append(p.optString("text"))
            }
        }
        if (text.isBlank()) throw ParseException.BadOutput("empty answer (finishReason=${candidate.optString("finishReason")})")
        val meal = JSONObject(text)
        val list = meal.optJSONArray("items") ?: JSONArray()
        val items = (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optString("name").trim()
            if (name.isEmpty()) null
            else RawItem(name, o.optDouble("quantity", 1.0), o.optString("unit").ifBlank { "piece" })
        }
        // A missing flag with items present reads as a food log; with none, it doesn't matter.
        (if (meal.has("isFoodLog")) meal.optBoolean("isFoodLog", true) else true) to items
    } catch (e: JSONException) {
        throw ParseException.BadOutput("not JSON: ${e.message}", e)
    }

    private fun headers(k: String) = mapOf("x-goog-api-key" to k, "Content-Type" to "application/json")

    private fun error(body: String): JSONObject? = runCatching { JSONObject(body).optJSONObject("error") }.getOrNull()
    private fun status(body: String) = error(body)?.optString("status").orEmpty()
    private fun message(body: String) = error(body)?.optString("message").orEmpty().take(200)

    private fun keyProblem(body: String): Boolean {
        val e = error(body) ?: return false
        if (e.optString("status") == "PERMISSION_DENIED" || e.optString("status") == "UNAUTHENTICATED") return true
        val details = e.optJSONArray("details") ?: return false
        return (0 until details.length()).any { details.optJSONObject(it)?.optString("reason")?.startsWith("API_KEY") == true }
    }

    /** google.rpc.QuotaFailure violation ids, e.g. GenerateRequestsPerDayPerProjectPerModel-FreeTier. */
    private fun quotaIds(body: String): List<String> {
        val details = error(body)?.optJSONArray("details") ?: return emptyList()
        return (0 until details.length()).flatMap { i ->
            val v = details.optJSONObject(i)?.optJSONArray("violations") ?: return@flatMap emptyList()
            (0 until v.length()).mapNotNull { v.optJSONObject(it)?.optString("quotaId")?.takeIf(String::isNotEmpty) }
        }
    }

    /** google.rpc.RetryInfo: `"retryDelay": "17s"` or `"1.5s"`. */
    private fun retryDelayMs(body: String): Long? {
        val details = error(body)?.optJSONArray("details") ?: return null
        for (i in 0 until details.length()) {
            val d = details.optJSONObject(i)?.optString("retryDelay").orEmpty()
            d.removeSuffix("s").toDoubleOrNull()?.let { return (it * 1000).toLong() }
        }
        return null
    }

    class UrlConnectionHttp(private val readTimeoutMs: Int = READ_TIMEOUT_MS) : Http {
        override fun send(method: String, url: String, headers: Map<String, String>, body: String?): Response {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.requestMethod = method
                c.connectTimeout = CONNECT_TIMEOUT_MS
                c.readTimeout = readTimeoutMs
                headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                if (body != null) {
                    c.doOutput = true
                    c.outputStream.use { it.write(body.toByteArray()) }
                }
                val code = c.responseCode
                val stream = if (code < 400) c.inputStream else c.errorStream
                return Response(code, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
            } finally {
                c.disconnect()
            }
        }
    }

    companion object {
        /**
         * Chosen 2026-10-22 by measurement on the free tier: ~2 s a call and 17/18 exact on dev
         * rows. gemini-3.1-flash-lite took 4–95 s and 503'd ("high demand"); 3.5-flash-lite 6–11 s;
         * 3.8-flash timed out. Free tier caps it at 20 calls a day (then Nano). Re-measure before changing.
         */
        const val DEFAULT_MODEL = "gemini-3.6-flash"
        private const val BASE = "https://generativelanguage.googleapis.com/v1beta"
        /** Same as Nano's: far beyond any meal description. */
        private const val MAX_INPUT_CHARS = 600
        private const val MAX_OUTPUT_TOKENS = 2048
        /** A slow cloud answer costs the Nano fallback's time on top, so give up early. */
        private const val CONNECT_TIMEOUT_MS = 4_000
        const val READ_TIMEOUT_MS = 10_000
        private const val DEFAULT_BUSY_WAIT_MS = 10_000L
        private const val MAX_BUSY_WAIT_MS = 65_000L
        private const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
