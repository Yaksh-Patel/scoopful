package com.yaksh.thali.parse

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Not a test: the cloud parser's eval, on the JVM against the real API (Gemini, Groq, Claude, OpenAI). Skipped unless
 * asked for; run through `./eval cloud …`, which then scores the file. The key is read from
 * `~/.thali/gemini-key` (or THALI_GEMINI_KEY_FILE): outside every repo.
 *
 * Two modes:
 * - **next** (`./eval cloud next`): the free tier allows 20 calls a day per model, so one run is
 *   built up over days in `evals/runs/cloud-<model>-<variant>/predictions.jsonl`. Each call adds up
 *   to `cloudBatch` rows not yet answered, fresh rows first (the honest number), then dev, then
 *   holdout. Stops cleanly when the day's quota is spent. Only when Yaksh asks: never scheduled.
 * - **dev | full**: one run in a sitting, to `evals/runs/incoming/` (needs a paid key for full).
 */
class CloudEvalRun {

    private val root = File("..").canonicalFile.takeIf { File(it, "evals/golden.jsonl").exists() } ?: File(".").canonicalFile

    @Test
    fun run() {
        assumeTrue("cloud eval not requested", System.getProperty("thali.cloudEval") != null)
        val provider = System.getProperty("thali.cloudProvider")?.let { p -> CloudProvider.entries.first { it.name.equals(p, ignoreCase = true) } }
            ?: CloudProvider.GEMINI
        val name = provider.name.lowercase()
        val keyFile = File(System.getenv("THALI_${provider.name}_KEY_FILE") ?: "${System.getProperty("user.home")}/.thali/$name-key")
        check(keyFile.exists()) { "No key at $keyFile" }
        val key = keyFile.readText().trim()
        val subset = System.getProperty("thali.cloudSubset") ?: "dev"
        val model = System.getProperty("thali.cloudModel")
        val variant = System.getProperty("thali.cloudVariant")?.let { CloudVariants.byId(it) ?: error("no variant $it") }
            ?: CloudVariants.DEFAULT
        // Per-minute limits aren't published per model; stay under ~12/min and wait out short 429s.
        val paceMs = System.getProperty("thali.cloudPaceMs")?.toLong() ?: 5_000L
        // Long timeout: score accuracy cleanly; the report counts calls over the app's limit.
        val parser: CloudParser = when (provider) {
            CloudProvider.GEMINI -> GeminiCloudMealParser({ key }, variant, model ?: GeminiCloudMealParser.DEFAULT_MODEL, readTimeoutMs = 90_000, busyRetries = 2)
            CloudProvider.GROQ -> GroqMealParser({ key }, variant, model ?: GroqMealParser.DEFAULT_MODEL, readTimeoutMs = 90_000, busyRetries = 2)
            CloudProvider.CLAUDE -> ClaudeMealParser({ key }, variant, model ?: ClaudeMealParser.DEFAULT_MODEL, readTimeoutMs = 90_000, busyRetries = 2)
            CloudProvider.OPENAI -> OpenAiMealParser({ key }, variant, model ?: OpenAiMealParser.DEFAULT_MODEL, readTimeoutMs = 90_000, busyRetries = 2)
        }
        val golden = File(root, "evals/golden.jsonl").readLines().filter { it.isNotBlank() }.map(::JSONObject)

        if (subset == "next") {
            next(parser, golden, System.getProperty("thali.cloudBatch")?.toInt() ?: 20, paceMs)
            return
        }
        val rows = golden.filter { subset == "full" || it.optBoolean("dev") }
        val runId = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        val out = File(root, "evals/runs/incoming/thali-eval-$runId.jsonl").apply { parentFile.mkdirs() }
        val lines = mutableListOf(meta(runId, subset, parser, paceMs, rows.size))
        val t0 = System.currentTimeMillis()
        for ((i, g) in rows.withIndex()) {
            val row = call(parser, g, t0)
            lines += row
            out.writeText(lines.joinToString("\n", postfix = "\n") { it.toString() })
            println("[${i + 1}/${rows.size}] ${g.getString("id")} ${row.getLong("latency_ms")}ms ${row.optString("error")}")
            if (row.optString("error").startsWith("QuotaExhausted")) break
            Thread.sleep((paceMs - row.getLong("latency_ms")).coerceAtLeast(0))
        }
        report(lines.drop(1))
        println("wrote ${out.relativeTo(root)}")
    }

