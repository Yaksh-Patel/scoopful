package com.yaksh.thali.parse

import com.yaksh.thali.net.Http
import com.yaksh.thali.net.HttpResponse
import com.yaksh.thali.net.UrlConnectionHttp
import com.yaksh.thali.net.call
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException

/** The companies whose models can read a meal. Each needs the user's own key (Settings → Models). */
enum class CloudProvider(
    /** What the user calls it. */
    val label: String,
    val company: String,
    /** The encrypted key's name in [com.yaksh.thali.CloudKey]'s prefs. Never change: a saved key would be lost. */
    val prefKey: String,
    /** How its keys start, to catch a key pasted into the wrong row. */
    val keyPrefix: String,
    /** The page where a key is made (checked 2026-10-28); shown without https:// and opened on a tap. */
    val keyUrl: String,
    /** Shown before a key is pasted. */
    val terms: String,
    /** No charge per call. Paid providers start switched off, and are asked only after the free ones. */
    val free: Boolean,
    /** How to get a key, for someone who has never made one: after "Open <keyUrl>", before "paste it below". */
    val steps: List<String>,
) {
    GEMINI(
        "Gemini", "Google", "gemini_key", "AIza", "https://aistudio.google.com/apikey",
        "Free: 20 meals a day. On the free tier Google may use what's sent to improve its products, and people at Google may read it.",
        free = true,
        steps = listOf(
            "Sign in with your Google (Gmail) account.",
            "Tap \u201cCreate API key\u201d. If it asks, accept the terms and let it create a project.",
            "Copy the key. It starts with AIza.",
        ),
    ),
    GROQ(
        "Groq", "Groq", "groq_key", "gsk_", "https://console.groq.com/keys",
        "Free: about 150 meals a day. Groq runs open models and doesn't train on what's sent.",
        free = true,
        steps = listOf(
            "Sign up free with Google or your email. No card needed.",
            "Tap \u201cCreate API Key\u201d and name it anything, like Scoopful.",
            "Copy the key at once (it's shown only once). It starts with gsk_.",
        ),
    ),
    CLAUDE(
        "Claude", "Anthropic", "claude_key", "sk-ant-", "https://platform.claude.com/settings/keys",
        "Paid per use from the credits on your Anthropic account.",
        free = false,
        steps = listOf(
            "Sign in, and add credits under Billing (a few dollars lasts months of meals).",
            "Tap \u201cCreate Key\u201d and name it anything, like Scoopful.",
            "Copy the key. It starts with sk-ant-.",
        ),
    ),
    OPENAI(
        "ChatGPT", "OpenAI", "openai_key", "sk-", "https://platform.openai.com/api-keys",
        "Paid per use from the credits on your OpenAI account. A ChatGPT Plus subscription doesn't include API use.",
        free = false,
        steps = listOf(
            "Sign in, and add credits under Billing (a few dollars lasts months of meals).",
            "Tap \u201cCreate new secret key\u201d and name it anything, like Scoopful.",
            "Copy the key at once (it's shown only once). It starts with sk-.",
        ),
    ),
    ;

    /** True when [key] clearly belongs to another provider. OpenAI's and Anthropic's both start "sk-". */
    fun looksLikeOther(key: String): Boolean = when (this) {
        GEMINI -> key.startsWith("sk-") || key.startsWith(GROQ.keyPrefix)
        GROQ -> !key.startsWith(GROQ.keyPrefix) && (key.startsWith("sk-") || key.startsWith(GEMINI.keyPrefix))
        CLAUDE -> key.startsWith(GEMINI.keyPrefix) || key.startsWith(GROQ.keyPrefix) || (key.startsWith("sk-") && !key.startsWith(CLAUDE.keyPrefix))
        OPENAI -> key.startsWith(GEMINI.keyPrefix) || key.startsWith(GROQ.keyPrefix) || key.startsWith(CLAUDE.keyPrefix)
    }

    val models: List<CloudModel> get() = CloudModel.entries.filter { it.provider == this }
}

