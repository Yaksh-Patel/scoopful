package com.yaksh.thali.parse

import com.yaksh.thali.net.Http
import com.yaksh.thali.net.HttpResponse
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject
import java.io.IOException

/**
 * [CloudParser] on OpenAI's Responses API, plain HTTPS + JSON. Strict structured output
 * (`text.format` json_schema), reasoning effort `none` (OpenAI's setting for latency-critical
 * work), and `store: false` so meal text isn't kept as a stored response.
 */
class OpenAiMealParser(
    key: () -> String?,
    variant: CloudVariant = CloudVariants.DEFAULT,
    override val model: String = DEFAULT_MODEL,
    readTimeoutMs: Int = JsonCloudParser.READ_TIMEOUT_MS,
    http: Http = JsonCloudParser.defaultHttp(readTimeoutMs),
    io: CoroutineDispatcher = Dispatchers.IO,
    busyRetries: Int = 0,
) : JsonCloudParser(key, variant, readTimeoutMs, http, io, busyRetries) {

    override val provider = CloudProvider.OPENAI
    override val endpoint = "$BASE/responses"
    override val modelUrl get() = "$BASE/models/$model"

    override fun headers(key: String) = mapOf("Authorization" to "Bearer $key")

    override fun body(text: String): JSONObject = JSONObject()
        .put("model", model)
        .put("instructions", variant.instructions)
        .put("input", "Text: $text")
        .put("reasoning", JSONObject().put("effort", "none"))
        .put("max_output_tokens", MAX_OUTPUT_TOKENS)
        .put("store", false)
        .put(
            "text",
            JSONObject().put(
                "format",
                JSONObject()
                    .put("type", "json_schema")
                    .put("name", "meal")
                    .put("schema", MealAnswer.strictSchema(bounds = true))
                    .put("strict", true),
            ),
        )

    /** The message's `output_text` parts. A refusal part or an incomplete response is bad output. */
    override fun answer(body: String): String {
        val root = JSONObject(body)
        if (root.optString("status") == "incomplete") {
            throw ParseException.BadOutput("incomplete: ${root.optJSONObject("incomplete_details")?.optString("reason")}")
        }
        val output = root.optJSONArray("output") ?: throw ParseException.BadOutput("no output")
        return buildString {
            for (i in 0 until output.length()) {
                val item = output.optJSONObject(i) ?: continue
                if (item.optString("type") != "message") continue
                val parts = item.optJSONArray("content") ?: continue
                for (j in 0 until parts.length()) {
                    val p = parts.optJSONObject(j) ?: continue
                    when (p.optString("type")) {
                        "output_text" -> append(p.optString("text"))
                        "refusal" -> throw ParseException.BadOutput("refused")
                    }
                }
            }
        }
    }

    override fun failure(r: HttpResponse): ParseException {
        val e = error(r.body)
        val code = e?.optString("code").orEmpty()
        val type = e?.optString("type").orEmpty()
        val cause = IOException("HTTP ${r.code} ${code.ifEmpty { type }}".trim())
        return when {
            r.code == 401 -> ParseException.BadKey(code.ifEmpty { "invalid key" })
            // Credits or a spend cap: retrying won't help until the account is topped up.
            r.code == 429 && (type == "insufficient_quota" || code in BILLING_CODES) -> ParseException.QuotaExhausted(cause)
            r.code == 429 || r.code >= 500 -> ParseException.Busy(MealAnswer.retryAfterMs(r), cause)
            // 403: OpenAI doesn't serve this country or region.
            else -> ParseException.Failed(IOException("HTTP ${r.code} ${code.ifEmpty { type }} ${e?.optString("message").orEmpty().take(200)}".trim()))
        }
    }

    companion object {
        /** OpenAI's recommendation for cost-sensitive, high-volume work (models page, 2026-10-23). */
        const val DEFAULT_MODEL = "gpt-6-luna"
        private const val BASE = "https://api.openai.com/v1"
        private const val MAX_OUTPUT_TOKENS = 2048
        private val BILLING_CODES = setOf(
            "credit_balance_exhausted", "organization_spend_limit_exceeded",
            "project_spend_limit_exceeded", "organization_usage_limit_exceeded",
        )
    }
}
