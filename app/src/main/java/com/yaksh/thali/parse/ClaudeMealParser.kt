package com.yaksh.thali.parse

import com.yaksh.thali.net.Http
import com.yaksh.thali.net.HttpResponse
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * [CloudParser] on Anthropic's Messages API, plain HTTPS + JSON. Structured output via
 * `output_config.format` (a JSON schema without numeric bounds, which it doesn't take), effort
 * `low`: parsing is extraction. Server-side refusal fallback is on (`fallbacks: "default"`), as
 * Anthropic recommends for this model; if the API ever rejects that field it's dropped for the
 * rest of the process rather than failing every meal.
 */
class ClaudeMealParser(
    key: () -> String?,
    variant: CloudVariant = CloudVariants.DEFAULT,
    override val model: String = DEFAULT_MODEL,
    readTimeoutMs: Int = JsonCloudParser.READ_TIMEOUT_MS,
    http: Http = JsonCloudParser.defaultHttp(readTimeoutMs),
    io: CoroutineDispatcher = Dispatchers.IO,
    busyRetries: Int = 0,
) : JsonCloudParser(key, variant, readTimeoutMs, http, io, busyRetries) {

    override val provider = CloudProvider.CLAUDE
    override val endpoint = "$BASE/messages"
    override val modelUrl get() = "$BASE/models/$model"

    @Volatile private var fallbacks = true

    override fun headers(key: String): Map<String, String> = buildMap {
        put("x-api-key", key)
        put("anthropic-version", "2023-06-01")
        if (fallbacks) put("anthropic-beta", FALLBACK_BETA)
    }

    override fun body(text: String): JSONObject = JSONObject()
        .put("model", model)
        .put("max_tokens", MAX_TOKENS)
        .put("system", variant.instructions)
        .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "Text: $text")))
        .put(
            "output_config",
            JSONObject()
                .put("effort", "low")
                .put("format", JSONObject().put("type", "json_schema").put("schema", MealAnswer.strictSchema(bounds = false))),
        )
        .apply { if (fallbacks) put("fallbacks", "default") }

    override fun answer(body: String): String {
        val root = JSONObject(body)
        val stop = root.optString("stop_reason")
        if (stop == "refusal") throw ParseException.BadOutput("refused")
        if (stop == "max_tokens") throw ParseException.BadOutput("cut off at max_tokens")
        val content = root.optJSONArray("content") ?: throw ParseException.BadOutput("no content")
        return buildString {
            for (i in 0 until content.length()) {
                val b = content.optJSONObject(i) ?: continue
                if (b.optString("type") == "text") append(b.optString("text"))
            }
        }
    }

    override fun failure(r: HttpResponse): ParseException {
        val e = error(r.body)
        val type = e?.optString("type").orEmpty()
        val cause = IOException("HTTP ${r.code} $type".trim())
        return when {
            r.code == 401 || type == "authentication_error" || type == "permission_error" -> ParseException.BadKey(type)
            // No credits left: retrying soon won't help.
            r.code == 402 || type == "billing_error" -> ParseException.QuotaExhausted(cause)
            r.code == 429 || r.code == 529 || r.code >= 500 -> ParseException.Busy(MealAnswer.retryAfterMs(r), cause)
            r.code == 400 && fallbacks && "fallback" in e?.optString("message").orEmpty().lowercase() -> {
                fallbacks = false
                ParseException.BadOutput("fallbacks refused; retrying without", cause)
            }
            else -> ParseException.Failed(IOException("HTTP ${r.code} $type ${e?.optString("message").orEmpty().take(200)}".trim()))
        }
    }

    companion object {
        /**
         * Anthropic's guidance (claude-api skill, 2026-10): use the current Opus unless the user picks
         * another. Claude Haiku 5.5 would be ~40× cheaper per meal; Yaksh's call.
         */
        const val DEFAULT_MODEL = "claude-opus-5-5"
        private const val BASE = "https://api.anthropic.com/v1"
        private const val FALLBACK_BETA = "server-side-fallback-2026-07-01"
        private const val MAX_TOKENS = 4096
    }
}
