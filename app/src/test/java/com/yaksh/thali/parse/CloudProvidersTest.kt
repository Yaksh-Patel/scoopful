package com.yaksh.thali.parse

import com.yaksh.thali.net.Http
import com.yaksh.thali.net.HttpResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Claude's and OpenAI's parsers, never on the network. Response bodies follow each API's
 * documented shape (no key to record real ones as of 2026-10-24): Anthropic Messages
 * `content[].text` + `stop_reason`; OpenAI Responses `output[].content[]` with `output_text`.
 */
class CloudProvidersTest {

    private class FakeHttp(vararg answers: () -> HttpResponse) : Http {
        val queue = ArrayDeque(answers.toList())
        val calls = mutableListOf<Triple<String, Map<String, String>, String?>>()
        override fun send(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
            calls += Triple("$method $url", headers, body)
            return queue.removeFirst()()
        }
        fun body(i: Int) = JSONObject(calls[i].third!!)
    }

    private val meal = """{"isFoodLog":true,"items":[{"name":"roti","quantity":2,"unit":"piece"},{"name":"dal","quantity":1,"unit":"katori"}]}"""

    private fun claudeOk(text: String = meal, stop: String = "end_turn") = {
        HttpResponse(200, JSONObject().put("stop_reason", stop)
            .put("content", JSONArray().put(JSONObject().put("type", "thinking").put("thinking", "")).put(JSONObject().put("type", "text").put("text", text))).toString())
    }

    private fun openAiOk(text: String = meal) = {
        val message = JSONObject().put("type", "message").put("role", "assistant")
            .put("content", JSONArray().put(JSONObject().put("type", "output_text").put("text", text)))
        HttpResponse(200, JSONObject().put("status", "completed")
            .put("output", JSONArray().put(JSONObject().put("type", "reasoning")).put(message)).toString())
    }

    private fun error(code: Int, type: String, errorCode: String? = null, message: String = "m", retryAfter: String? = null) = {
        val e = JSONObject().put("type", type).put("message", message).apply { errorCode?.let { put("code", it) } }
        HttpResponse(code, JSONObject().put("type", "error").put("error", e).toString(), retryAfter?.let { mapOf("retry-after" to it) } ?: emptyMap())
    }

    private fun claude(http: FakeHttp, key: String? = "sk-ant-x") = ClaudeMealParser({ key }, http = http, io = Dispatchers.Unconfined)
    private fun openAi(http: FakeHttp, key: String? = "sk-x") = OpenAiMealParser({ key }, http = http, io = Dispatchers.Unconfined)
    private fun parse(p: MealParser, text: String = "2 roti aur dal") = runBlocking { p.parse(text) }

    @Test fun claudeRequestAndAnswer() {
        val http = FakeHttp(claudeOk())
        val items = parse(claude(http)).getOrThrow()
        assertEquals(listOf("roti", "dal"), items.map { it.name })
        assertEquals(2.0, items[0].quantity, 0.0)

        val (url, headers, _) = http.calls.single()
        assertEquals("POST https://api.anthropic.com/v1/messages", url)
        assertEquals("sk-ant-x", headers["x-api-key"])
        assertEquals("2023-06-01", headers["anthropic-version"])
        assertEquals("server-side-fallback-2026-07-01", headers["anthropic-beta"])
        val body = http.body(0)
        assertEquals(ClaudeMealParser.DEFAULT_MODEL, body.getString("model"))
        assertEquals("default", body.getString("fallbacks"))
        assertEquals(CloudVariants.DEFAULT.instructions, body.getString("system"))
        assertTrue(body.getJSONArray("messages").getJSONObject(0).getString("content").startsWith("Text: "))
        val config = body.getJSONObject("output_config")
        assertEquals("low", config.getString("effort"))
        val schema = config.getJSONObject("format").getJSONObject("schema")
        assertEquals("json_schema", config.getJSONObject("format").getString("type"))
        // Claude takes no numeric bounds; every object is closed.
        assertFalse("minimum" in schema.toString() || "maxItems" in schema.toString())
        assertFalse(schema.getBoolean("additionalProperties"))
        assertFalse(schema.getJSONObject("properties").getJSONObject("items").getJSONObject("items").getBoolean("additionalProperties"))
        // The key is only ever in the header.
        assertFalse("sk-ant-x" in http.calls.single().third!!)
    }

    @Test fun claudeFailures() {
        val busy = parse(claude(FakeHttp(error(429, "rate_limit_error", retryAfter = "7")))).exceptionOrNull() as ParseException.Busy
        assertEquals(7_000L, busy.retryAfterMs)
        assertTrue(parse(claude(FakeHttp(error(529, "overloaded_error")))).exceptionOrNull() is ParseException.Busy)
        assertTrue(parse(claude(FakeHttp(error(402, "billing_error")))).exceptionOrNull() is ParseException.QuotaExhausted)
        assertTrue(parse(claude(FakeHttp(error(401, "authentication_error")))).exceptionOrNull() is ParseException.BadKey)
        assertTrue(parse(claude(FakeHttp(), key = null)).exceptionOrNull() is ParseException.BadKey)
        // A refusal is bad output, retried once, then given up.
        val refused = FakeHttp(claudeOk(stop = "refusal"), claudeOk(stop = "refusal"))
        assertTrue(parse(claude(refused)).exceptionOrNull() is ParseException.BadOutput)
        assertEquals(2, refused.calls.size)
    }

