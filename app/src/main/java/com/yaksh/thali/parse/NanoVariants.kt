package com.yaksh.thali.parse

import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.PromptPrefix
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.google.mlkit.genai.prompt.generateTypedContentRequest
import com.google.mlkit.genai.prompt.generationConfig
import com.google.mlkit.genai.prompt.modelConfig
import kotlin.reflect.KClass

/**
 * One way of asking Nano to parse a meal: model setting, schema, and prompt layout. Chunk 7
 * compares these on device (Thali Eval → latency bench, dev/full runs); the winner becomes
 * [NanoVariants.DEFAULT] and the losers get deleted.
 */
class NanoVariant internal constructor(
    /** Recorded as `prompt_version` in eval runs. Never reuse an id for a different variant. */
    val id: String,
    val summary: String,
    /** `ModelPreference.FULL` is the default; FAST has no structured output. Null = SDK default. */
    private val preference: Int?,
    /** Item fields this variant reports, so the scorer doesn't mark it wrong for the rest. */
    val fields: List<String>,
    private val call: suspend (GenerativeModel, String) -> List<ParsedItem>,
) {
    fun client(): GenerativeModel {
        val pref = preference ?: return Generation.getClient()
        return Generation.getClient(generationConfig { modelConfig = modelConfig { preference = pref } })
    }

    /** Throws ML Kit's GenAiException or [ParseException.BadOutput]; the parser classifies them. */
    internal suspend fun parse(model: GenerativeModel, text: String): List<ParsedItem> = call(model, text)

    override fun toString() = id
}

object NanoVariants {

    private val BASE = listOf("name", "quantity", "unit")
    private val WITH_BASIS = BASE + "basis"
    private val WITH_BASIS_SUGAR = WITH_BASIS + "sugar"

    val P0 = NanoVariant("p0-spike", "Spike schema + prompt (latency reference, was 4.0 s)", null, BASE) { m, t ->
        m.ask(NanoMealP0::class, P0_INSTRUCTIONS, t, prefix = false, label = "Meal")
            .items.map { repairedItem(it.name, it.quantity, it.unit, "stated", null) }
    }

    val P1 = NanoVariant("p1-schema", "Rich field descriptions, model reports sugar (was 10.4 s)", null, WITH_BASIS_SUGAR) { m, t ->
        m.ask(NanoMeal::class, P1_INSTRUCTIONS, t, prefix = false).items.map { it.toDomain() }
    }




    val P2_LEAN = NanoVariant("p2-lean", "Terse schema, guidance in promptPrefix, sugar from code", null, WITH_BASIS_SUGAR) { m, t ->
        val items = m.ask(NanoMealLean::class, LEAN_INSTRUCTIONS, t, prefix = true)
            .items.map { repairedItem(it.name, it.quantity, it.unit, it.basis, null) }
        SugarRules.apply(t, items)
    }

    val P3_RULES = NanoVariant(
        "p3-rules",
        "p1 unit/name descriptions + isFoodLog; basis, sugar, junk from code",
        null,
        WITH_BASIS_SUGAR,
    ) { m, t ->
        if (JunkRules.isQuestion(t)) return@NanoVariant emptyList()  // no model call, no quota
        val meal = m.ask(NanoMealP3::class, P1_INSTRUCTIONS, t, prefix = false)
        if (!meal.isFoodLog) return@NanoVariant emptyList()
        val bases = BasisRules.derive(t, meal.items.map { it.name.trim().lowercase() })
        val items = meal.items.mapIndexed { i, it ->
            repairedItem(it.name, it.quantity, it.unit, bases[i].name.lowercase(), null)
        }
        SugarRules.apply(t, JunkRules.dropNonFood(items))
    }

