package com.yaksh.thali.parse

import com.yaksh.thali.net.Http
import com.yaksh.thali.net.HttpResponse
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * [CloudParser] on Groq's OpenAI-compatible Chat Completions, plain HTTPS + JSON. Strict
 * structured output (`response_format` json_schema, bounds included: checked live 2026-10-24),
 * reasoning effort `low` (gpt-oss has no "none") with the reasoning left out of the answer.
 *
 * Free plan, 2026-10-24 (response headers + Groq's rate-limit page): 1,000 requests and 200,000
 * tokens a day, 8,000 tokens a minute, per model. A meal is ~1,300 tokens, so ~150 meals a day,
 * and a burst of more than ~6 a minute waits. Its daily 429 says "per day" and is [ParseException.QuotaExhausted].
 * Groq's firewall refuses Python's default User-Agent (error 1010) but not Java's or Android's.
 */
class GroqMealParser(
    key: () -> String?,
    variant: CloudVariant = CloudVariants.DEFAULT,
    override val model: String = DEFAULT_MODEL,
    readTimeoutMs: Int = JsonCloudParser.READ_TIMEOUT_MS,
    http: Http = JsonCloudParser.defaultHttp(readTimeoutMs),
    io: CoroutineDispatcher = Dispatchers.IO,
    busyRetries: Int = 0,
) : JsonCloudParser(key, variant, readTimeoutMs, http, io, busyRetries) {

    override val slot = CloudModel.GROQ
    override val endpoint = "$BASE/chat/completions"
    override val modelUrl get() = "$BASE/models/$model"

    override fun headers(key: String) = mapOf("Authorization" to "Bearer $key")

    override fun body(text: String): JSONObject = JSONObject()
        .put("model", model)
        .put(
            "messages",
            JSONArray()
                .put(JSONObject().put("role", "system").put("content", variant.instructions))
                .put(JSONObject().put("role", "user").put("content", "Text: $text")),
        )
        .put(
            "response_format",
            JSONObject()
                .put("type", "json_schema")
                .put(
                    "json_schema",
                    JSONObject().put("name", "meal").put("schema", MealAnswer.strictSchema(bounds = true)).put("strict", true),
                ),
        )
        .put("reasoning_effort", "low")
        .put("include_reasoning", false)
        .put("max_completion_tokens", MAX_OUTPUT_TOKENS)

    /** The first choice's content. Cut off or refused is bad output (retried once). */
    override fun answer(body: String): String {
        val choice = JSONObject(body).optJSONArray("choices")?.optJSONObject(0) ?: throw ParseException.BadOutput("no choices")
        if (choice.optString("finish_reason") == "length") throw ParseException.BadOutput("cut off at max tokens")
        val message = choice.optJSONObject("message") ?: throw ParseException.BadOutput("no message")
        if (!message.isNull("refusal") && message.optString("refusal").isNotEmpty()) throw ParseException.BadOutput("refused")
        return message.optString("content")
    }

    override fun failure(r: HttpResponse): ParseException {
        val e = error(r.body)
        val code = e?.optString("code").orEmpty()
        val message = e?.optString("message").orEmpty()
        val cause = IOException("HTTP ${r.code} ${code.ifEmpty { e?.optString("type").orEmpty() }}".trim())
        return when {
            r.code == 401 || r.code == 403 && code == "invalid_api_key" -> ParseException.BadKey(code.ifEmpty { "invalid key" })
            // The day's requests are spent: asking again before tomorrow won't help.
            r.code == 429 && "per day" in message.lowercase() -> ParseException.QuotaExhausted(cause)
            // 429 per minute; 498 flex capacity; 5xx Groq's side.
            r.code == 429 || r.code == 498 || r.code >= 500 -> ParseException.Busy(MealAnswer.retryAfterMs(r), cause)
            // The model's answer didn't fit the schema: Groq checks it server-side.
            r.code == 400 && code == "json_validate_failed" -> ParseException.BadOutput("schema check failed", cause)
            else -> ParseException.Failed(IOException("HTTP ${r.code} $code ${message.take(200)}".trim()))
        }
    }

    companion object {
        /** Free on Groq, strict JSON schema; ~1 s a meal and right on both probe meals (2026-10-24). */
        const val DEFAULT_MODEL = "openai/gpt-oss-120b"
        private const val BASE = "https://api.groq.com/openai/v1"
        private const val MAX_OUTPUT_TOKENS = 2048
    }
}
