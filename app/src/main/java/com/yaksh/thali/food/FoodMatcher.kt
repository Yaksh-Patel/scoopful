package com.yaksh.thali.food

/** One food and every name it's known by (canonical name + synonyms), as the matcher sees it. */
data class FoodNames(val code: String, val name: String, val terms: List<String>)

data class Candidate(val code: String, val name: String)

sealed interface MatchResult {
    /** One food, safe to log without asking (the chip still lets the user change it). */
    data class Matched(val food: Candidate, val via: Via) : MatchResult

    /** Several plausible foods: the UI asks. Ranked; the first is the preselected suggestion. */
    data class Ambiguous(val candidates: List<Candidate>) : MatchResult

    /** Nothing usable. The UI offers search / manual entry. */
    data object NotFound : MatchResult
}

enum class Via { MEMORY, EXACT, TOKENS }

/** The user's past picks: "dal" → the dal they chose last time. Keys come from [FoodMatcher.memoryKey]. */
interface ChoiceMemory {
    fun recall(key: String): String?
    fun remember(key: String, code: String)
}

class InMemoryChoices : ChoiceMemory {
    private val map = HashMap<String, String>()
    override fun recall(key: String) = map[key]
    override fun remember(key: String, code: String) { map[key] = code }
}

/**
 * Parsed food name → a row in the food database. Pure Kotlin over an in-memory index (~2k names),
 * so it's JVM-testable and needs no SQL per lookup.
 *
 * The rule that shapes everything here: **never silently pick between different foods.** A
 * confident [MatchResult.Matched] only when one food's name accounts for every word the user said
 * exactly (no typo tolerance) and the food's own name adds nothing material ("paratha" →
 * *Plain paratha*, not *Aloo paratha*).
 * Anything weaker is [MatchResult.Ambiguous], so a wrong guess costs a tap rather than wrong
 * numbers on screen. Measured against `evals/match_key.tsv` by `FoodMatcherGoldenTest`.
 */
class FoodMatcher(foods: List<FoodNames>) {

    private class Term(val food: Int, val text: String, val tokens: List<String>)

    private val foods = foods.map { Candidate(it.code, it.name) }
    private val nameTokens: List<List<String>> = foods.map { tokens(it.name) }
    private val terms: List<Term> = foods.flatMapIndexed { i, f ->
        (f.terms + f.name).distinct().map { Term(i, it, tokens(it)) }.filter { it.tokens.isNotEmpty() }
    }
    private val byKey: Map<String, Set<Int>> = buildMap<String, MutableSet<Int>> {
        for (t in terms) {
            getOrPut(FoodDatabase.normalise(t.text)) { mutableSetOf() }.add(t.food)
            getOrPut(t.tokens.joinToString("")) { mutableSetOf() }.add(t.food)
        }
    }
    private val byCode: Map<String, Int> = this.foods.withIndex().associate { it.value.code to it.index }

    /** "Rasam powder", "Chicken stock": ingredients, not dishes. Ranked after dishes when asking. */
    private val component: List<Boolean> = foods.map {
        tokens(it.name.substringBefore('(')).lastOrNull() in COMPONENTS
    }

    fun match(name: String, memory: ChoiceMemory? = null): MatchResult {
        val q = tokens(name)
        if (q.isEmpty()) return MatchResult.NotFound

        memory?.recall(memoryKey(name))?.let { code ->
            byCode[code]?.let { return MatchResult.Matched(foods[it], Via.MEMORY) }
        }
        return usualFirst(q, matchName(name, q))
    }

    /**
     * A bare "chutney" still asks, but the chip shows the usual one meanwhile, not whichever
     * chutney sorted first (Plum chutney, from a photo of idli, 2026-10-26). Only reorders.
     */
    private fun usualFirst(q: List<String>, result: MatchResult): MatchResult {
        if (result !is MatchResult.Ambiguous) return result
        val usual = USUAL[q.joinToString(" ")]?.let(byCode::get)?.let(foods::get) ?: return result
        return MatchResult.Ambiguous((listOf(usual) + result.candidates).distinct().take(MAX_CANDIDATES))
    }