    val P4_RULES = NanoVariant(
        "p4-rules",
        "p3 + Hindi numbers to digits, default-unit table, litre/kg, omelette eggs, corrections",
        null,
        WITH_BASIS_SUGAR,
    ) { m, raw ->
        if (JunkRules.isQuestion(raw)) return@NanoVariant emptyList()  // no model call, no quota
        val t = TextRules.normalizeNumbers(raw)
        val meal = m.ask(NanoMealP3::class, P1_INSTRUCTIONS, t, prefix = false)
        if (!meal.isFoodLog) return@NanoVariant emptyList()
        val names = meal.items.map { it.name.trim().lowercase() }
        val bases = BasisRules.derive(t, names)
        var items = meal.items.mapIndexed { i, it ->
            val unit = if (BasisRules.hasExplicitUnit(t, names[i])) it.unit
            else DefaultUnits.forFood(names[i]) ?: it.unit  // a convention, not a judgement
            repairedItem(it.name, it.quantity, unit, bases[i].name.lowercase(), null)
        }
        items = TextRules.fixMeasures(t, items)
        items = TextRules.fixOmelette(t, items)
        items = TextRules.applyCorrections(t, items)
        SugarRules.apply(t, JunkRules.dropNonFood(items))
    }

    val P5_SHORT = NanoVariant(
        "p5-short",
        "p4 rules + short field descriptions (code owns units/numbers) + Hindi integers, phrases",
        null,
        WITH_BASIS_SUGAR,
    ) { m, raw ->
        if (JunkRules.isQuestion(raw)) return@NanoVariant emptyList()  // no model call, no quota
        val t = TextRules.normalizePhrases(TextRules.normalizeHindiIntegers(TextRules.normalizeNumbers(raw)))
        val meal = m.ask(NanoMealP5::class, P1_INSTRUCTIONS, t, prefix = false)
        if (!meal.isFoodLog) return@NanoVariant emptyList()
        val names = meal.items.map { it.name.trim().lowercase() }
        val bases = BasisRules.derive(t, names)
        var items = meal.items.mapIndexed { i, it ->
            val unit = if (BasisRules.hasExplicitUnit(t, names[i])) it.unit
            else DefaultUnits.forFood(names[i]) ?: it.unit
            repairedItem(it.name, it.quantity, unit, bases[i].name.lowercase(), null)
        }
        items = TextRules.fixMeasures(t, items)
        items = TextRules.fixOmelette(t, items)
        items = TextRules.applyCorrections(t, items)
        SugarRules.apply(t, JunkRules.dropNonFood(items))
    }

    val P6 = NanoVariant(
        "p6-final",
        "p5 + Hindi filler words stripped from names (doodh haldi wala -> doodh haldi)",
        null,
        WITH_BASIS_SUGAR,
    ) { m, raw ->
        if (JunkRules.isQuestion(raw)) return@NanoVariant emptyList()  // no model call, no quota
        val t = TextRules.normalizePhrases(TextRules.normalizeHindiIntegers(TextRules.normalizeNumbers(raw)))
        val meal = m.ask(NanoMealP5::class, P1_INSTRUCTIONS, t, prefix = false)
        if (!meal.isFoodLog) return@NanoVariant emptyList()
        val names = meal.items.map { TextRules.cleanName(it.name) }
        val bases = BasisRules.derive(t, names)
        var items = meal.items.mapIndexed { i, it ->
            val unit = if (BasisRules.hasExplicitUnit(t, names[i])) it.unit
            else DefaultUnits.forFood(names[i]) ?: it.unit
            repairedItem(names[i], it.quantity, unit, bases[i].name.lowercase(), null)
        }
        items = TextRules.fixMeasures(t, items)
        items = TextRules.fixOmelette(t, items)
        items = TextRules.applyCorrections(t, items)
        SugarRules.apply(t, JunkRules.dropNonFood(items))
    }

    /**
     * What the app uses. p6-final after chunk 7 (2026-10-15): dev 36/39 for its p5 base, with
     * basis, sugar and default units in code. See STATUS.md for the measurements.
     */
    val DEFAULT = P6


    val ALL = listOf(P0, P1, P2_LEAN, P3_RULES, P4_RULES, P5_SHORT, P6)