/**
 * One seat in the rotation: a provider's model. Gemini's free limits are per model (20 calls a day
 * each), so one Gemini key fills three seats; each has its own switch, rest and daily count.
 *
 * The names are stored in prefs (switches, counts): never rename one. Measured 2026-10-24 on the
 * free tiers with the app's request: Groq ~1 s; gemini-3.6-flash 7–9 s (it was ~2 s on 10-22);
 * 3.5-flash-lite ~5 s; 3.1-flash-lite ~5 s. Not added: 3.5-flash (8–12 s), 3.7-flash (no minimal
 * thinking; timed out at low), 2.5-* (closed to new keys).
 */
enum class CloudModel(val provider: CloudProvider, val id: String, val label: String) {
    GEMINI(CloudProvider.GEMINI, GeminiCloudMealParser.DEFAULT_MODEL, "Gemini 3.6 Flash"),
    GEMINI_35_LITE(CloudProvider.GEMINI, "gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite"),
    GEMINI_31_LITE(CloudProvider.GEMINI, "gemini-3.1-flash-lite", "Gemini 3.1 Flash-Lite"),
    GROQ(CloudProvider.GROQ, GroqMealParser.DEFAULT_MODEL, "GPT-OSS 120B on Groq"),
    CLAUDE(CloudProvider.CLAUDE, ClaudeMealParser.DEFAULT_MODEL, "Claude Opus 5.5"),
    OPENAI(CloudProvider.OPENAI, OpenAiMealParser.DEFAULT_MODEL, "GPT-6 Luna"),
    ;

    val free: Boolean get() = provider.free

    /**
     * Its switch before the user flips it: free seats on, paid off. 3.1 Flash-Lite starts off too
     * (2026-10-29): slow on the phone and it often refused meals; still there to switch on.
     */
    val startsOn: Boolean get() = free && this != GEMINI_31_LITE
}

/** A [MealParser] in the cloud: same prompt, same [MealRules], one provider's API. */
interface CloudParser : MealParser {
    /** Its seat in the rotation. */
    val slot: CloudModel
    val provider: CloudProvider get() = slot.provider
    val model: String
    /** The prompt: shared by every provider, so an eval of one variant compares like with like. */
    val variant: CloudVariant

    /** Checks a key without sending any meal text or spending generation quota. */
    suspend fun check(candidate: String): KeyCheck
}

sealed interface KeyCheck {
    data object Ok : KeyCheck
    data object Invalid : KeyCheck
    data object Offline : KeyCheck
    /** The key works but the model is gone: the app needs an update, not a new key. */
    data object ModelMissing : KeyCheck
    data class Failed(val code: Int) : KeyCheck
}

