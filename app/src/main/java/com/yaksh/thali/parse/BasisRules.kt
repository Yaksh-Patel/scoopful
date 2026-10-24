package com.yaksh.thali.parse

/**
 * Whether the user stated each portion, read from their words in code.
 *
 * Asked of the model as a schema field, the answer was a constant ("stated" for 350 of 352
 * items): no better than always guessing. These rules attach each amount to the food it sits
 * next to, and reached 98.3% on the golden set (in-sample) and 26/26 on unseen phrasings
 * (out-of-sample) when prototyped on 2026-10-15. Rules follow evals/CONVENTIONS.md.
 */
object BasisRules {

    private val NUM_WORDS = (
        "one two three four five six seven eight nine ten eleven twelve dozen couple pair half " +
            "quarter a an single double ek do teen char chaar paanch panch chhe saat aath nau das " +
            "aadha aadhi adha dedh dhai dhaai paune sawa"
        ).split(" ").toSet()
    private val UNITS = (
        "piece pieces pc pcs katori katoris bowl bowls plate plates glass glasses gilas gilaas cup " +
            "cups kap slice slices tbsp tablespoon tablespoons tsp teaspoon teaspoons spoon chammach " +
            "chamach gram grams gm g kg ml litre liter l packet packets can bar handful mutthi kulhad"
        ).split(" ").toSet()
    private val VAGUE = Regex("""\b(some|few|handful|thoda|thodi|kuch)\b""")
    private val RANGE = Regex(
        """\b(ek|do|teen|char|chaar|paanch|one|two|three|four|five|\d+)\s*-\s*""" +
            """(do|teen|char|chaar|paanch|chhe|two|three|four|five|six|\d+)\b"""
    )
    private val NUMBER = Regex("""\d+(?:[./]\d+)?""")
    private val GLUED = Regex("""\d+(\.\d+)?(g|gm|gms|kg|ml|l)""")
    private val COUNT_WORDS = Regex("""\b(twice|thrice)\b""")
    private val TOKEN = Regex("""[a-z0-9./%-]+""")
    private val SPLIT = Regex("""\s*(?:,|;|:|\+|&|\.\s|\n|\baur\b|\band\b|\bwith\b|\bke saath\b|\bthen\b)\s*""")
    private val WITH = Regex("""\bwith\s+([a-z ]+?)\s*(?=,|;|\.|\baur\b|\band\b|$)""")
    private val OMELETTE_EGGS = Regex("""\b\d+\s*(ande|anda|eggs?)\b|\b(do|teen|char|two|three)\s+(ande|eggs)\b""")

    /** Spread or poured onto something: no natural portion, so the app asks. */
    private val ADDITIVES = listOf("milk", "butter", "peanut butter", "ghee", "honey", "jam", "cream", "malai", "sugar")
    private val BREADS = setOf("roti", "puri", "paratha", "chapati", "naan", "phulka")
    private val DRINKS = listOf("shake", "lassi", "juice", "coffee", "chai", "tea", "milk", "smoothie")

    /** The model may translate the user's word; these let a name find its mention in the text. */
    private val ALIASES = mapOf(
        "roti" to "chapati chapatti phulka fulka", "rice" to "chawal", "curd" to "dahi yogurt",
        "milk" to "doodh dudh", "egg" to "anda ande eggs", "boiled egg" to "anda ande eggs",
        "banana" to "kela kele", "apple" to "seb", "mango" to "aam", "almonds" to "badam",
        "cashews" to "kaju", "chai" to "tea", "tea" to "chai", "sabzi" to "sabji",
        "watermelon" to "tarbooz", "honey" to "shahad", "coconut water" to "nariyal",
        "bread" to "double", "samosa" to "samose", "paratha" to "parathe", "omelette" to "omlet omelet",
        "pickle" to "achar", "green chutney" to "hari", "grapes" to "angoor",
        "chaas" to "buttermilk chhaas", "buttermilk" to "chaas chhaas",
    )