    @Test fun claudeDropsFallbacksIfTheApiRefusesThem() {
        val http = FakeHttp(error(400, "invalid_request_error", message = "fallbacks: not supported with output_config.format"), claudeOk())
        val p = claude(http)
        assertTrue(parse(p).isSuccess)
        assertFalse(http.body(1).has("fallbacks"))
        assertNull(http.calls[1].second["anthropic-beta"])
    }

    @Test fun openAiRequestAndAnswer() {
        val http = FakeHttp(openAiOk())
        assertEquals(listOf("roti", "dal"), parse(openAi(http)).getOrThrow().map { it.name })
        val (url, headers, _) = http.calls.single()
        assertEquals("POST https://api.openai.com/v1/responses", url)
        assertEquals("Bearer sk-x", headers["Authorization"])
        val body = http.body(0)
        assertEquals(OpenAiMealParser.DEFAULT_MODEL, body.getString("model"))
        assertEquals("none", body.getJSONObject("reasoning").getString("effort"))
        assertFalse(body.getBoolean("store"))
        val format = body.getJSONObject("text").getJSONObject("format")
        assertTrue(format.getBoolean("strict"))
        assertEquals("json_schema", format.getString("type"))
        assertFalse(format.getJSONObject("schema").getBoolean("additionalProperties"))
        assertTrue("maximum" in format.getJSONObject("schema").toString())  // strict mode keeps bounds
    }

    @Test fun openAiFailures() {
        val noCredit = error(429, "insufficient_quota", errorCode = "credit_balance_exhausted")
        assertTrue(parse(openAi(FakeHttp(noCredit))).exceptionOrNull() is ParseException.QuotaExhausted)
        val busy = parse(openAi(FakeHttp(error(429, "rate_limit_error", retryAfter = "2")))).exceptionOrNull() as ParseException.Busy
        assertEquals(2_000L, busy.retryAfterMs)
        assertTrue(parse(openAi(FakeHttp(error(401, "invalid_request_error", errorCode = "invalid_api_key")))).exceptionOrNull() is ParseException.BadKey)
        val incomplete = { HttpResponse(200, """{"status":"incomplete","incomplete_details":{"reason":"max_output_tokens"},"output":[]}""") }
        assertTrue(parse(openAi(FakeHttp(incomplete, incomplete))).exceptionOrNull() is ParseException.BadOutput)
        val refusal = { HttpResponse(200, """{"status":"completed","output":[{"type":"message","content":[{"type":"refusal","refusal":"no"}]}]}""") }
        assertTrue(parse(openAi(FakeHttp(refusal, refusal))).exceptionOrNull() is ParseException.BadOutput)
    }

    @Test fun keyChecksCostNothing() = runBlocking {
        val http = FakeHttp({ HttpResponse(200, "{}") }, { HttpResponse(404, "{}") }, { HttpResponse(401, "{}") })
        val p = openAi(http)
        assertEquals(KeyCheck.Ok, p.check(" sk-new "))
        assertEquals("GET https://api.openai.com/v1/models/${OpenAiMealParser.DEFAULT_MODEL}", http.calls[0].first)
        assertEquals("Bearer sk-new", http.calls[0].second["Authorization"])
        assertEquals(KeyCheck.ModelMissing, p.check("k"))
        assertEquals(KeyCheck.Invalid, p.check("k"))
        val c = FakeHttp({ HttpResponse(200, "{}") })
        assertEquals(KeyCheck.Ok, claude(c).check("sk-ant-y"))
        assertEquals("GET https://api.anthropic.com/v1/models/${ClaudeMealParser.DEFAULT_MODEL}", c.calls[0].first)
    }

    @Test fun keysPastedInTheWrongRow() {
        assertTrue(CloudProvider.OPENAI.looksLikeOther("sk-ant-api03-abc"))
        assertFalse(CloudProvider.OPENAI.looksLikeOther("sk-proj-abc"))
        assertTrue(CloudProvider.CLAUDE.looksLikeOther("sk-proj-abc"))
        assertFalse(CloudProvider.CLAUDE.looksLikeOther("sk-ant-api03-abc"))
        assertTrue(CloudProvider.GEMINI.looksLikeOther("sk-proj-abc"))
        assertTrue(CloudProvider.CLAUDE.looksLikeOther("AIzaSyX"))
        assertFalse(CloudProvider.GEMINI.looksLikeOther("AIzaSyX"))
    }
}
