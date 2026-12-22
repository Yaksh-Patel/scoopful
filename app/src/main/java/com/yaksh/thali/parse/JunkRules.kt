package com.yaksh.thali.parse

/**
 * Text that isn't a food log, and items that aren't food — caught in code where that's
 * reliable. Every p0/p1/p2 variant logged food for 100% of non-food inputs ("hello" → chai).
 */
object JunkRules {

    // Unambiguous question openers only. "do" is Hindi for two ("do kele khaye" was dropped as a
    // question in the p3 dev run); is/are/can/does likewise risk real logs. "?" catches the rest.
    private val QUESTION_START = Regex(
        """^(what|how|why|when|where|which|should|kya|kitna|kitni|kitne|kaise|kab|kyun)\b"""
    )
    /** Medicine words anywhere in a name: "vitamin d tablet", "crocin tablet". */
    private val MEDICINE = Regex(
        """\b(tablet|tablets|capsule|capsules|medicine|medicines|dawai|dawa|vitamin|supplement|supplements|pill|pills|syrup)\b"""
    )

    /**
     * Plain water only when the WHOLE name is water. Matching "pani" anywhere dropped pani puri,
     * nariyal pani and nimbu pani (p3–p6, found by the fresh test set on 2026-10-15).
     */
    private val SPACES = Regex("""\s+""")

    private val WATER_ONLY = setOf("water", "pani", "paani", "plain", "drinking", "mineral", "bottle", "glass", "of", "a")

    /** Questions aren't logs: "how many calories in roti?" Skips the model call entirely. */
    fun isQuestion(text: String): Boolean {
        val t = text.trim().lowercase()
        return t.endsWith("?") || QUESTION_START.containsMatchIn(t)
    }

    /** Plain water and medicine are never logged (CONVENTIONS.md). Pani puri and nimbu pani are food. */
    fun dropNonFood(items: List<ParsedItem>): List<ParsedItem> = items.filter { item ->
        val words = item.name.lowercase().split(SPACES).filter { it.isNotBlank() }
        val plainWater = words.isNotEmpty() && words.all { it in WATER_ONLY } && words.any { it == "water" || it == "pani" || it == "paani" }
        !plainWater && !MEDICINE.containsMatchIn(item.name)
    }
}
