package com.yaksh.thali.parse

/**
 * Deterministic clean-up around the model call. Each rule fixes a failure seen on device in the
 * p3 dev run (2026-10-15) where the answer is a fixed convention rather than a judgement.
 */
object TextRules {

    // --- before the model: Hindi fraction words -> digits ---------------------------------------

    private val NUMS = mapOf(
        "ek" to 1.0, "do" to 2.0, "teen" to 3.0, "char" to 4.0, "chaar" to 4.0, "paanch" to 5.0,
        "one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0, "five" to 5.0,
    )
    private val NUM = """(\d+(?:\.\d+)?|${NUMS.keys.joinToString("|")})"""
    private val PAUNE_N = Regex("""\bpaune\s+$NUM\b""")
    private val SAWA_N = Regex("""\bsawa\s+$NUM\b""")
    private val TEEN_CHAUTHAI = Regex("""\bteen chauthai\b""")
    private val DHAI = Regex("""\b(dhai|dhaai|adhai|dhaee)\b""")
    private val DEDH = Regex("""\bdedh\b""")
    private val AADHA = Regex("""\b(aadha|aadhi|adha|adhi)\b""")
    private val PAUNE = Regex("""\bpaune\b""")
    private val SAWA = Regex("""\bsawa\b""")

    /** "dhai roti" -> "2.5 roti", "paune do glass" -> "1.75 glass". The model misread both. */
    fun normalizeNumbers(text: String): String {
        var t = text
        t = PAUNE_N.replace(t) { fmt(value(it.groupValues[1]) - 0.25) }
        t = SAWA_N.replace(t) { fmt(value(it.groupValues[1]) + 0.25) }
        t = t.replace(TEEN_CHAUTHAI, "0.75")
        t = t.replace(DHAI, "2.5")
        t = t.replace(DEDH, "1.5")
        t = t.replace(AADHA, "0.5")
        t = t.replace(PAUNE, "0.75")
        t = t.replace(SAWA, "1.25")
        return t
    }

    private val HINDI_INTS = mapOf(
        "ek" to "1", "do" to "2", "teen" to "3", "char" to "4", "chaar" to "4", "paanch" to "5",
        "panch" to "5", "chhe" to "6", "che" to "6", "saat" to "7", "aath" to "8", "nau" to "9", "das" to "10",
    )
    // "do" is also English: leave "do you", "do not"… alone.
    private val HINDI_INT = Regex(
        """\b(${HINDI_INTS.keys.joinToString("|")})\b(?!\s+(you|u|i|we|they|not|it|this|that|he|she)\b)(?=[\s-]+\S)"""
    )

    /** "do kele khaye" -> "2 kele khaye". The model read "do" as 1 in the p4 dev run. p5 only. */
    fun normalizeHindiIntegers(text: String): String =
        HINDI_INT.replace(text) { HINDI_INTS.getValue(it.groupValues[1].lowercase()) }

    private val PHRASES = listOf(
        Regex("""\bdouble roti\b""") to "bread",  // Hinglish for sliced bread; the model returned "roti"
    )

    /** Fixed Hinglish phrases whose meaning isn't their words. p5 only. */
    fun normalizePhrases(text: String): String =
        PHRASES.fold(text) { t, (re, replacement) -> re.replace(t, replacement) }

    // --- when the model couldn't read it ------------------------------------------------------

    private val SEARCH_TOKEN = Regex("""[a-z0-9./]+""")

    /**
     * A sentence no model could read, as a food-list search: amounts and units dropped, so
     * "ek glass lassi" searches "lassi" (the whole sentence found nothing, chunk 14).
     * Falls back to the sentence when nothing else is left.
     */
    fun searchQuery(sentence: String): String {
        val words = SEARCH_TOKEN.findAll(normalizePhrases(sentence.lowercase())).map { it.value.trim('.', '/') }
        return words.filter { it.isNotEmpty() && it != "of" && !BasisRules.isAmount(it) }.joinToString(" ")
            .ifEmpty { sentence.trim() }
    }