/** The answer every provider is asked for: `{"isFoodLog": …, "items": [{name, quantity, unit}]}`. */
internal object MealAnswer {
    /** Defensive: anything but the expected shape is [ParseException.BadOutput], never a crash. */
    fun read(text: String): Pair<Boolean, List<RawItem>> = try {
        if (text.isBlank()) throw ParseException.BadOutput("empty answer")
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

    /**
     * [CloudVariants.SCHEMA] for APIs with a strict mode: every object closed
     * (`additionalProperties: false`). [bounds] false drops minimum/maximum/maxItems, which
     * Claude's structured outputs don't accept ([MealRules] caps quantities anyway).
     */
    fun strictSchema(bounds: Boolean): JSONObject = close(JSONObject(CloudVariants.SCHEMA.toString()), bounds)

    private fun close(o: JSONObject, bounds: Boolean): JSONObject {
        if (!bounds) listOf("minimum", "maximum", "maxItems", "minItems").forEach(o::remove)
        if (o.optString("type") == "object") o.put("additionalProperties", false)
        o.optJSONObject("properties")?.let { p -> p.keys().forEach { k -> close(p.getJSONObject(k), bounds) } }
        o.optJSONObject("items")?.let { close(it, bounds) }
        return o
    }

    /** `retry-after` in seconds (the only form these APIs send), as ms. */
    fun retryAfterMs(r: HttpResponse): Long? = r.headers["retry-after"]?.trim()?.toDoubleOrNull()?.let { (it * 1000).toLong() }
}

/**
 * The plumbing Claude's, OpenAI's and Groq's parsers share: one POST, a retry on bad output, the same
 * failures. Each subclass only says how to ask and how to read. **Main-safe:** hops to [io].
 * The key goes in a header, never a URL, and is never logged or put in an exception message.
 */
abstract class JsonCloudParser(
    /** Read on every call, so removing the key in Settings takes effect at once. */
    private val key: () -> String?,
    override val variant: CloudVariant,
    private val readTimeoutMs: Int,
    private val http: Http,
    private val io: CoroutineDispatcher,
    /** The app takes 0 (the rotation moves on); the eval waits out the rate limit instead. */
    private val busyRetries: Int,
) : CloudParser {

    protected abstract val endpoint: String
    /** GET this to check a key: lists the model, costs nothing. */
    protected abstract val modelUrl: String
    protected abstract fun headers(key: String): Map<String, String>
    protected abstract fun body(text: String): JSONObject
    /** The answer's JSON text out of a 200 response. Throws [ParseException.BadOutput]. */
    protected abstract fun answer(body: String): String
    /** A non-200 response as the failure the rotation acts on. */
    protected abstract fun failure(r: HttpResponse): ParseException

    override suspend fun parse(input: String): Result<List<ParsedItem>> = withContext(io) {
        val raw = input.trim()
        when {
            raw.isEmpty() -> Result.success(emptyList())
            raw.length > MAX_INPUT_CHARS -> Result.failure(ParseException.TooLong(raw.length))
            else -> runCatching {
                val t = MealRules.prepare(raw) ?: return@runCatching emptyList()  // no call, no cost
                val (isFoodLog, items) = askWithRetries(t)
                if (!isFoodLog) emptyList() else MealRules.finish(t, items)
            }.onFailure { if (it is CancellationException) throw it }
        }
    }

    override suspend fun check(candidate: String): KeyCheck = withContext(io) {
        val r = try {
            http.call("GET", modelUrl, headers(candidate.trim()), null)
        } catch (e: IOException) {
            return@withContext KeyCheck.Offline
        }
        when (r.code) {
            200 -> KeyCheck.Ok
            404 -> KeyCheck.ModelMissing
            401, 403 -> KeyCheck.Invalid
            else -> KeyCheck.Failed(r.code)
        }
    }

    private suspend fun askWithRetries(t: String): Pair<Boolean, List<RawItem>> {
        var busyLeft = busyRetries
        var badOutputLeft = 1
        while (true) {
            try {
                return MealAnswer.read(askOnce(t))
            } catch (e: ParseException.Busy) {
                if (busyLeft-- <= 0) throw e
                delay((e.retryAfterMs ?: 10_000L).coerceIn(1_000, 65_000))
            } catch (e: ParseException.BadOutput) {
                if (badOutputLeft-- <= 0) throw e
            }
        }
    }

    /**
     * One POST, cancellable mid-read ([call]). A network error is this provider's [ParseException.Offline]:
     * [CloudRotation] decides whether it's the phone's network or only this host.
     */
    private suspend fun askOnce(t: String): String {
        val k = key()?.trim().takeUnless { it.isNullOrEmpty() } ?: throw ParseException.BadKey("no key saved")
        val r = try {
            http.call("POST", endpoint, headers(k) + ("Content-Type" to "application/json"), body(t).toString())
        } catch (e: SocketTimeoutException) {
            throw ParseException.TimedOut(readTimeoutMs.toLong())
        } catch (e: IOException) {
            throw ParseException.Offline(e)
        }
        if (r.code != 200) throw failure(r)
        return try {
            answer(r.body)
        } catch (e: JSONException) {
            throw ParseException.BadOutput("not JSON: ${e.message}", e)
        }
    }

    protected fun error(body: String): JSONObject? = runCatching { JSONObject(body).optJSONObject("error") }.getOrNull()

    companion object {
        /** Same as Nano's and Gemini's: far beyond any meal description. */
        const val MAX_INPUT_CHARS = 600
        const val CONNECT_TIMEOUT_MS = 4_000
        const val READ_TIMEOUT_MS = 10_000
        fun defaultHttp(readTimeoutMs: Int): Http = UrlConnectionHttp(CONNECT_TIMEOUT_MS, readTimeoutMs)
    }
}
