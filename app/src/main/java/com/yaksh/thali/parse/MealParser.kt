package com.yaksh.thali.parse

/** Turns "2 roti, dal tadka, aadha katori sabzi" into structured items. */
interface MealParser {
    /** An empty list is a valid answer: the text wasn't a description of food eaten. */
    suspend fun parse(input: String): Result<List<ParsedItem>>
}

/** Whether on-device parsing can run right now. */
sealed interface ParserAvailability {
    data object Ready : ParserAvailability
    data object Downloadable : ParserAvailability
    data object Downloading : ParserAvailability
    data class Unavailable(val reason: String) : ParserAvailability
}

/**
 * Why a parse failed, in terms the UI can act on. The underlying cause (usually an ML Kit
 * `GenAiException`) is kept as [cause] for logging and the eval runner.
 */
sealed class ParseException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** Rate-limited by AICore. Retry after [retryAfterMs] if known. */
    class Busy(val retryAfterMs: Long?, cause: Throwable) : ParseException("On-device model is busy", cause)

    /** The longer-term per-app battery quota. Retrying soon won't help. */
    class QuotaExhausted(cause: Throwable) : ParseException("On-device model quota used up for now", cause)

    /** Nano refuses calls from the background. Only happens if called off-screen. */
    class NotInForeground(cause: Throwable) : ParseException("App must be in the foreground", cause)

    /** Nano missing, unsupported, or needs a system update. Offer manual entry. */
    class Unavailable(cause: Throwable) : ParseException("On-device model unavailable", cause)

    /** The model answered but not in the required shape, even after a retry. */
    class BadOutput(detail: String, cause: Throwable? = null) : ParseException("Unusable model output: $detail", cause)

    /** Input longer than any meal description; refused without calling the model. */
    class TooLong(val length: Int) : ParseException("Input too long ($length characters)")

    class TimedOut(val afterMs: Long) : ParseException("No answer after ${afterMs}ms")

    class Failed(cause: Throwable) : ParseException(cause.message ?: "Parse failed", cause)
}