    private fun value(s: String) = s.toDoubleOrNull() ?: NUMS.getValue(s)
    private fun fmt(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString()

    // --- after the model ------------------------------------------------------------------------

    private val FILLERS = Regex("""\b(wala|wali|wale|vala|vali|ka|ki|ke)\b""")
    private val SPACES = Regex("""\s+""")

    /**
     * Hindi possessive/qualifier words don't change the dish: "doodh haldi wala" is haldi doodh,
     * "aloo ka paratha" is aloo paratha, "ande ka" is ande. The model kept them in the p5 run.
     */
    fun cleanName(name: String): String =
        FILLERS.replace(name.lowercase(), " ").replace(SPACES, " ").trim().ifEmpty { name.trim().lowercase() }


    private val LITRES = Regex("""\b(\d+(?:\.\d+)?)\s*(l|litre|litres|liter|liters|ltr)\b""")
    private val KILOS = Regex("""\b(\d+(?:\.\d+)?)\s*(kg|kgs|kilo|kilos|kilogram|kilograms)\b""")
    private val HALF_KILO = Regex("""\b(half|0\.5|aadha)\s*(kg|kilo)\b""")
    private val EGG_COUNT = Regex("""\b(\d+|ek|do|teen|char|one|two|three|four)\s*(ande|anda|eggs?)\b""")
    private val CORRECTION = Regex("""\b(sorry|actually|i mean|matlab|galti|oops|correction|no wait)\b""")

    /** "1 litre buttermilk" came back as 1 millilitre. Litres and kilos are the user's words. */
    fun fixMeasures(text: String, items: List<ParsedItem>): List<ParsedItem> {
        val low = text.lowercase()
        val litres = LITRES.findAll(low).map { it.groupValues[1].toDouble() }.toSet()
        val kilos = KILOS.findAll(low).map { it.groupValues[1].toDouble() }.toSet() +
            (if (HALF_KILO.containsMatchIn(low)) setOf(0.5) else emptySet())
        return items.map {
            when {
                it.unit == "millilitre" && it.quantity in litres -> it.copy(quantity = it.quantity * 1000)
                it.unit == "gram" && it.quantity in kilos -> it.copy(quantity = it.quantity * 1000)
                else -> it
            }
        }
    }

    /**
     * An omelette's size is its eggs: "ek omelette 2 ande ka" -> 2 egg, otherwise 2 per omelette.
     * The model returned "1 piece" plus a separate "ande" item.
     */
    fun fixOmelette(text: String, items: List<ParsedItem>): List<ParsedItem> {
        val omelette = items.indexOfFirst { it.name.contains("omelet") || it.name.contains("omlet") }
        if (omelette < 0) return items
        val eggs = EGG_COUNT.find(text.lowercase())?.groupValues?.get(1)?.let { NUMS[it] ?: it.toDoubleOrNull() }
        val o = items[omelette]
        val fixed = o.copy(
            quantity = eggs ?: (2.0 * (if (o.unit == "egg") o.quantity / 2 else o.quantity)).coerceAtLeast(2.0),
            unit = "egg",
        )
        return items.mapIndexedNotNull { i, it ->
            when {
                i == omelette -> fixed
                // the eggs are the omelette, not a separate item
                eggs != null && (it.name in setOf("egg", "eggs", "ande", "anda", "boiled egg")) -> null
                else -> it
            }
        }
    }

    /** "3 roti, sorry 2 roti": after a correction, a repeated food keeps only its last version. */
    fun applyCorrections(text: String, items: List<ParsedItem>): List<ParsedItem> {
        if (!CORRECTION.containsMatchIn(text.lowercase())) return items
        val lastIndex = items.withIndex().associate { (i, it) -> it.name to i }
        return items.filterIndexed { i, it -> lastIndex[it.name] == i }
    }
}
