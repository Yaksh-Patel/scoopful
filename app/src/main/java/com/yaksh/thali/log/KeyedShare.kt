package com.yaksh.thali.log

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * One query per key, shared by everyone watching that key, run again whenever [version] moves.
 *
 * Today's screen watches the same day from several places (pages, tags, the meal copy); before this
 * each ran its own query on every save. Queries run in [scope] (MealLog's, on its io dispatcher), one
 * at a time per key, and a burst of writes collapses into one re-read: [version] is a StateFlow, so a
 * query that's still running only sees the latest value once it's done.
 *
 * **Never stale:** each result carries the [version] read before its query started, and a collector
 * only takes results at least as new as [version] was when it started collecting. So a save that
 * finished before a `first()` is always in what that `first()` returns (the widget redraws so).
 *
 * A key nobody watches keeps its query for [stopMillis] (a quick swipe back reuses it), then stops
 * and is dropped, so the map only ever holds keys being watched.
 */
internal class KeyedShare<K : Any, V>(
    private val scope: CoroutineScope,
    private val version: StateFlow<Long>,
    private val stopMillis: Long = 5_000,
    private val load: (K) -> V,
) {
    /** A result and the version read before its query ran. Identity equality, so every result is new. */
    private class Stamped<V>(val version: Long, val result: Result<V>)

    private inner class Share(val key: K) {
        val latest = MutableStateFlow<Stamped<V>?>(null)
        var users = 0
        var job: Job? = null
        var stopper: Job? = null
    }

    private val shares = HashMap<K, Share>()

    /** Keys with a live or cooling-down query. For tests. */
    val activeKeys: Int get() = synchronized(shares) { shares.size }

    operator fun get(key: K): Flow<V> = flow {
        val min = version.value
        val share = acquire(key)
        try {
            emitAll(share.latest.filterNotNull().filter { it.version >= min }.map { it.result.getOrThrow() })
        } finally {
            release(share)
        }
    }

    private fun acquire(key: K): Share = synchronized(shares) {
        val share = shares.getOrPut(key) { Share(key) }
        share.users++
        share.stopper?.cancel()
        share.stopper = null
        if (share.job == null) {
            share.job = scope.launch {
                version.collect {
                    val stamp = version.value
                    share.latest.value = Stamped(stamp, runCatching { load(key) })
                }
            }
        }
        share
    }

    private fun release(share: Share) {
        synchronized(shares) {
            share.users--
            if (share.users > 0) return
            share.stopper = scope.launch {
                delay(stopMillis)
                synchronized(shares) {
                    if (share.users == 0) {
                        share.job?.cancel()
                        share.job = null
                        if (shares[share.key] === share) shares.remove(share.key)
                    }
                }
            }
        }
    }
}
