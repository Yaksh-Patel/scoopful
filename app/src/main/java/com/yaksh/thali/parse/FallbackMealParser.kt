package com.yaksh.thali.parse

import kotlinx.coroutines.CancellationException

/**
 * Cloud when a key is saved and the phone is online (Yaksh's call, no toggle); Nano when offline
 * or on any cloud error. When neither can answer it fails with [ParseException.Unavailable], which
 * the Today screen turns into a food-list search instead of an error.
 */
class FallbackMealParser(
    private val cloud: MealParser,
    private val cloudReady: () -> Boolean,
    private val online: () -> Boolean,
    private val nano: MealParser,
    private val nanoReady: () -> Boolean,
    /** Which parser answered, for logcat. Never the text or the key. */
    private val report: (String) -> Unit = {},
    /** The cloud model that answered the last call, as the user knows it ("Claude"). */
    private val cloudName: () -> String? = { null },
) : MealParser {

    /** Who read the last successful parse: a cloud model's name, or "Gemini Nano". Shown under the chips. */
    @Volatile var answeredBy: String? = null
        private set

    override suspend fun parse(input: String): Result<List<ParsedItem>> {
        var cloudError: Throwable? = null
        if (cloudReady() && online()) {
            val r = cloud.parse(input)
            r.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            // Too long is the input's fault, not the cloud's: Nano would refuse it too.
            if (r.isSuccess || r.exceptionOrNull() is ParseException.TooLong) return r.also { report("cloud"); answeredBy = cloudName() }
            cloudError = r.exceptionOrNull()
            report("cloud failed: ${cloudError?.let { it::class.simpleName }}")
        }
        if (nanoReady()) return nano.parse(input).also { report("nano"); answeredBy = NANO }
        return Result.failure(ParseException.Unavailable(cloudError ?: IllegalStateException("no parser ready")))
    }

    companion object {
        const val NANO = "Gemini Nano, on this phone"
    }
}
