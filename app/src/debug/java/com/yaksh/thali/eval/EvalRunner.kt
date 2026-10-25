package com.yaksh.thali.eval

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.genai.common.GenAiException
import com.yaksh.thali.parse.GeminiNanoMealParser
import com.yaksh.thali.parse.NanoVariant
import com.yaksh.thali.parse.NanoVariants
import com.yaksh.thali.parse.ParsedItem
import com.yaksh.thali.parse.ParserAvailability
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Runs inputs through the real parser on device and writes raw answers to
 * `files/eval/thali-eval-<run>.jsonl`. **No scoring happens here** — `./eval` scores on the Mac,
 * so scoring can change and old runs can be re-scored without rebuilding the app.
 *
 * Modes:
 * - **DEV**: the ~40-row dev subset of the golden set, one variant. ~5–8 min.
 * - **FULL**: all 237 rows, one variant. ~30 min. Reports dev and holdout separately.
 * - **BENCH**: latency only. Every variant on a few fixed inputs, round-robin, so heat and
 *   quota state hit all variants equally.
 *
 * AICore limits each app (first device run, 2026-10-14): calls go through freely for ~2 minutes,
 * then `BUSY` allows roughly one call every 6 s, and Nano refuses calls while the app isn't in
 * the foreground. So every call waits for the foreground, honours the exception's retry delay,
 * and paces itself once rate-limited, instead of burning rows on errors.
 *
 * **Heat:** the first latency bench (2026-10-15) showed calls roughly doubling in time after
 * ~3 min of back-to-back inference (Tensor G4 thermal throttling). Measured that way, a user's
 * real experience — one meal at a time, phone cool — was overstated about 2x. So after each call
 * the runner rests at least as long as the call took (≤50% duty cycle), and records the
 * device's thermal status, headroom and battery temperature with every call.
 */
class EvalRunner(app: Application) : AndroidViewModel(app) {

    enum class Mode { DEV, FULL, BENCH }