    private fun matchName(name: String, q: List<String>): MatchResult {
        val (result, full) = matchTokens(q, FoodDatabase.normalise(name))
        tempered(q, result)?.let { return it }
        if (result is MatchResult.Matched || q.size !in 2..3) return result
        // "corn flakes" vs INDB's "Cornflakes", "chow mein" vs "chowmein": retry run together.
        val (joined, joinedFull) = matchTokens(listOf(q.joinToString("")), null)
        return when {
            joined is MatchResult.Matched -> joined
            !full && joinedFull -> joined
            else -> result
        }
    }

    /**
     * "Dal tadka" is any dal with a tempering, not INDB's one dal named for its tadka (sabut moong):
     * when the dish without the tempering word asks, ask the same, the generic food first and the
     * tadka-named ones right after it. Foods whose name ends in the dish ("Mixed *dal*") go before
     * plates that only contain it ("Dal chawal"). A confident match stays ("sabut moong dal tadka").
     * Null when that doesn't apply.
     */
    private fun tempered(q: List<String>, result: MatchResult): MatchResult? {
        if (result is MatchResult.Matched) return null
        val plain = q.filter { it !in TEMPERINGS }
        if (plain.isEmpty() || plain.size == q.size) return null
        val generic = matchTokens(plain, null).first as? MatchResult.Ambiguous ?: return null
        val named = (result as? MatchResult.Ambiguous)?.candidates.orEmpty()
        val rest = (generic.candidates - named.toSet())
            .sortedByDescending { c -> nameTokens[byCode.getValue(c.code)].lastOrNull() == plain.last() }
        return MatchResult.Ambiguous((rest.take(1) + named + rest.drop(1)).distinct().take(MAX_CANDIDATES))
    }

    /**
     * Foods for the search box ("Not this dish?", a food we couldn't find). Ranked like
     * [MatchResult.Ambiguous], but the last word may be unfinished ("pan" finds paneer) and nothing
     * is ever confident: the user picks. Foods covering every word first; if none do, partial ones.
     */
    fun search(query: String, limit: Int = SEARCH_LIMIT): List<Candidate> {
        val q = tokens(query)
        if (q.isEmpty()) return emptyList()
        // The raw last word, before plural/spelling folding: "pane" must stay a prefix of "paneer".
        val typing = query.lowercase().split(NON_ALNUM).lastOrNull { it.isNotEmpty() }
        val best = HashMap<Int, Score>()
        for (t in terms) {
            val s = score(q, t.tokens, typing)?.copy(component = component[t.food], length = t.text.length) ?: continue
            val prev = best[t.food]
            if (prev == null || s > prev) best[t.food] = s
        }
        val full = best.filterValues { it.covered == q.size }
        val pool = full.ifEmpty { best.filterValues { it.covered * 2 >= q.size } }
        val ranked = pool.entries.sortedWith(compareByDescending<Map.Entry<Int, Score>> { it.value }.thenBy { it.key })
            .take(limit).map { foods[it.key] }
        val usual = USUAL[q.joinToString(" ")]?.let(byCode::get)?.let(foods::get) ?: return ranked
        return (listOf(usual) + ranked).distinct().take(limit)
    }

    /** The match, and whether some food covered every query word. */
    private fun matchTokens(q: List<String>, rawKey: String?): Pair<MatchResult, Boolean> {
        val exact = byKey[rawKey].orEmpty() + byKey[q.joinToString("")].orEmpty()
        if (exact.isNotEmpty()) return resolve(exact.toList(), q, Via.EXACT) to true

        // Token stage: score every name of every food against the query words.
        val best = HashMap<Int, Score>()
        for (t in terms) {
            val s = score(q, t.tokens)?.copy(component = component[t.food], length = t.text.length) ?: continue
            val prev = best[t.food]
            if (prev == null || s > prev) best[t.food] = s
        }
        val full = best.filterValues { it.covered == q.size }
        if (full.isNotEmpty()) {
            // Typo-tolerant words never make a match confident: "kheer" is one edit from "kheera"
            // (cucumber), "makhana" from "makhan" (butter). A typo costs one tap instead.
            val clean = full.filterValues { it.extras == 0 && it.exact == q.size }.keys.toList()
            if (clean.isNotEmpty()) return resolve(clean, q, Via.TOKENS) to true
            return ambiguous(full) to true
        }
        // Partial: some words matched. Never confident; worth offering when at least half did.
        val partial = best.filterValues { it.covered * 2 >= q.size }
        return (if (partial.isEmpty()) MatchResult.NotFound else ambiguous(partial)) to false
    }

