package com.yaksh.thali.parse

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shares meals out between every cloud model whose provider has a key (Yaksh, 2026-10-23: "rotate
 * so it never hits the limit"). The turn is a model's ([CloudModel]), not a provider's: one Gemini
 * key fills several seats, each with its own daily limit. Each meal goes to the next usable model,
 * free ones first: a paid one is asked only when no free one can answer (Yaksh, 2026-10-25: the
 * Models page is switches only, no "Free first / Take turns"). A model that fails moves the meal on,
 * and one that's rate-limited, out of credit or refusing its key
 * **rests** for a while so later meals don't wait on it. Only when every model fails or rests does
 * [FallbackMealParser] fall back to Nano.
 *
 * All providers share one prompt and [MealRules], so which one answered changes nothing on screen.
 */
class CloudRotation(
    private val parsers: List<CloudParser>,
    private val hasKey: (CloudProvider) -> Boolean,
    /** The user's "Use in rotation" switch (Settings → Models). Off: never asked, key kept. */
    private val enabled: (CloudModel) -> Boolean = { true },
    /** Called after each answer, for "meals read today". */
    private val onAnswered: (CloudModel) -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis,
    /** Stop trying more providers after this long: Nano's time comes on top. */
    private val budgetMs: Long = BUDGET_MS,
    /** Which provider answered or failed, for logcat. Never the text or a key. */
    private val report: (String) -> Unit = {},
) : MealParser {

    data class Rest(val untilMs: Long, val why: String)

    private val lock = Any()
    /** Whose turn it is among the free models, and among the paid ones. */
    private var freeTurn = 0
    private var paidTurn = 0
    private val _rests = MutableStateFlow<Map<CloudModel, Rest>>(emptyMap())
    /** Models sitting out, and until when. Settings shows it. */
    val rests: StateFlow<Map<CloudModel, Rest>> = _rests.asStateFlow()
    private val _lastUsed = MutableStateFlow<CloudModel?>(null)
    val lastUsed: StateFlow<CloudModel?> = _lastUsed.asStateFlow()

    /** Whether any model would be asked right now. */
    fun ready(): Boolean = parsers.any { usable(it.slot) }

    /** Clears a model's rest: it was just switched on or off. */
    fun reset(m: CloudModel) = synchronized(lock) { _rests.value = _rests.value - m }

    /** Clears the rests of every model of [p]: its key was just saved, tested or removed. */
    fun reset(p: CloudProvider) = synchronized(lock) { _rests.value = _rests.value - p.models.toSet() }

    /**
     * Usable models: the free ones starting with the one whose turn it is, then the paid ones the
     * same way. Each group has its own turn, counted over usable models only, so each gets an equal
     * share however many are off. The free turn advances every meal; the paid turn only when a
     * meal gets as far as a paid model ([parse]).
     */
    internal fun order(): List<CloudParser> = synchronized(lock) {
        val (free, paid) = parsers.filter { usable(it.slot) }.partition { it.slot.free }
        free.turned(freeTurn++) + paid.turned(paidTurn)
    }

    private fun <T> List<T>.turned(n: Int): List<T> = if (isEmpty()) this else (n % size).let { drop(it) + take(it) }

    override suspend fun parse(input: String): Result<List<ParsedItem>> {
        val start = now()
        var last: Throwable? = null
        var paidAsked = false
        for (p in order()) {
            if (last != null && now() - start > budgetMs) break
            if (!usable(p.slot)) continue  // its key was refused a moment ago, on another of its models
            if (!p.slot.free && !paidAsked) { paidAsked = true; synchronized(lock) { paidTurn++ } }
            val r = p.parse(input)
            val e = r.exceptionOrNull()
            if (e == null) {
                _lastUsed.value = p.slot
                onAnswered(p.slot)
                report("${p.slot} answered")
                return r
            }
            if (e is CancellationException) throw e
            // Too long is the input's fault: every provider would refuse it.
            if (e is ParseException.TooLong) return r
            report("${p.slot} failed: ${e::class.simpleName}")
            // A refused key is the provider's: every model on it would refuse too.
            val resting = if (e is ParseException.BadKey) p.provider.models else listOf(p.slot)
            restFor(e)?.let { (ms, why) -> synchronized(lock) { _rests.value = _rests.value + resting.map { it to Rest(now() + ms, why) } } }
            last = e
            if (e is ParseException.Offline) break  // the phone's network, not the provider's
        }
        return Result.failure(last ?: ParseException.Unavailable(IllegalStateException("no cloud provider ready")))
    }

    private fun usable(m: CloudModel): Boolean {
        if (!hasKey(m.provider) || !enabled(m)) return false
        val rest = _rests.value[m] ?: return true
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