    /** Adds up to [batch] unanswered rows to the model's cumulative run. */
    private fun next(parser: CloudParser, golden: List<JSONObject>, batch: Int, paceMs: Long) {
        val runId = "cloud-${parser.model.replace('/', '_')}-${parser.variant.id}"
        val file = File(root, "evals/runs/$runId/predictions.jsonl").apply { parentFile.mkdirs() }
        val old = if (file.exists()) file.readLines().filter { it.isNotBlank() }.map(::JSONObject) else emptyList()
        // Errored rows are dropped and asked again; answered rows are never re-run.
        val answered = old.filter { it.optString("type") == "row" && !it.has("error") }
        val done = answered.map { it.getString("id") }.toSet()
        val order = golden.filter { it.optBoolean("fresh") } + golden.filter { it.optBoolean("dev") } +
            golden.filter { !it.optBoolean("fresh") && !it.optBoolean("dev") }
        val todo = order.filter { it.getString("id") !in done }.take(batch)
        val lines = mutableListOf(meta(runId, "full", parser, paceMs, golden.size)) + answered.toMutableList()
        val added = mutableListOf<JSONObject>()
        val t0 = System.currentTimeMillis()
        for ((i, g) in todo.withIndex()) {
            val row = call(parser, g, t0)
            println("[${i + 1}/${todo.size}] ${g.getString("id")} ${row.getLong("latency_ms")}ms ${row.optString("error")}")
            if (row.has("error")) {
                if (row.getString("error").startsWith("QuotaExhausted")) { println("daily quota spent: stopping"); break }
                continue  // asked again next time
            }
            added += row
            file.writeText((lines + added).joinToString("\n", postfix = "\n") { it.toString() })
            Thread.sleep((paceMs - row.getLong("latency_ms")).coerceAtLeast(0))
        }
        if (added.isEmpty() && !file.exists()) return
        file.writeText((lines + added).joinToString("\n", postfix = "\n") { it.toString() })
        val all = answered + added
        val ids = all.map { it.getString("id") }.toSet()
        fun count(rows: List<JSONObject>) = "${rows.count { it.getString("id") in ids }}/${rows.size}"
        println("progress: ${ids.size}/${golden.size} rows (+${added.size} today) · fresh ${count(golden.filter { it.optBoolean("fresh") })} · " +
            "dev ${count(golden.filter { it.optBoolean("dev") })} · holdout ${count(golden.filter { !it.optBoolean("fresh") && !it.optBoolean("dev") })}")
        report(all)
        println("wrote ${file.relativeTo(root)}")
    }

    private fun call(parser: CloudParser, g: JSONObject, t0: Long): JSONObject {
        val start = System.currentTimeMillis()
        val result = runBlocking { parser.parse(g.getString("input")) }
        val ms = System.currentTimeMillis() - start
        val row = JSONObject().put("type", "row").put("id", g.getString("id")).put("input", g.getString("input"))
            .put("latency_ms", ms).put("started_ms", start - t0)
            .put("day", LocalDateTime.now().toLocalDate().toString())
        result.fold(
            { items -> row.put("items", JSONArray(items.map { it.toJson() })) },
            { e -> row.put("error", "${e::class.simpleName}: ${e.message}" + (e.cause?.message?.let { " ($it)" } ?: "")) },
        )
        return row
    }

    private fun meta(runId: String, subset: String, parser: CloudParser, paceMs: Long, rows: Int) = JSONObject()
        .put("type", "meta").put("mode", subset).put("subset", subset).put("run_id", runId)
        .put("model", parser.model).put("device", "cloud (JVM on Mac)").put("runner", "jvm-cloud-v1")
        .put("pause_ms", paceMs).put("prompt_version", parser.variant.id).put("variant_summary", parser.variant.summary)
        .put("fields", JSONArray(parser.variant.fields)).put("rows", rows)
        .put("app_timeout_ms", GeminiCloudMealParser.READ_TIMEOUT_MS)

    private fun report(rows: List<JSONObject>) {
        val lat = rows.filter { !it.has("error") }.map { it.getLong("latency_ms") }
        println("over the app's ${GeminiCloudMealParser.READ_TIMEOUT_MS} ms timeout: ${lat.count { it > GeminiCloudMealParser.READ_TIMEOUT_MS }} of ${lat.size}")
    }

    private fun ParsedItem.toJson(): JSONObject = JSONObject()
        .put("name", name).put("quantity", quantity).put("unit", unit).put("basis", basis.name.lowercase())
        .apply { sugar?.let { put("sugar", it.name.lowercase()) } }
}
