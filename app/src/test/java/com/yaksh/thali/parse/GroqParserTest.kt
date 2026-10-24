package com.yaksh.thali.parse

import com.yaksh.thali.net.Http
import com.yaksh.thali.net.HttpResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Groq's parser on responses recorded from the live API on 2026-10-24 (`test/resources/groq/`). */
class GroqParserTest {

    private class FakeHttp(vararg answers: () -> HttpResponse) : Http {
        val queue = ArrayDeque(answers.toList())
        val calls = mutableListOf<Triple<String, Map<String, String>, String?>>()
        override fun send(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
            calls += Triple("$method $url", headers, body)
            return queue.removeFirst()()
        }
    }

    private fun recorded(name: String, code: Int = 200, headers: Map<String, String> = emptyMap()) =
        { HttpResponse(code, javaClass.getResource("/groq/$name.json")!!.readText(), headers) }

    private fun error(code: Int, errorCode: String, message: String, retryAfter: String? = null) = {
        val e = JSONObject().put("message", message).put("type", "x").put("code", errorCode)
        HttpResponse(code, JSONObject().put("error", e).toString(), retryAfter?.let { mapOf("retry-after" to it) } ?: emptyMap())
    }

    private fun groq(http: FakeHttp, key: String? = "gsk_x") = GroqMealParser({ key }, http = http, io = Dispatchers.Unconfined)
    private fun parse(p: MealParser, text: String = "2 roti, dal tadka, aadha katori sabzi") = runBlocking { p.parse(text) }

    @Test fun requestAndRecordedAnswer() {
        val http = FakeHttp(recorded("ok"))
        val items = parse(groq(http)).getOrThrow()
        assertEquals(listOf("roti", "dal tadka", "sabzi"), items.map { it.name })
        assertEquals(listOf(2.0, 1.0, 0.5), items.map { it.quantity })
        assertEquals(listOf("piece", "katori", "katori"), items.map { it.unit })

        val (url, headers, raw) = http.calls.single()
        assertEquals("POST https://api.groq.com/openai/v1/chat/completions", url)
        assertEquals("Bearer gsk_x", headers["Authorization"])
        assertFalse("gsk_x" in raw!!)  // the key is only ever in the header
        val body = JSONObject(raw)
        assertEquals("openai/gpt-oss-120b", body.getString("model"))
        assertEquals("low", body.getString("reasoning_effort"))
        assertFalse(body.getBoolean("include_reasoning"))
        val messages = body.getJSONArray("messages")
        assertEquals(CloudVariants.DEFAULT.instructions, messages.getJSONObject(0).getString("content"))
        assertTrue(messages.getJSONObject(1).getString("content").startsWith("Text: "))
        val format = body.getJSONObject("response_format").getJSONObject("json_schema")
        assertTrue(format.getBoolean("strict"))
        assertFalse(format.getJSONObject("schema").getBoolean("additionalProperties"))
        assertTrue("maximum" in format.getJSONObject("schema").toString())  // accepted live in strict mode
    }

    @Test fun notFoodIsNoItems() {
        assertEquals(emptyList<ParsedItem>(), parse(groq(FakeHttp(recorded("not-food"))), "kal kya khayenge?").getOrThrow())
    }

    @Test fun failures() {
        assertTrue(parse(groq(FakeHttp(recorded("bad-key", 401)))).exceptionOrNull() is ParseException.BadKey)
        assertTrue(parse(groq(FakeHttp(), key = null)).exceptionOrNull() is ParseException.BadKey)
        val perMinute = error(429, "rate_limit_exceeded", "Rate limit reached for model `openai/gpt-oss-120b` on tokens per minute (TPM): Limit 8000, Used 7600, Requested 1146. Please try again in 5.6s.", retryAfter = "6")
        val busy = parse(groq(FakeHttp(perMinute))).exceptionOrNull() as ParseException.Busy
        assertEquals(6_000L, busy.retryAfterMs)
        val perDay = error(429, "rate_limit_exceeded", "Rate limit reached for model `openai/gpt-oss-120b` on requests per day (RPD): Limit 1000, Used 1000, Requested 1.")
        assertTrue(parse(groq(FakeHttp(perDay))).exceptionOrNull() is ParseException.QuotaExhausted)
        assertTrue(parse(groq(FakeHttp(error(503, "service_unavailable", "over capacity")))).exceptionOrNull() is ParseException.Busy)
        // Groq checks the answer against the schema; a miss is bad output, asked again once.
        val invalid = error(400, "json_validate_failed", "Failed to generate JSON")
        val twice = FakeHttp(invalid, invalid)
        assertTrue(parse(groq(twice)).exceptionOrNull() is ParseException.BadOutput)
        assertEquals(2, twice.calls.size)
        val cut = { HttpResponse(200, """{"choices":[{"message":{"content":"{\"isFo"},"finish_reason":"length"}]}""") }
        assertTrue(parse(groq(FakeHttp(cut, cut))).exceptionOrNull() is ParseException.BadOutput)
    }

    @Test fun keyCheck() = runBlocking {
        val http = FakeHttp({ HttpResponse(200, "{}") }, recorded("no-model", 404), recorded("bad-key", 401))
        val p = groq(http)
        assertEquals(KeyCheck.Ok, p.check(" gsk_new "))
        assertEquals("GET https://api.groq.com/openai/v1/models/openai/gpt-oss-120b", http.calls[0].first)
        assertEquals("Bearer gsk_new", http.calls[0].second["Authorization"])
        assertEquals(KeyCheck.ModelMissing, p.check("gsk_new"))
        assertEquals(KeyCheck.Invalid, p.check("gsk_new"))
    }

    @Test fun groqKeysInTheWrongRow() {
        assertFalse(CloudProvider.GROQ.looksLikeOther("gsk_abc"))
        assertTrue(CloudProvider.GROQ.looksLikeOther("AIzaSyX"))
        assertTrue(CloudProvider.GROQ.looksLikeOther("sk-ant-api03-abc"))
        assertTrue(CloudProvider.GEMINI.looksLikeOther("gsk_abc"))
        assertTrue(CloudProvider.CLAUDE.looksLikeOther("gsk_abc"))
        assertTrue(CloudProvider.OPENAI.looksLikeOther("gsk_abc"))
    }

    @Test fun seats() {
        assertEquals(3, CloudProvider.GEMINI.models.size)
        assertEquals(CloudModel.entries.size, CloudModel.entries.map { it.id }.toSet().size)
        assertEquals(setOf(CloudModel.CLAUDE, CloudModel.OPENAI), CloudModel.entries.filter { !it.free }.toSet())
        // Stored in prefs: renaming one would lose the user's switches and counts.
        assertEquals(listOf("GEMINI", "GEMINI_35_LITE", "GEMINI_31_LITE", "GROQ", "CLAUDE", "OPENAI"), CloudModel.entries.map { it.name })
    }
}
