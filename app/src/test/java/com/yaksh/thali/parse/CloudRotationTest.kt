package com.yaksh.thali.parse

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class CloudRotationTest {

    private class Fake(override val provider: CloudProvider, var answer: () -> Result<List<ParsedItem>>) : CloudParser {
        override val model = provider.name.lowercase()
        override val variant = CloudVariants.DEFAULT
        var calls = 0
        override suspend fun parse(input: String): Result<List<ParsedItem>> { calls++; return answer() }
        override suspend fun check(candidate: String) = KeyCheck.Ok
    }

    private val ok = { Result.success(emptyList<ParsedItem>()) }
    private fun fail(e: Throwable) = { Result.failure<List<ParsedItem>>(e) }

    private var clock = 0L
    private val gemini = Fake(CloudProvider.GEMINI, ok)
    private val claude = Fake(CloudProvider.CLAUDE, ok)
    private val openAi = Fake(CloudProvider.OPENAI, ok)
    private var keys = CloudProvider.entries.toSet()
    private var off = emptySet<CloudProvider>()
    private var freeFirst = false
    private val answered = mutableListOf<CloudProvider>()
    private val rotation = CloudRotation(
        listOf(gemini, claude, openAi), hasKey = { it in keys }, now = { clock },
        enabled = { it !in off }, freeFirst = { freeFirst }, onAnswered = { answered += it },
    )

    private fun parse() = runBlocking { rotation.parse("2 roti") }

    @Test fun takesTurns() {
        val used = (1..6).map { parse(); rotation.lastUsed.value }
        assertEquals(
            listOf(CloudProvider.GEMINI, CloudProvider.CLAUDE, CloudProvider.OPENAI, CloudProvider.GEMINI, CloudProvider.CLAUDE, CloudProvider.OPENAI),
            used,
        )
    }

    @Test fun onlyProvidersWithKeys() {
        keys = setOf(CloudProvider.CLAUDE)
        repeat(3) { parse() }
        assertEquals(3, claude.calls)
        assertEquals(0, gemini.calls + openAi.calls)
        keys = emptySet()
        assertFalse(rotation.ready())
        assertTrue(parse().exceptionOrNull() is ParseException.Unavailable)
    }

    @Test fun aLimitedProviderPassesTheMealOnAndRests() {
        gemini.answer = fail(ParseException.Busy(30_000, IOException()))
        assertTrue(parse().isSuccess)  // Gemini's turn, Claude answers it
        assertEquals(CloudProvider.CLAUDE, rotation.lastUsed.value)
        assertEquals("busy", rotation.rests.value.getValue(CloudProvider.GEMINI).why)
        // While it rests, Gemini isn't asked even on its turn.
        repeat(4) { parse() }
        assertEquals(1, gemini.calls)
        // After the rest, it's back.
        gemini.answer = ok
        clock = 31_000
        repeat(3) { parse() }
        assertEquals(2, gemini.calls)
    }

    @Test fun everyoneFailingFallsThroughWithTheLastError() {
        gemini.answer = fail(ParseException.QuotaExhausted(IOException()))
        claude.answer = fail(ParseException.BadKey("refused"))
        openAi.answer = fail(ParseException.TimedOut(10_000))
        assertTrue(parse().exceptionOrNull() is ParseException.TimedOut)
        assertFalse(rotation.ready())
        assertEquals(setOf("limit reached", "key refused", "slow to answer"), rotation.rests.value.values.map { it.why }.toSet())
        rotation.reset(CloudProvider.CLAUDE)  // a new key saved
        assertTrue(rotation.ready())
    }

    @Test fun offlineAndTooLongStopAtOnce() {
        gemini.answer = fail(ParseException.Offline(IOException()))
        assertTrue(parse().exceptionOrNull() is ParseException.Offline)
        assertEquals(0, claude.calls)
        assertTrue(rotation.rests.value.isEmpty())  // the phone's network, not Gemini's fault

        claude.answer = fail(ParseException.TooLong(900))
        assertTrue(parse().exceptionOrNull() is ParseException.TooLong)  // Claude's turn
        assertEquals(0, openAi.calls)
    }

    @Test fun badOutputMovesOnWithoutResting() {
        gemini.answer = fail(ParseException.BadOutput("x"))
        assertTrue(parse().isSuccess)
        assertTrue(CloudProvider.GEMINI !in rotation.rests.value)
    }

    @Test fun stopsTryingAfterTheBudget() {
        gemini.answer = { clock += 15_000; Result.failure(ParseException.Failed(IOException())) }
        assertTrue(parse().exceptionOrNull() is ParseException.Failed)
        assertEquals(0, claude.calls)  // 15 s spent: Nano's turn
    }

    @Test fun aSwitchedOffModelIsNeverAskedAndKeepsItsKey() {
        off = setOf(CloudProvider.CLAUDE)
        repeat(6) { parse() }
        assertEquals(0, claude.calls)
        assertEquals(6, gemini.calls + openAi.calls)
        off = emptySet()
        repeat(3) { parse() }
        assertEquals(1, claude.calls)
        off = CloudProvider.entries.toSet()
        assertFalse(rotation.ready())
    }

    @Test fun freeFirstAsksPaidOnlyWhenFreeOnesCant() {
        freeFirst = true
        repeat(4) { parse() }
        assertEquals(4, gemini.calls)  // Gemini is the only free one: every meal, whatever the turn
        assertEquals(0, claude.calls + openAi.calls)
        gemini.answer = fail(ParseException.QuotaExhausted(IOException()))
        repeat(2) { parse() }
        assertEquals(listOf(CloudProvider.CLAUDE, CloudProvider.OPENAI), answered.takeLast(2))  // paid ones take turns
        assertEquals(5, gemini.calls)  // asked once, then rested
    }

    @Test fun answersAreCounted() {
        repeat(3) { parse() }
        assertEquals(listOf(CloudProvider.GEMINI, CloudProvider.CLAUDE, CloudProvider.OPENAI), answered)
    }
}