    // Retired after the 2026-10-15 latency bench (see STATUS.md):
    //   p1-fast   ModelPreference.FAST — "Structured output feature is not available" (-104).
    //   p1-full   ModelPreference.FULL — identical to the SDK default.
    //   p1-prefix promptPrefix caching — no measurable gain (5.6 s vs 5.7 s).

    fun byId(id: String) = ALL.firstOrNull { it.id == id }

    private suspend fun <T : Any> GenerativeModel.ask(
        schema: KClass<T>,
        instructions: String,
        text: String,
        prefix: Boolean,
        label: String = "Text",
    ): T {
        // Parsing is extraction, not creative writing: keep it near-deterministic.
        val request = generateTypedContentRequest(
            if (prefix) {
                // A fixed prefix is what AICore can cache between calls; only the meal varies.
                generateContentRequest(TextPart("$label: $text")) {
                    promptPrefix = PromptPrefix(instructions)
                    temperature = 0.1f
                    candidateCount = 1
                }
            } else {
                generateContentRequest(TextPart("$instructions\n\n$label: $text")) {
                    temperature = 0.1f
                    candidateCount = 1
                }
            },
            schema,
        )
        // Structured-output compliance isn't guaranteed: a null object is a normal outcome.
        val candidate = generateContent(request).candidates.firstOrNull()
            ?: throw ParseException.BadOutput("no candidates")
        return candidate.response
            ?: throw ParseException.BadOutput("no parsed object (finishReason=${candidate.finishReason})")
    }

    private val P0_INSTRUCTIONS = """
        Extract every food item from this Indian meal description.
        Report how much of each item was eaten.
        Hindi and Hinglish quantity words may appear: aadha means 0.5, dedh means 1.5, paune means 0.75.
        Do not invent items that were not mentioned. Do not report calories or nutrition.
    """.trimIndent()

    private val P1_INSTRUCTIONS = """
        Extract every food and drink this person ate, with how much of each.
        The text may be English, Hindi or Hinglish written in English letters.
        Only include what was actually eaten: drop items they say they didn't eat, and when they
        correct themselves keep only the corrected version.
        If the text doesn't describe food eaten, return no items.
        Never report calories or nutrition.
    """.trimIndent()

    /** Everything p1 put in field descriptions, moved into the (cacheable) prefix. */
    private val LEAN_INSTRUCTIONS = """
        Extract every food and drink this person ate, with how much of each. The text may be
        English, Hindi or Hinglish in English letters. If it doesn't describe food eaten
        (greetings, questions, plans, water, medicine, skipped meals), return no items.
        Drop items they say they didn't eat; when they correct themselves keep only the correction.

        name: the dish as people write it in English letters, lowercase, singular, no amounts.
        Keep named dishes whole (chole bhature, pav bhaji, masala dosa, curd rice, haldi doodh).
        Split dishes eaten together (dal chawal is dal and rice).

        quantity: 1 if no amount is given. aadha 0.5, paune 0.75, sawa 1.25, dedh 1.5, dhai 2.5.
        A range like teen-chaar is its middle, 3.5. Grams and millilitres as stated.

        unit: an explicit unit always wins. Otherwise piece for roti, paratha, puri, idli, dosa,
        eggs, samosa, sweets, whole fruit, biscuits; katori for dal, sabzi, curries, rajma, chole,
        sambar, raita, curd, kheer; plate for rice, biryani, pulao, khichdi, poha, upma, pav bhaji,
        chole bhature; bowl for soup, salad, maggi, oats; glass for milk, lassi, juice, shakes;
        cup for chai and coffee; slice for bread and pizza; tablespoon for ghee, butter, honey;
        teaspoon for sugar and pickle; egg for an omelette, counting its eggs (2 if not said);
        handful; packet. chammach means tablespoon.

        basis: stated if they gave the amount (2 roti, a bowl of dal, ek glass); assumed if they
        gave none (dal, chai); vague if it was imprecise (some, few, a handful, with milk).
    """.trimIndent()
}
