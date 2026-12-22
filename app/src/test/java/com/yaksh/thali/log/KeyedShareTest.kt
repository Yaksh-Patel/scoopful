package com.yaksh.thali.log

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** MealLog's shared queries: one query per key, and never a result older than a write already done. */
class KeyedShareTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val version = MutableStateFlow(0L)

    @After fun stop() = scope.cancel()

    private suspend fun until(what: () -> Boolean) {
        while (!what()) delay(5)
    }

    @Test
    fun `first after a write always sees that write, even with a query in flight`() = runBlocking<Unit> {
        val data = AtomicReference("v0")
        val share = KeyedShare<String, String>(scope, version) { Thread.sleep(2); data.get() }
        val watcher = scope.launch { share["day"].collect { } }   // keeps the share and its replay alive
        withTimeout(20_000) {
            for (i in 1..150) {
                data.set("v$i")       // the "save"
                version.value = version.value + 1   // then the bump, as MealLog does
                assertEquals("v$i", share["day"].first())
            }
        }
        watcher.cancel()
    }

    @Test
    fun `many collectors of one key share one query per version`() = runBlocking<Unit> {
        val loads = AtomicInteger()
        val share = KeyedShare<String, Int>(scope, version) { loads.incrementAndGet() }
        val got = AtomicInteger()
        withTimeout(10_000) {
            val all = (1..10).map { async(Dispatchers.Default) { share["day"].onEach { got.incrementAndGet() }.take(2).toList() } }
            until { got.get() == 10 }
            assertEquals(1, loads.get())
            version.value = 1
            all.awaitAll()
            assertEquals(2, loads.get())
        }
    }

    @Test
    fun `keys are separate queries`() = runBlocking<Unit> {
        val share = KeyedShare<String, String>(scope, version) { "rows of $it" }
        assertEquals("rows of a", share["a"].first())
        assertEquals("rows of b", share["b"].first())
    }

    @Test
    fun `a key watched again soon reuses its query`() = runBlocking<Unit> {
        val loads = AtomicInteger()
        val share = KeyedShare<String, Int>(scope, version, stopMillis = 5_000) { loads.incrementAndGet() }
        share["day"].first()
        share["day"].first()
        assertEquals(1, loads.get())
    }

    @Test
    fun `a key nobody watches stops, is dropped, and starts fresh`() = runBlocking<Unit> {
        val loads = AtomicInteger()
        val share = KeyedShare<String, Int>(scope, version, stopMillis = 20) { loads.incrementAndGet() }
        share["day"].first()
        withTimeout(5_000) { until { share.activeKeys == 0 } }
        assertEquals(2, share["day"].first())
    }

    @Test
    fun `a failed query reaches the collector, and the next write retries`() = runBlocking<Unit> {
        val failing = AtomicReference(true)
        val share = KeyedShare<String, String>(scope, version) { check(!failing.get()) { "disk" }; "ok" }
        assertThrows(IllegalStateException::class.java) { runBlocking { share["day"].first() } }
        failing.set(false)
        version.value = 1
        assertEquals("ok", withTimeout(5_000) { share["day"].first() })
    }
}