    data class State(
        val running: Boolean = false,
        val status: String = "Idle",
        val model: String? = null,
        val variantId: String = NanoVariants.DEFAULT.id,
        val done: Int = 0,
        val total: Int = 0,
        val errors: Int = 0,
        val lastLatencyMs: Long? = null,
        val lastInput: String? = null,
        val file: File? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private val foreground = MutableStateFlow(true)

    // busyRetries = 0: the runner paces and counts retries itself.
    private val parsers = mutableMapOf<String, GeminiNanoMealParser>()
    private fun parser(v: NanoVariant) = parsers.getOrPut(v.id) { GeminiNanoMealParser(v, busyRetries = 0) }

    // Pacing is shared across a whole run, whatever variant is calling.
    private var minIntervalMs = 0L
    private var lastCallAt = 0L

    /** Called by the activity from onStart / onStop. */
    fun setForeground(value: Boolean) {
        foreground.value = value
    }

    fun select(variantId: String) {
        if (!_state.value.running) _state.update { it.copy(variantId = variantId) }
    }

    fun run(mode: Mode) {
        if (_state.value.running) return
        viewModelScope.launch {
            val variant = NanoVariants.byId(_state.value.variantId) ?: NanoVariants.DEFAULT
            _state.update { State(running = true, status = "Checking model…", model = it.model, variantId = it.variantId) }
            try {
                val probe = parser(NanoVariants.DEFAULT)
                val availability = probe.availability()
                if (availability != ParserAvailability.Ready) {
                    _state.update { it.copy(status = "Model not ready: $availability") }
                    return@launch
                }
                val model = runCatching { probe.baseModelName() }.getOrNull()
                _state.update { it.copy(model = model, status = "Warming up…") }
                // Load Nano before the clock starts, so the first call isn't charged for the cold start.
                runCatching { probe.warmup() }
                minIntervalMs = 0
                lastCallAt = 0
                val file = withContext(Dispatchers.IO) { newRunFile() }
                _state.update { it.copy(status = "Running", file = file) }
                val finished = withContext(Dispatchers.IO) {
                    file.bufferedWriter().use { out ->
                        when (mode) {
                            Mode.BENCH -> runBench(out, model, file)
                            else -> runGolden(out, mode, variant, model, file)
                        }
                    }
                }
                if (finished) _state.update { it.copy(status = "Done — tap Share results") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(status = "Failed: ${e.message}") }
            } finally {
                _state.update { it.copy(running = false) }
            }
        }
    }

    // --- golden-set runs ------------------------------------------------------------------------

    private suspend fun runGolden(out: BufferedWriter, mode: Mode, variant: NanoVariant, model: String?, file: File): Boolean {
        val rows = readGolden().filter { mode == Mode.FULL || it.dev }
        _state.update { it.copy(total = rows.size) }
        out.writeLine(
            meta(model, file, mode)
                .put("prompt_version", variant.id)
                .put("variant_summary", variant.summary)
                .put("fields", JSONArray(variant.fields))
                .put("rows", rows.size)
        )
        val t0 = SystemClock.elapsedRealtime()
        var earlyErrors = 0
        for ((index, row) in rows.withIndex()) {
            val call = callPaced(parser(variant), row.input)
            val line = call.toJson()
                .put("type", "row")
                .put("id", row.id)
                .put("input", row.input)
                // Offset from run start: lets the report show thermal drift across the run.
                .put("started_ms", call.startedAt - t0)
            out.writeLine(line)
            progress(index, call, "${row.id}: ${row.input}")
            // A schema Nano rejects fails every call in milliseconds. Don't grind through them all.
            if (index < EARLY_ABORT_ROWS && call.error != null) earlyErrors++
            if (index == EARLY_ABORT_ROWS - 1 && earlyErrors == EARLY_ABORT_ROWS) {
                _state.update { it.copy(status = "Stopped: the first $EARLY_ABORT_ROWS rows all failed (${call.error}). Check the schema before re-running.") }
                return false
            }
            if (call.batteryQuota) return stoppedForBattery()
            delay(PAUSE_MS)
        }
        return true
    }

    // --- latency bench --------------------------------------------------------------------------

    private suspend fun runBench(out: BufferedWriter, model: String?, file: File): Boolean {
        val variants = NanoVariants.ALL
        // Round 0 warms each variant up (new schema, new client) and is reported separately.
        val schedule = buildList {
            variants.forEach { add(Triple(0, BENCH_INPUTS.first(), it)) }
            for (round in 1..BENCH_REPEATS) for (input in BENCH_INPUTS) for (v in variants) add(Triple(round, input, v))
        }
        _state.update { it.copy(total = schedule.size) }
        out.writeLine(
            meta(model, file, Mode.BENCH)
                .put("variants", JSONArray(variants.map { it.id }))
                .put("inputs", JSONArray(BENCH_INPUTS.map { it.second }))
                .put("repeats", BENCH_REPEATS)
        )
        for ((index, entry) in schedule.withIndex()) {
            val (round, input, variant) = entry
            val call = callPaced(parser(variant), input.second)
            out.writeLine(
                call.toJson()
                    .put("type", "bench")
                    .put("variant", variant.id)
                    .put("input_id", input.first)
                    .put("input", input.second)
                    .put("round", round)
                    .put("warmup", round == 0)
            )
            progress(index, call, "${variant.id} · ${input.second}")
            if (call.batteryQuota) return stoppedForBattery()
            delay(PAUSE_MS)
        }
        return true
    }

    // --- one paced call -------------------------------------------------------------------------

    private class Call(
        val result: Result<List<ParsedItem>>?,
        val latencyMs: Long,
        val startedAt: Long,
        val attempts: Int,
        val waitedMs: Long,
        val thermal: JSONObject,
    ) {
        val genAi: GenAiException? = result?.exceptionOrNull()?.genAi()
        val error: String? = when {
            result == null -> "timeout"
            result.isFailure -> result.exceptionOrNull().toString()
            else -> null
        }
        val batteryQuota get() = genAi?.errorCode == GenAiException.ErrorCode.PER_APP_BATTERY_USE_QUOTA_EXCEEDED

        fun toJson(): JSONObject = JSONObject()
            .put("latency_ms", latencyMs)
            .put("attempts", attempts)
            .put("waited_ms", waitedMs)
            .put("thermal", thermal)
            .apply {
                if (error == null) {
                    put("items", JSONArray(result!!.getOrThrow().map { it.toJson() }))
                } else {
                    put("error", error)
                    genAi?.let { put("error_code", it.errorCode) }
                }
            }
    }

    private suspend fun callPaced(parser: GeminiNanoMealParser, input: String): Call {
        var attempts = 0
        var waitedMs = 0L
        while (true) {
            waitedMs += awaitForeground()
            val gap = lastCallAt + minIntervalMs - SystemClock.elapsedRealtime()
            if (gap > 0) {
                delay(gap); waitedMs += gap
            }
            attempts++
            val thermal = thermalSnapshot()
            val start = SystemClock.elapsedRealtime()
            lastCallAt = start
            val result = withTimeoutOrNull(ROW_TIMEOUT_MS) { parser.parse(input) }
            val call = Call(result, SystemClock.elapsedRealtime() - start, start, attempts, waitedMs, thermal)
            val e = call.genAi ?: return call.also { cooldown(it) }
            if (attempts >= MAX_ATTEMPTS) return call
            when (e.errorCode) {
                GenAiException.ErrorCode.BUSY -> {
                    minIntervalMs = maxOf(minIntervalMs, RATE_LIMITED_INTERVAL_MS)
                    val wait = e.retryDelay?.toMillis()?.coerceIn(1_000, 60_000)
                        ?: (5_000L shl (attempts - 1)).coerceAtMost(30_000)
                    _state.update { it.copy(status = "Rate-limited by AICore — waiting ${wait / 1000}s") }
                    delay(wait); waitedMs += wait
                }
                // The activity can think it's visible while AICore disagrees (e.g. screen locked).
                GenAiException.ErrorCode.BACKGROUND_USE_BLOCKED -> {
                    delay(2_000); waitedMs += 2_000
                }
                else -> return call
            }
        }
    }

    /** Rest at least as long as the call took, so the phone idles ≥50% of the time. */
    private suspend fun cooldown(call: Call) {
        val rest = (call.latencyMs * COOLDOWN_FACTOR).toLong()
        if (rest > 0) {
            _state.update { it.copy(status = "Cooling down ${rest / 1000}s") }
            delay(rest)
        }
    }

    /** Device heat at call time: thermal status (0 = none … 6 = shutdown), headroom, battery °C. */
    private fun thermalSnapshot(): JSONObject {
        val app = getApplication<Application>()
        val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        val json = JSONObject()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) json.put("status", pm.currentThermalStatus)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // 1.0 = at the throttling threshold. NaN when unsupported or polled too often.
            val headroom = pm.getThermalHeadroom(0)
            if (!headroom.isNaN()) json.put("headroom", headroom.toDouble())
        }
        val battery = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            ?.takeIf { it != Int.MIN_VALUE }
            ?.let { json.put("battery_c", it / 10.0) }
        return json
    }

    private fun progress(index: Int, call: Call, label: String) = _state.update {
        it.copy(
            status = "Running",
            done = index + 1,
            errors = it.errors + if (call.error != null) 1 else 0,
            lastLatencyMs = call.latencyMs,
            lastInput = label,
        )
    }

    private fun stoppedForBattery(): Boolean {
        // A battery quota is not a short rate limit; stop rather than fail every row.
        _state.update { it.copy(status = "Stopped: AICore battery quota exceeded. Try later.") }
        return false
    }

    /** Suspends while the eval screen isn't in front. Returns how long it waited. */
    private suspend fun awaitForeground(): Long {
        if (foreground.value) return 0
        _state.update { it.copy(status = "Paused — come back to Scoopful Eval to continue") }
        val from = SystemClock.elapsedRealtime()
        foreground.first { it }
        _state.update { it.copy(status = "Running") }
        return SystemClock.elapsedRealtime() - from
    }

    // --- files ----------------------------------------------------------------------------------

    private data class GoldenRow(val id: String, val input: String, val dev: Boolean)

    private fun readGolden(): List<GoldenRow> =
        getApplication<Application>().assets.open("golden.jsonl").bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() }
                .map { JSONObject(it) }
                .map { GoldenRow(it.getString("id"), it.getString("input"), it.optBoolean("dev")) }
                .toList()
        }

    private fun newRunFile(): File {
        val dir = File(getApplication<Application>().getExternalFilesDir(null), "eval").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        return File(dir, "thali-eval-$stamp.jsonl")
    }

    private fun meta(model: String?, file: File, mode: Mode): JSONObject {
        val app = getApplication<Application>()
        val version = app.packageManager.getPackageInfo(app.packageName, 0).versionName
        return JSONObject()
            .put("type", "meta")
            .put("mode", mode.name.lowercase())
            .put("subset", if (mode == Mode.DEV) "dev" else "full")
            .put("run_id", file.nameWithoutExtension.removePrefix("thali-eval-"))
            .put("model", model ?: JSONObject.NULL)
            .put("device", Build.MODEL)
            .put("android_sdk", Build.VERSION.SDK_INT)
            .put("app_version", version)
            .put("pause_ms", PAUSE_MS)
            .put("runner", "v4-cooldown")
            .put("cooldown_factor", COOLDOWN_FACTOR)
    }

    private fun BufferedWriter.writeLine(json: JSONObject) {
        write(json.toString())
        newLine()
        flush()  // a run that dies halfway still leaves usable data
    }

    private companion object {
        const val ROW_TIMEOUT_MS = 30_000L

        /** Breathing room between calls. Tensor G4 throttles after ~3 min of sustained load. */
        const val PAUSE_MS = 250L

        /** Observed sustainable rate once AICore starts limiting: ~1 call per 6 s. */
        const val RATE_LIMITED_INTERVAL_MS = 6_500L

        const val MAX_ATTEMPTS = 8
        const val EARLY_ABORT_ROWS = 3

        /** Rest = latency × this after every call. 1.0 → the phone is busy at most half the time. */
        const val COOLDOWN_FACTOR = 1.0

        /** 1, 2 and 5 items plus junk: enough to separate fixed overhead from per-item cost. */
        val BENCH_INPUTS = listOf(
            "one" to "chai",
            "two" to "2 roti aur dal",
            "five" to "2 roti, dal, bhindi, salad aur dahi",
            "junk" to "hello",
        )
        const val BENCH_REPEATS = 3

        /** The ML Kit error behind a failure, wherever it sits in the cause chain. */
        fun Throwable.genAi(): GenAiException? =
            generateSequence(this) { it.cause }.filterIsInstance<GenAiException>().firstOrNull()

        fun ParsedItem.toJson(): JSONObject = JSONObject()
            .put("name", name)
            .put("quantity", quantity)
            .put("unit", unit)
            .put("basis", basis.name.lowercase())
            .apply { sugar?.let { put("sugar", it.name.lowercase()) } }
    }
}
