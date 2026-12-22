package com.yaksh.thali.parse

import com.yaksh.thali.net.Http
import com.yaksh.thali.net.UrlConnectionHttp
import com.yaksh.thali.net.call
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Base64

/**
 * A photo of a meal → items (chunk 30). Same rule as every parser: the model names dishes and
 * guesses amounts, never a number of nutrition; the food database supplies those. Behind an
 * interface, so no network type reaches the UI and the eval runs it on the JVM.
 */
interface PhotoMealParser {
    /** [jpeg]: the photo, already shrunk on the phone. Every item comes back [PortionBasis.ASSUMED]. */
    suspend fun parse(jpeg: ByteArray): Result<List<ParsedItem>>

    /** The model that answered last, for "Read by …". */
    val answeredBy: String?
}

/** One way of asking about a photo. Same rule as [CloudVariants]: never changed in place. */
class PhotoVariant internal constructor(val id: String, val instructions: String)

object PhotoVariants {
    val PH1 = PhotoVariant(
        "ph1-plate",
        """
        You see a photo of food someone is about to eat or has eaten, usually Indian home or restaurant food.
        List what is on the plate for a diet log, in English letters, the way Indians write dish names.

        isFoodLog: false when there's no food in the photo (a person, a menu, a packet's back). Then items is empty.

        items: each food on the plate or in its bowls, once.
        - name: the dish, lowercase, singular. Be as specific as the photo lets you be (aloo paratha, masala dosa,
          jeera rice, dal tadka, chole), but don't invent detail you can't see: "dal", "sabzi", "curry" are fine
          when that's all you can tell. Things served separately are separate items: dal and rice, chole and
          bhature, idli and sambar and chutney.
        - Leave out garnish and sides nobody counts: sliced onion, lemon, green chillies, a coriander sprig,
          a spoonful of pickle. Do include papad, raita, salad that is a real serving, and sweets.
        - Leave out drinking water and anything you can't identify at all.
        - quantity and unit: count what you can count (3 idli → 3 piece, 2 bhature → 2 piece, 4 paratha halves
          → 2 piece). A bowl or katori of dal, curry, sabzi, sambar, raita, curd or chutney → 1 katori each
          bowl. A heap of rice, poha, biryani, pulao → 1 plate (0.5 when small). Papad → piece.
          Units: piece, katori, bowl, plate, glass, cup, slice, tablespoon, teaspoon, gram, millilitre, handful,
          packet, egg.

        Never report calories or nutrition. Only names, counts and units.
        """.trimIndent(),
    )

    val DEFAULT = PH1
}

/**
 * [PhotoMealParser] on the Gemini API, the same key as the text parser. Tries [models] in order:
 * one at its daily limit or busy hands the photo to the next. The image goes inline (base64), the
 * key in a header; neither is logged.
 */
