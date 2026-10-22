package com.yaksh.thali.parse

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class CloudParserTest {

    private class FakeHttp(vararg answers: () -> GeminiCloudMealParser.Response) : GeminiCloudMealParser.Http {
        val queue = ArrayDeque(answers.toList())
        val calls = mutableListOf<Triple<String, Map<String, String>, String?>>()
        override fun send(method: String, url: String, headers: Map<String, String>, body: String?): GeminiCloudMealParser.Response {
            calls += Triple(url, headers, body)
            return queue.removeFirst()()
        }
    }

    private fun answer(meal: String, thought: Boolean = false) = {
        val parts = JSONArray()
        if (thought) parts.put(JSONObject().put("text", "thinking…").put("thought", true))
        parts.put(JSONObject().put("text", meal))
        GeminiCloudMealParser.Response(
            200,
            JSONObject().put("candidates", JSONArray().put(JSONObject().put("content", JSONObject().put("parts", parts)).put("finishReason", "STOP"))).toString(),
        )
    }

    private fun error(code: Int, status: String, details: JSONArray = JSONArray()) = {
        GeminiCloudMealParser.Response(code, JSONObject().put("error", JSONObject().put("code", code).put("status", status).put("message", "m").put("details", details)).toString())
    }

    private fun parser(http: FakeHttp, key: String? = "secret-key", busyRetries: Int = 0) =
        GeminiCloudMealParser({ key }, http = http, busyRetries = busyRetries)

    private fun parse(p: GeminiCloudMealParser, text: String) = runBlocking { p.parse(text) }

    @Test
    fun `answer goes through the shared code rules`() {
        val http = FakeHttp(answer("""{"isFoodLog":true,"items":[{"name":"Roti ","quantity":2,"unit":"piece"},{"name":"dal","quantity":1,"unit":"bowl"}]}""", thought = true))
        val items = parse(parser(http), "2 roti aur dal").getOrThrow()
        assertEquals(listOf("roti", "dal"), items.map { it.name })
        assertEquals(PortionBasis.STATED, items[0].basis)
        assertEquals(PortionBasis.ASSUMED, items[1].basis)  // from BasisRules, not the model
        assertEquals("katori", items[1].unit)               // default unit table: no unit was said
    }

    @Test
    fun `key travels in a header, never the URL, and the request carries the schema`() {
        val http = FakeHttp(answer("""{"isFoodLog":true,"items":[]}"""))
        parse(parser(http), "chai")
        val (url, headers, body) = http.calls.single()
        assertFalse(url.contains("secret-key"))
        assertEquals("secret-key", headers["x-goog-api-key"])
        val config = JSONObject(body!!).getJSONObject("generationConfig")
        assertEquals("application/json", config.getString("responseMimeType"))
        assertTrue(config.getJSONObject("responseJsonSchema").getJSONObject("properties").has("isFoodLog"))
        assertTrue(JSONObject(body).toString().contains("Text: chai"))
    }

    @Test
    fun `not a food log, and questions cost no call`() {
        val http = FakeHttp(answer("""{"isFoodLog":false,"items":[{"name":"water","quantity":1,"unit":"glass"}]}"""))
        assertEquals(emptyList<ParsedItem>(), parse(parser(http), "hello").getOrThrow())
        val none = FakeHttp()
        assertEquals(emptyList<ParsedItem>(), parse(parser(none), "how many calories in roti?").getOrThrow())
        assertTrue(none.calls.isEmpty())
    }

    @Test
    fun `bad output is retried once, then reported`() {
        val ok = FakeHttp(answer("not json"), answer("""{"isFoodLog":true,"items":[{"name":"idli","quantity":3,"unit":"piece"}]}"""))
        assertEquals(3.0, parse(parser(ok), "3 idli").getOrThrow().single().quantity, 0.0)
        val bad = FakeHttp(answer("not json"), answer("["))
        assertTrue(parse(parser(bad), "3 idli").exceptionOrNull() is ParseException.BadOutput)
    }

    @Test
    fun `errors map to what the fallback and eval need`() {
        val keyDetail = JSONArray().put(JSONObject().put("reason", "API_KEY_INVALID"))
        assertTrue(parse(parser(FakeHttp(error(400, "INVALID_ARGUMENT", keyDetail))), "chai").exceptionOrNull() is ParseException.BadKey)
        assertTrue(parse(parser(FakeHttp(error(400, "INVALID_ARGUMENT"))), "chai").exceptionOrNull() is ParseException.Failed)
        assertTrue(parse(parser(FakeHttp({ throw IOException("no route") })), "chai").exceptionOrNull() is ParseException.Offline)
        assertTrue(parse(parser(FakeHttp(), key = null), "chai").exceptionOrNull() is ParseException.BadKey)

        val retry = JSONArray().put(JSONObject().put("@type", "type.googleapis.com/google.rpc.RetryInfo").put("retryDelay", "1.5s"))
        val busy = parse(parser(FakeHttp(error(429, "RESOURCE_EXHAUSTED", retry))), "chai").exceptionOrNull()
        assertEquals(1500L, (busy as ParseException.Busy).retryAfterMs)
    }

    @Test
    fun `daily quota pauses the cloud until Google's reset time, with no calls meanwhile`() {
        val details = JSONArray()
            .put(JSONObject().put("violations", JSONArray().put(JSONObject().put("quotaId", "GenerateRequestsPerDayPerProjectPerModel-FreeTier"))))
            .put(JSONObject().put("retryDelay", "100s"))
        var clock = 0L
        val http = FakeHttp(error(429, "RESOURCE_EXHAUSTED", details), answer("""{"isFoodLog":true,"items":[]}"""))
        val p = GeminiCloudMealParser({ "k" }, http = http, now = { clock })
        assertTrue(parse(p, "chai").exceptionOrNull() is ParseException.QuotaExhausted)
        clock = 99_000
        assertTrue(parse(p, "chai").exceptionOrNull() is ParseException.QuotaExhausted)
        assertEquals(1, http.calls.size)  // paused: no round trip
        clock = 100_000
        assertTrue(parse(p, "chai").isSuccess)
    }

    @Test
    fun `key check sends no meal text`() {
        val http = FakeHttp({ GeminiCloudMealParser.Response(200, "{}") }, error(400, "INVALID_ARGUMENT"), { throw IOException() })
        val p = parser(http)
        assertEquals(GeminiCloudMealParser.KeyCheck.Ok, runBlocking { p.check(" new-key ") })
        assertEquals("new-key", http.calls[0].second["x-goog-api-key"])
        assertEquals(null, http.calls[0].third)
        assertEquals(GeminiCloudMealParser.KeyCheck.Invalid, runBlocking { p.check("x") })
        assertEquals(GeminiCloudMealParser.KeyCheck.Offline, runBlocking { p.check("x") })
    }

    // ---- fallback ----

    private class Stub(val result: Result<List<ParsedItem>>) : MealParser {
        var calls = 0
        override suspend fun parse(input: String) = result.also { calls++ }
    }

    private val dal = listOf(ParsedItem("dal", 1.0, "katori", PortionBasis.ASSUMED))

    @Test
    fun `fallback order`() {
        fun run(cloud: Stub, cloudReady: Boolean, online: Boolean, nano: Stub, nanoReady: Boolean) =
            runBlocking { FallbackMealParser(cloud, { cloudReady }, { online }, nano, { nanoReady }).parse("dal") }

        val okCloud = Stub(Result.success(dal))
        val okNano = Stub(Result.success(dal))
        assertTrue(run(okCloud, true, true, okNano, true).isSuccess)
        assertEquals(1 to 0, okCloud.calls to okNano.calls)

        val down = Stub(Result.failure(ParseException.Offline(IOException())))
        assertTrue(run(down, true, true, okNano, true).isSuccess)  // cloud error → Nano
        assertEquals(1, okNano.calls)

        val offline = Stub(Result.success(dal))
        run(offline, true, false, okNano, true)                      // offline: cloud not tried
        assertEquals(0, offline.calls)

        // Neither: Unavailable, which the Today screen turns into a search.
        assertTrue(run(down, true, true, Stub(Result.success(dal)), false).exceptionOrNull() is ParseException.Unavailable)
        assertTrue(run(okCloud, false, true, Stub(Result.success(dal)), false).exceptionOrNull() is ParseException.Unavailable)
    }
}
