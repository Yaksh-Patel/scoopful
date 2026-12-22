package com.yaksh.thali.parse

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.GenerativeModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * [MealParser] backed by on-device Gemini Nano via the ML Kit GenAI Prompt API.
 *
 * **Main-safe:** every call hops to [io] itself. Collecting [download] on the main thread
 * froze the UI into an ANR on device, so callers must never have to remember this.
 *
 * **One model call per meal, normally.** AICore rate-limits each app (~1 call per 6 s once the
 * opening burst is spent — see API-NOTES.md), so retries are deliberately few:
 * - BUSY: wait the delay AICore suggests (capped) and try once more, [busyRetries] times.
 * - Unusable output: one retry. Structured output had 0 failures in 237 calls in the p0 baseline,
 *   so this is insurance, not a loop.
 * - Each call gives up after [timeoutMs], and the whole parse, retries and waits included, after
 *   [totalTimeoutMs]: a busy wait plus two slow calls could otherwise keep the user waiting a minute.
 *
 * Failures surface as [ParseException] subtypes the UI can act on.
 */
class GeminiNanoMealParser(
    /** Which prompt/schema/model setting to use. Chunk 7 compares these; see [NanoVariants]. */
    val variant: NanoVariant = NanoVariants.DEFAULT,
    private val model: GenerativeModel = variant.client(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** The eval runner passes 0 so it can pace and account for retries itself. */
    private val busyRetries: Int = 1,
    private val timeoutMs: Long = 20_000,
    private val totalTimeoutMs: Long = TOTAL_TIMEOUT_MS,
) : MealParser {

    suspend fun availability(): ParserAvailability = withContext(io) {
        when (model.checkStatus()) {
            FeatureStatus.AVAILABLE -> ParserAvailability.Ready
            FeatureStatus.DOWNLOADABLE -> ParserAvailability.Downloadable
            FeatureStatus.DOWNLOADING -> ParserAvailability.Downloading
            else -> ParserAvailability.Unavailable("Gemini Nano is not supported on this device")
        }
    }

    /** Only meaningful when [availability] is Downloadable — check first. */
    fun download(): Flow<DownloadStatus> = model.download().flowOn(io)

    /**
     * Gets Nano ready for the app screen: downloads it if needed, waits out a download already
     * running, then warms up. Emits each availability as it changes, ending with Ready or
     * Unavailable. Keeps ML Kit's download types out of UI code.
     */
    fun prepare(): Flow<ParserAvailability> = flow {
        var status = availability()
        emit(status)
        if (status == ParserAvailability.Downloadable) {
            emit(ParserAvailability.Downloading)
            download().collect { d ->
                if (d is DownloadStatus.DownloadFailed) emit(ParserAvailability.Unavailable("Model download failed: ${d.e.message}"))
            }
            status = availability()
            emit(status)
        }
        while (status == ParserAvailability.Downloading) {
            delay(DOWNLOAD_POLL_MS)
            status = availability()
            if (status != ParserAvailability.Downloading) emit(status)
        }
        // A failed warmup only costs latency on the first parse; the parse reports real errors.
        if (status == ParserAvailability.Ready) runCatching { warmup() }.onFailure { if (it is CancellationException) throw it }
    }

    /** Optional, but moves the first-call cost off the user's first tap. */
    suspend fun warmup() = withContext(io) { model.warmup() }

    suspend fun supportsStructuredOutput(): Boolean =
        withContext(io) { model.isStructuredOutputFeatureAvailable() }

    suspend fun tokenLimit(): Int = withContext(io) { model.getTokenLimit() }

    /** Which Nano build answered. Recorded with every eval run, since AICore updates it silently. */
    suspend fun baseModelName(): String = withContext(io) { model.getBaseModelName() }

    override suspend fun parse(input: String): Result<List<ParsedItem>> = withContext(io) {
        val text = input.trim()
        when {
            // Nothing to parse is a valid empty answer, not an error — and costs no quota.
            text.isEmpty() -> Result.success(emptyList())
            text.length > MAX_INPUT_CHARS -> Result.failure(ParseException.TooLong(text.length))
            // withTimeoutOrNull, not withTimeout: its timeout must become a ParseException, not a
            // CancellationException that the line below would rethrow as if the user had left.
            else -> runCatching { withTimeoutOrNull(totalTimeoutMs) { parseWithRetries(text) } ?: throw ParseException.TimedOut(totalTimeoutMs) }
                .onFailure { if (it is CancellationException) throw it }
        }
    }

    private suspend fun parseWithRetries(text: String): List<ParsedItem> {
        var busyLeft = busyRetries
        var badOutputLeft = 1
        while (true) {
            try {
                return callOnce(text)
            } catch (e: ParseException.Busy) {
                if (busyLeft-- <= 0) throw e
                delay((e.retryAfterMs ?: DEFAULT_BUSY_WAIT_MS).coerceIn(1_000, MAX_BUSY_WAIT_MS))
            } catch (e: ParseException.BadOutput) {
                if (badOutputLeft-- <= 0) throw e
            }
        }
    }

    private suspend fun callOnce(text: String): List<ParsedItem> = try {
        withTimeoutOrNull(timeoutMs) { variant.parse(model, text) }
            ?: throw ParseException.TimedOut(timeoutMs)
    } catch (e: GenAiException) {
        throw classify(e)
    }

    private fun classify(e: GenAiException): ParseException = when (e.errorCode) {
        GenAiException.ErrorCode.BUSY -> ParseException.Busy(e.retryDelay?.toMillis(), e)
        GenAiException.ErrorCode.PER_APP_BATTERY_USE_QUOTA_EXCEEDED -> ParseException.QuotaExhausted(e)
        GenAiException.ErrorCode.BACKGROUND_USE_BLOCKED -> ParseException.NotInForeground(e)
        GenAiException.ErrorCode.NOT_AVAILABLE,
        GenAiException.ErrorCode.NOT_SUPPORTED,
        GenAiException.ErrorCode.AICORE_INCOMPATIBLE,
        GenAiException.ErrorCode.NEEDS_SYSTEM_UPDATE,
        GenAiException.ErrorCode.NOT_ENOUGH_DISK_SPACE -> ParseException.Unavailable(e)
        GenAiException.ErrorCode.STRUCTURED_OUTPUT_RESPONSE_ERROR,
        GenAiException.ErrorCode.STRUCTURED_OUTPUT_MAX_TOKENS_ERROR,
        GenAiException.ErrorCode.RESPONSE_PROCESSING_ERROR,
        GenAiException.ErrorCode.RESPONSE_GENERATION_ERROR -> ParseException.BadOutput("error ${e.errorCode}", e)
        else -> ParseException.Failed(e)
    }

    companion object {
        /** Far beyond any meal description; well inside Nano's ~4,000-token input cap. */
        private const val MAX_INPUT_CHARS = 600
        /** One call's 20 s timeout plus a short busy wait or a quick retry; never two slow calls. */
        const val TOTAL_TIMEOUT_MS = 25_000L
        private const val DEFAULT_BUSY_WAIT_MS = 6_000L
        private const val MAX_BUSY_WAIT_MS = 10_000L
        private const val DOWNLOAD_POLL_MS = 5_000L
    }
}