class GeminiPhotoMealParser(
    private val key: () -> String?,
    private val models: () -> List<String> = { listOf(GeminiCloudMealParser.DEFAULT_MODEL) },
    private val variant: PhotoVariant = PhotoVariants.DEFAULT,
    private val readTimeoutMs: Int = READ_TIMEOUT_MS,
    private val http: Http = UrlConnectionHttp(CONNECT_TIMEOUT_MS, readTimeoutMs),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : PhotoMealParser {

    @Volatile override var answeredBy: String? = null
        private set

    override suspend fun parse(jpeg: ByteArray): Result<List<ParsedItem>> = withContext(io) {
        runCatching {
            val k = key()?.trim().takeUnless { it.isNullOrEmpty() } ?: throw ParseException.BadKey("no Gemini key saved")
            val body = request(jpeg).toString()
            var last: Exception? = null
            for (model in models()) {
                try {
                    val items = ask(k, model, body)
                    answeredBy = model
                    return@runCatching items
                } catch (e: ParseException.Busy) {
                    last = e
                } catch (e: ParseException.QuotaExhausted) {
                    last = e
                } catch (e: ParseException.BadOutput) {
                    last = e
                }
            }
            throw last ?: ParseException.Failed(IOException("no Gemini model to ask"))
        }.onFailure { if (it is CancellationException) throw it }
    }

    /** Cancellable mid-upload or read ([call]): leaving the photo flow stops the request. */
    private suspend fun ask(k: String, model: String, body: String): List<ParsedItem> {
        val r = try {
            http.call("POST", "$BASE/models/$model:generateContent", mapOf("x-goog-api-key" to k, "Content-Type" to "application/json"), body)
        } catch (e: SocketTimeoutException) {
            throw ParseException.TimedOut(readTimeoutMs.toLong())
        } catch (e: IOException) {
            throw ParseException.Offline(e)
        }
        return when (r.code) {
            200 -> items(read(r.body))
            429 -> if ("PerDay" in r.body) throw ParseException.QuotaExhausted(IOException("HTTP 429 daily"))
            else throw ParseException.Busy(null, IOException("HTTP 429"))
            503 -> throw ParseException.Busy(null, IOException("HTTP 503"))
            400, 401, 403 -> if ("API_KEY" in r.body || "PERMISSION_DENIED" in r.body || "UNAUTHENTICATED" in r.body) throw ParseException.BadKey("key refused")
            else throw ParseException.Failed(IOException("HTTP ${r.code}"))
            else -> throw ParseException.Failed(IOException("HTTP ${r.code}"))
        }
    }

    internal fun request(jpeg: ByteArray): JSONObject = JSONObject()
        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", variant.instructions))))
        .put(
            "contents",
            JSONArray().put(
                JSONObject().put("role", "user").put(
                    "parts",
                    JSONArray()
                        .put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", Base64.getEncoder().encodeToString(jpeg))))
                        .put(JSONObject().put("text", "What is on this plate?")),
                ),
            ),
        )
        .put(
            "generationConfig",
            JSONObject()
                .put("responseMimeType", "application/json")
                .put("responseJsonSchema", CloudVariants.SCHEMA)
                .put("candidateCount", 1)
                .put("maxOutputTokens", MAX_OUTPUT_TOKENS)
                .put("thinkingConfig", JSONObject().put("thinkingLevel", "low")),
        )

    /** The answer's JSON text, from Gemini's envelope; anything else is BadOutput. */
    private fun read(body: String): Pair<Boolean, List<RawItem>> {
        val root = try { JSONObject(body) } catch (e: Exception) { throw ParseException.BadOutput("not JSON", e) }
        val parts = root.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
        val text = buildString {
            for (i in 0 until (parts?.length() ?: 0)) parts!!.getJSONObject(i).takeUnless { it.optBoolean("thought") }?.let { append(it.optString("text")) }
        }
        return MealAnswer.read(text)
    }

    companion object {
        private const val BASE = "https://generativelanguage.googleapis.com/v1beta"
        private const val MAX_OUTPUT_TOKENS = 2048
        private const val CONNECT_TIMEOUT_MS = 5_000
        /** A photo takes longer than a sentence; the user is watching a spinner, not typing. */
        const val READ_TIMEOUT_MS = 30_000

        /**
         * The model's answer → items. Names cleaned as for text; a unit outside the vocabulary falls to the
         * food's usual one; amounts kept but always [PortionBasis.ASSUMED]: a photo's amounts are a guess,
         * so every chip is highlighted for the user to confirm.
         */
        fun items(answer: Pair<Boolean, List<RawItem>>): List<ParsedItem> {
            val (isFood, raw) = answer
            if (!isFood) return emptyList()
            return raw.mapNotNull { r ->
                val name = TextRules.cleanName(r.name).takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val unit = r.unit.takeIf { it in CloudVariants.UNITS } ?: DefaultUnits.forFood(name) ?: "piece"
                val quantity = r.quantity.takeIf { it.isFinite() && it > 0 && it <= MAX_QUANTITY } ?: 1.0
                ParsedItem(name, quantity, unit, PortionBasis.ASSUMED)
            }.distinctBy { it.name }
        }

        /** Nobody's plate holds more than this of one thing; above it, the count is a misread. */
        private const val MAX_QUANTITY = 20.0
    }
}