    /** Several foods matched every word. One of them is safe only if its full name adds nothing. */
    private fun resolve(hits: List<Int>, q: List<String>, via: Via): MatchResult {
        if (hits.size == 1) return MatchResult.Matched(foods[hits[0]], via)
        val ranked = hits.sortedWith(compareBy({ nameExtras(it, q) }, { foods[it].name.length }))
        val bare = ranked.filter { nameExtras(it, q) == 0 }
        if (bare.size == 1) return MatchResult.Matched(foods[bare[0]], via)
        return MatchResult.Ambiguous(ranked.take(MAX_CANDIDATES).map { foods[it] })
    }

    private fun ambiguous(scores: Map<Int, Score>): MatchResult.Ambiguous =
        MatchResult.Ambiguous(
            scores.entries.sortedWith(compareByDescending<Map.Entry<Int, Score>> { it.value }.thenBy { it.key })
                .take(MAX_CANDIDATES).map { foods[it.key] }
        )

    /** Words in the food's full name that the query didn't mention ("Potato", "Aloo" for "paratha"). */
    private fun nameExtras(food: Int, q: List<String>) =
        nameTokens[food].count { n -> q.none { same(it, n) > 0 } }

    /**
     * Ranking for one (query, name) pair. Higher is better, in priority order: query words covered,
     * exact rather than fuzzy words, a dish rather than an ingredient ("Rasam" before "Rasam
     * powder"), fewest extra words in the name, the last query word covered (the head noun:
     * "chicken *biryani*"), then the shorter name.
     */
    private data class Score(
        val covered: Int, val head: Boolean, val exact: Int, val extras: Int,
        val component: Boolean = false, val length: Int = 0,
    ) : Comparable<Score> {
        override fun compareTo(other: Score) = compareValuesBy(
            this, other, { it.covered }, { it.exact }, { !it.component }, { -it.extras }, { it.head }, { -it.length },
        )
    }

    /** [typing]: the unfinished last word of a search, matched as a prefix (min 2 letters). */
    private fun score(q: List<String>, t: List<String>, typing: String? = null): Score? {
        var covered = 0; var exact = 0; var head = false
        val used = BooleanArray(t.size)
        for ((qi, w) in q.withIndex()) {
            var bestJ = -1; var bestQ = 0
            for (j in t.indices) if (!used[j]) {
                var s = same(w, t[j])
                if (s == 0 && qi == q.lastIndex && typing != null && typing.length >= 2 && t[j].startsWith(typing)) s = 1
                if (s > bestQ) { bestQ = s; bestJ = j }
            }
            if (bestJ >= 0) {
                used[bestJ] = true; covered++
                if (bestQ == 2) exact++
                if (qi == q.lastIndex) head = true
            }
        }
        if (covered == 0) return null
        return Score(covered, head, exact, extras = used.count { !it })
    }

