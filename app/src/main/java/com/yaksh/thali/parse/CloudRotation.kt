package com.yaksh.thali.parse

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shares meals out between every cloud provider with a key (Yaksh, 2026-10-23: "rotate so it
 * never hits the limit"). Each meal goes to the next provider in turn; one that fails moves the
 * meal on to the next, and one that's rate-limited, out of credit or refusing its key **rests**
 * for a while so later meals don't wait on it. Only when every provider fails or rests does
 * [FallbackMealParser] fall back to Nano.
 *
 * All providers share one prompt and [MealRules], so which one answered changes nothing on screen.
 */
class CloudRotation(
    private val parsers: List<CloudParser>,
    private val hasKey: (CloudProvider) -> Boolean,
    /** The user's "Use in rotation" switch (Settings → Models). Off: never asked, key kept. */
    private val enabled: (CloudProvider) -> Boolean = { true },
    /** "Free first": paid providers only when every free one is resting or off. */
    private val freeFirst: () -> Boolean = { false },
    /** Called after each answer, for "meals read today". */
    private val onAnswered: (CloudProvider) -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis,
    /** Stop trying more providers after this long: Nano's time comes on top. */
    private val budgetMs: Long = BUDGET_MS,
    /** Which provider answered or failed, for logcat. Never the text or a key. */
    private val report: (String) -> Unit = {},
) : MealParser {

    data class Rest(val untilMs: Long, val why: String)

    private val lock = Any()
    private var turn = 0
    private val _rests = MutableStateFlow<Map<CloudProvider, Rest>>(emptyMap())
    /** Providers sitting out, and until when. Settings shows it. */
    val rests: StateFlow<Map<CloudProvider, Rest>> = _rests.asStateFlow()
    private val _lastUsed = MutableStateFlow<CloudProvider?>(null)
    val lastUsed: StateFlow<CloudProvider?> = _lastUsed.asStateFlow()

    /** Whether any provider would be asked right now. */
    fun ready(): Boolean = parsers.any { usable(it.provider) }

    /** Clears a provider's rest: its key was just saved, tested or removed. */
    fun reset(p: CloudProvider) = synchronized(lock) { _rests.value = _rests.value - p }

    /**
     * Usable providers, starting with the one whose turn it is. Advances the turn. With
     * [freeFirst], the free ones come first; the sort is stable, so each group keeps its turns.
     */
    internal fun order(): List<CloudParser> = synchronized(lock) {
        val start = turn++ % parsers.size
        val turned = (parsers.drop(start) + parsers.take(start)).filter { usable(it.provider) }
        if (freeFirst()) turned.sortedBy { !it.provider.free } else turned
    }

    override suspend fun parse(input: String): Result<List<ParsedItem>> {
        val start = now()
        var last: Throwable? = null
        for (p in order()) {
            if (last != null && now() - start > budgetMs) break
            val r = p.parse(input)
            val e = r.exceptionOrNull()
            if (e == null) {
                _lastUsed.value = p.provider
                onAnswered(p.provider)
                report("${p.provider} answered")
                return r
            }
            if (e is CancellationException) throw e
            // Too long is the input's fault: every provider would refuse it.
            if (e is ParseException.TooLong) return r
            report("${p.provider} failed: ${e::class.simpleName}")
            restFor(e)?.let { (ms, why) -> synchronized(lock) { _rests.value = _rests.value + (p.provider to Rest(now() + ms, why)) } }
            last = e
            if (e is ParseException.Offline) break  // the phone's network, not the provider's
        }
        return Result.failure(last ?: ParseException.Unavailable(IllegalStateException("no cloud provider ready")))
    }

    private fun usable(p: CloudProvider): Boolean {
        if (!hasKey(p) || !enabled(p)) return false
        val rest = _rests.value[p] ?: return true
        return now() >= rest.untilMs
    }

    companion object {
        const val BUDGET_MS = 14_000L
        private const val MINUTE = 60_000L
        private const val HOUR = 60 * MINUTE

        /** How long a provider sits out after [e], and why (as Settings says it); null = not at all. */
        internal fun restFor(e: Throwable): Pair<Long, String>? = when (e) {
            is ParseException.Busy -> (e.retryAfterMs ?: MINUTE).coerceIn(5_000, 10 * MINUTE) to "busy"
            is ParseException.QuotaExhausted -> HOUR to "limit reached"
            is ParseException.BadKey -> 6 * HOUR to "key refused"
            is ParseException.TimedOut -> MINUTE to "slow to answer"
            is ParseException.Failed -> 5 * MINUTE to "error"
            else -> null  // BadOutput (already retried once), Offline
        }
    }
}