    fun derive(text: String, items: List<String>): List<PortionBasis> {
        val low = text.lowercase()
        val chunks = text.split(SPLIT).filter { it.isNotBlank() }
        val withs = WITH.findAll(low).map { it.groupValues[1] }.toList()
        return items.mapIndexed { i, item ->
            if (withs.any { pos(item, toks(it)) != null } && ADDITIVES.any { item.contains(it) }) {
                return@mapIndexed PortionBasis.VAGUE
            }
            val mentioned = chunks.indices.filter { pos(item, toks(chunks[it])) != null }
            if (mentioned.isEmpty()) {
                return@mapIndexed if (chunks.size == items.size) portion(chunks[i], item, items) ?: PortionBasis.ASSUMED
                else PortionBasis.ASSUMED
            }
            val k = mentioned.last()  // last mention wins: "3 roti, sorry 2 roti"
            portion(chunks[k], item, items) ?: run {
                val next = chunks.getOrNull(k + 1)
                when {
                    // "chicken biryani, one plate" / "aloo paratha, I ate 2"
                    next != null && items.none { pos(it, toks(next)) != null } &&
                        portion(next, "", emptyList()) == PortionBasis.STATED -> PortionBasis.STATED
                    // "roti sabzi": how many rotis?
                    item in BREADS && items.any { it != item && pos(it, toks(chunks[k])) != null } -> PortionBasis.VAGUE
                    else -> PortionBasis.ASSUMED
                }
            }
        }
    }

    /** True if the user named a unit in the same stretch of text as [item] ("ek katori dal"). */
    fun hasExplicitUnit(text: String, item: String): Boolean {
        val chunk = text.split(SPLIT).filter { it.isNotBlank() }.lastOrNull { pos(item, toks(it)) != null }
            ?: return false
        return toks(chunk).any { it in UNITS || GLUED.matches(it) }
    }

    /** stated / assumed / vague from one chunk of text, or null if it carries no amount at all. */
    private fun portion(chunk: String, item: String, items: List<String>): PortionBasis? {
        val c = chunk.lowercase()
        if (VAGUE.containsMatchIn(c)) return PortionBasis.VAGUE
        if (RANGE.containsMatchIn(c)) return PortionBasis.ASSUMED  // midpoint taken; user confirms
        if (COUNT_WORDS.containsMatchIn(c)) return PortionBasis.STATED
        val t = toks(c)
        if (item == "omelette") {  // an omelette's size is its eggs
            return if (OMELETTE_EGGS.containsMatchIn(c)) PortionBasis.STATED else PortionBasis.ASSUMED
        }
        val p = pos(item, t)
        val others = items.filter { it != item }.mapNotNull { pos(it, t) }
        if (p != null) {
            // amount words right before the item, not reaching back past another item
            val start = (others.filter { it < p }.maxOrNull() ?: -1) + 1
            val before = t.subList(start, p).filter(::isAmount)
            if (before.isNotEmpty()) {
                val countOnly = before.all { it == "a" || it == "an" } && t.drop(start).none { it in UNITS }
                // "a protein shake": a count but no size
                return if (countOnly && DRINKS.any { item.contains(it) }) PortionBasis.ASSUMED else PortionBasis.STATED
            }
        }
        val amounts = t.filter { isAmount(it) && it != "a" && it != "an" }
        return when {
            amounts.isEmpty() -> null
            others.isNotEmpty() -> PortionBasis.ASSUMED  // one amount for a combo: "rajma chawal ek plate"
            else -> PortionBasis.STATED                  // "samosaa 2", "lassi ek glass"
        }
    }

    private fun toks(s: String) = TOKEN.findAll(s.lowercase()).map { it.value }.toList()

    /** A number, number word or unit: "2", "aadha", "katori", "200g". [t] lowercase, one token. */
    internal fun isAmount(t: String) = NUMBER.matches(t) || t in NUM_WORDS || t in UNITS || GLUED.matches(t)

    private fun keys(item: String): Set<String> =
        (toks(item) + toks(ALIASES[item].orEmpty())).filter { it.length > 2 }.toSet()

    /** Index of the first token naming the item: exact, or a shared 4-letter stem (typos, plurals). */
    private fun pos(item: String, tokens: List<String>): Int? {
        val ks = keys(item)
        if (ks.isEmpty()) return null
        val i = tokens.indexOfFirst { t ->
            t in ks || ks.any { k -> k.length >= 4 && t.length >= 4 && t.take(4) == k.take(4) }
        }
        return i.takeIf { it >= 0 }
    }
}