    companion object {
        const val MAX_CANDIDATES = 10
        const val SEARCH_LIMIT = 25

        /** Every dish with every synonym. Shared with the JVM test so both index the same rows.
         *  Components, infant foods and hidden rows are never offered (tools/row_fixes.csv). */
        const val NAMES_SQL =
            "SELECT f.food_code, f.name, s.term FROM foods f " +
                "LEFT JOIN food_synonyms s USING (food_code) WHERE f.role = 'dish' ORDER BY f.food_code"

        private val NON_ALNUM = Regex("[^a-z0-9]+")

        /** Same key for "Dal", "daal" and "dals", so one remembered pick covers all of them. */
        fun memoryKey(name: String) = tokens(name).joinToString(" ")

        /** Last words that make a food an ingredient rather than something eaten as is. */
        private val COMPONENTS = setOf("powder", "premix", "stock", "icing", "filling", "baghar", "dressing", "dip")

        /**
         * The dish most people mean by a bare generic word ([usualFirst]). Names → INDB codes only,
         * never numbers; a word with no clear usual one (curry, paratha) isn't here.
         */
        private val USUAL: Map<String, String> by lazy { mapOf(
            "chutney" to "OSR098",             // Green chutney
            "red chutney" to "BFP601",         // Tomato chutney
            "dal" to "ASC155",                 // Mixed dal: INDB has no plain toor dal
            "sabzi" to "BFP239",               // Potato curry (Aloo ki sabzi)
            "raita" to "ASC273",               // Cucumber raita
            "pickle" to "ASC507", "achar" to "ASC507", "achaar" to "ASC507",  // Mango pickle
            "kheer" to "ASC282",               // Rice kheer
            "halwa" to "ASC293",               // Suji halwa
        ).mapKeys { (k, _) -> tokens(k).joinToString(" ") } }

        /** A tempering added to a dish, not a different dish ([tempered]). */
        private val TEMPERINGS = setOf("tadka", "baghar")

        /** Grammar, not food: dropped from both sides. */
        private val FILLERS = setOf(
            "ka", "ki", "ke", "kay", "ko", "se", "wala", "wali", "wale", "vala", "vali",
            "with", "and", "aur", "of", "the", "a", "an", "in",
        )

        /** Words a food's name may carry without being a different food. */
        private val NEUTRAL = setOf(
            "plain", "simple", "homemade", "home", "made", "style", "indian", "fresh", "regular", "normal",
        )

        /** Spelling variants only, never meaning: each maps to one canonical spelling. */
        private val SPELLINGS = mapOf(
            "parantha" to "paratha", "parotta" to "paratha",
            "khitchdi" to "khichdi", "khichri" to "khichdi", "khichadi" to "khichdi",
            "omlet" to "omelette", "omelet" to "omelette", "biriyani" to "biryani",
            "pakoda" to "pakora", "pakode" to "pakora", "pakodies" to "pakora", "pakore" to "pakora",
            "cheela" to "chilla", "sabji" to "sabzi", "subji" to "sabzi", "subzi" to "sabzi",
            "poori" to "puri", "bhartha" to "bharta", "burfi" to "barfi", "gobhi" to "gobi",
            "laddoo" to "ladoo", "laddu" to "ladoo", "ladu" to "ladoo",
            "daal" to "dal", "dahl" to "dal", "dhal" to "dal", "tarka" to "tadka",
            "chapatti" to "chapati", "chapathi" to "chapati", "idly" to "idli", "sambhar" to "sambar",
            "rajmah" to "rajma", "chhole" to "chole", "channa" to "chana", "chane" to "chana",
            "alu" to "aloo", "mutter" to "matar", "zeera" to "jeera", "jeere" to "jeera", "zeere" to "jeera",
            "sooji" to "suji", "veg" to "vegetable", "biscuits" to "biscuit",
            "shake" to "milkshake", "wada" to "vada", "dosai" to "dosa",
        )

        /** Lowercase words, fillers dropped, spelling and plurals folded. Used on both sides. */
        fun tokens(text: String): List<String> =
            text.lowercase().split(NON_ALNUM)
                .filter { it.isNotEmpty() && it !in FILLERS }
                .map(::canon)
                .filter { it !in NEUTRAL }

        private fun canon(word: String): String {
            var w = SPELLINGS[word] ?: word
            // English plural: rotis, samosas, eggs. Applied to both sides, so "oats"→"oat" is harmless.
            if (w.length >= 4 && w.endsWith('s') && !w.endsWith("ss")) w = SPELLINGS[w.dropLast(1)] ?: w.dropLast(1)
            // Hindi plural -e → -a: samose, kele, ande, bhature. Also symmetric.
            if (w.length >= 4 && w.endsWith('e')) w = w.dropLast(1) + "a"
            return w
        }

        /** 2 = same word, 1 = a likely variant of it, 0 = different. Short words must match exactly
         *  ("dahi" vs "dahl" are different foods); 5–9 letters allow one edit, 10+ two. A word of 5+
         *  letters that starts a slightly longer one is a variant too ("sprout" / "sprouted"). */
        internal fun same(a: String, b: String): Int {
            if (a == b) return 2
            val n = minOf(a.length, b.length)
            val (short, long) = if (a.length <= b.length) a to b else b to a
            if (n >= 5 && long.length - n <= 3 && long.startsWith(short)) return 1
            val allowed = when { n < 5 -> 0; n < 10 -> 1; else -> 2 }
            return if (allowed > 0 && editDistance(a, b, allowed) <= allowed) 1 else 0
        }

        private fun editDistance(a: String, b: String, cap: Int): Int {
            if (kotlin.math.abs(a.length - b.length) > cap) return cap + 1
            var prev = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                val cur = IntArray(b.length + 1); cur[0] = i
                for (j in 1..b.length) {
                    cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                }
                prev = cur
            }
            return prev[b.length]
        }
    }
}
