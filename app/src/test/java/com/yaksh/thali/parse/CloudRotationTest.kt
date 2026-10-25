package com.yaksh.thali.parse

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class CloudRotationTest {

    private class Fake(override val slot: CloudModel, var answer: () -> Result<List<ParsedItem>>) : CloudParser {
        override val model = slot.id
        override val variant = CloudVariants.DEFAULT
        var calls = 0
        override suspend fun parse(input: String): Result<List<ParsedItem>> { calls++; return answer() }
        override suspend fun check(candidate: String) = KeyCheck.Ok
    }

    private val ok = { Result.success(emptyList<ParsedItem>()) }
    private fun fail(e: Throwable) = { Result.failure<List<ParsedItem>>(e) }

    private var clock = 0L
    private val gemini = Fake(CloudModel.GEMINI, ok)
    private val claude = Fake(CloudModel.CLAUDE, ok)
    private val openAi = Fake(CloudModel.OPENAI, ok)
    private var keys = CloudProvider.entries.toSet()
    private var off = emptySet<CloudModel>()
    private val answered = mutableListOf<CloudModel>()
    private val rotation = CloudRotation(
        listOf(gemini, claude, openAi), hasKey = { it in keys }, now = { clock },
        enabled = { it !in off }, onAnswered = { answered += it },
    )

    private fun parse() = runBlocking { rotation.parse("2 roti") }

    @Test fun paidOnesTakeTurnsWhenNoFreeOneIsOn() {
        off = setOf(CloudModel.GEMINI)
        val used = (1..4).map { parse(); rotation.lastUsed.value }
        assertEquals(listOf(CloudModel.CLAUDE, CloudModel.OPENAI, CloudModel.CLAUDE, CloudModel.OPENAI), used)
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
        assertEquals(CloudModel.CLAUDE, rotation.lastUsed.value)
        assertEquals("busy", rotation.rests.value.getValue(CloudModel.GEMINI).why)
        // While it rests, Gemini isn't asked even on its turn.
        repeat(4) { parse() }
        assertEquals(1, gemini.calls)
        // After the rest, it's back, and first again: it's free.
        gemini.answer = ok
        clock = 31_000
        repeat(3) { parse() }
        assertEquals(4, gemini.calls)
        assertEquals(1 + 4, claude.calls + openAi.calls)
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

        gemini.answer = fail(ParseException.TooLong(900))
        assertTrue(parse().exceptionOrNull() is ParseException.TooLong)
        assertEquals(0, claude.calls + openAi.calls)
    }

    @Test fun badOutputMovesOnWithoutResting() {
        gemini.answer = fail(ParseException.BadOutput("x"))
        assertTrue(parse().isSuccess)
        assertTrue(CloudModel.GEMINI !in rotation.rests.value)
    }

    @Test fun stopsTryingAfterTheBudget() {
        gemini.answer = { clock += 15_000; Result.failure(ParseException.Failed(IOException())) }
        assertTrue(parse().exceptionOrNull() is ParseException.Failed)
        assertEquals(0, claude.calls)  // 15 s spent: Nano's turn
    }

    @Test fun aSwitchedOffModelIsNeverAskedAndKeepsItsKey() {
        off = setOf(CloudModel.GEMINI, CloudModel.CLAUDE)
        repeat(6) { parse() }
        assertEquals(0, claude.calls + gemini.calls)
        assertEquals(6, openAi.calls)
        off = setOf(CloudModel.GEMINI)
        repeat(4) { parse() }
        assertEquals(2, claude.calls)
        off = CloudModel.entries.toSet()
        assertFalse(rotation.ready())
    }

    @Test fun paidOnesAreAskedOnlyWhenNoFreeOneCan() {
        repeat(4) { parse() }
        assertEquals(4, gemini.calls)  // Gemini is the only free one: every meal, whatever the turn
        assertEquals(0, claude.calls + openAi.calls)
        gemini.answer = fail(ParseException.QuotaExhausted(IOException()))
        repeat(2) { parse() }
        assertEquals(listOf(CloudModel.CLAUDE, CloudModel.OPENAI), answered.takeLast(2))  // paid ones take turns
        assertEquals(5, gemini.calls)  // asked once, then rested
    }

    @Test fun answersAreCounted() {
        repeat(2) { parse() }
        off = setOf(CloudModel.GEMINI)
        parse()
        assertEquals(listOf(CloudModel.GEMINI, CloudModel.GEMINI, CloudModel.CLAUDE), answered)
    }

    @Test fun freeOnesKeepEqualTurnsWithPaidOnesOn() {
        val free = listOf(CloudModel.GEMINI, CloudModel.GROQ).associateWith { Fake(it, ok) }
        val paid = listOf(CloudModel.CLAUDE, CloudModel.OPENAI).associateWith { Fake(it, ok) }
        val r = CloudRotation((free + paid).values.toList(), hasKey = { true }, now = { clock })
        repeat(8) { runBlocking { r.parse("2 roti") } }
        assertEquals(listOf(4, 4), free.values.map { it.calls })
        assertEquals(listOf(0, 0), paid.values.map { it.calls })
        // Both free ones at their limit: the paid ones share the meals evenly.
        free.values.forEach { it.answer = fail(ParseException.QuotaExhausted(IOException())) }
        repeat(4) { runBlocking { r.parse("2 roti") } }
        assertEquals(listOf(2, 2), paid.values.map { it.calls })
    }

    /** Three Gemini seats on one key, plus Groq: the setup the app ships. */
    private val seats = listOf(CloudModel.GEMINI, CloudModel.GROQ, CloudModel.GEMINI_35_LITE, CloudModel.GEMINI_31_LITE).associateWith { Fake(it, ok) }
    private var seatsOff = emptySet<CloudModel>()
    private val seatRotation = CloudRotation(seats.values.toList(), hasKey = { it in keys }, enabled = { it !in seatsOff }, now = { clock })

    @Test fun eachGeminiModelIsItsOwnSeatOnOneKey() {
        repeat(8) { runBlocking { seatRotation.parse("2 roti") } }
        assertEquals(List(4) { 2 }, seats.values.map { it.calls })  // equal turns
        // One switched off: the others share its turns evenly, none gets a double share.
        seatsOff = setOf(CloudModel.GEMINI_35_LITE)
        repeat(6) { runBlocking { seatRotation.parse("2 roti") } }
        assertEquals(listOf(4, 4, 2, 4), seats.values.map { it.calls })
        // No Gemini key: only Groq.
        keys = setOf(CloudProvider.GROQ)
        repeat(2) { runBlocking { seatRotation.parse("2 roti") } }
        assertEquals(6, seats.getValue(CloudModel.GROQ).calls)
    }

    @Test fun oneGeminiModelAtItsLimitLeavesTheOthersOn() {
        seats.getValue(CloudModel.GEMINI).answer = fail(ParseException.QuotaExhausted(IOException()))
        runBlocking { seatRotation.parse("2 roti") }
        assertEquals(setOf(CloudModel.GEMINI), seatRotation.rests.value.keys)
        assertEquals(CloudModel.GROQ, seatRotation.lastUsed.value)
    }

    @Test fun aRefusedKeyRestsEveryModelOnIt() {
        seats.getValue(CloudModel.GEMINI).answer = fail(ParseException.BadKey("refused"))
        seatsOff = setOf(CloudModel.GROQ)  // so the next seats in line are Gemini's
        assertTrue(runBlocking { seatRotation.parse("2 roti") }.exceptionOrNull() is ParseException.BadKey)
        assertEquals(CloudProvider.GEMINI.models.toSet(), seatRotation.rests.value.keys)
        // The other Gemini seats weren't tried with the same refused key.
        assertEquals(0, seats.getValue(CloudModel.GEMINI_35_LITE).calls + seats.getValue(CloudModel.GEMINI_31_LITE).calls)
        seatRotation.reset(CloudProvider.GEMINI)  // a new key saved
        assertTrue(seatRotation.rests.value.isEmpty())
    }
}
