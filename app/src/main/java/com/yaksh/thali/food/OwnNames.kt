package com.yaksh.thali.food

import com.yaksh.thali.parse.TextRules

/**
 * The user's own foods, named in full in what they typed or said (2026-10-28). A model reading
 * "1 katori ghar ki dal" may return just "dal", which then matches a database dal; when the
 * sentence says a food of the user's by its whole name, that food wins for the item it covers.
 *
 * Whole name only: a food is claimed when every word of its name appears, in order, in the
 * sentence. "dal" alone never pulls in "Ghar ki dal".
 */
object OwnNames {

    /**
     * For each parsed item (by index), the user's food it should be. An item is covered when all its
     * words are in the food's name ("dal" ⊂ "ghar ki dal"); the longest name wins, and each food and
     * each item is used once. Items the model already named in full are left to the matcher.
     */
    fun claim(sentence: String, parsedNames: List<String>, mine: List<MyFood>): Map<Int, MyFood> {
        val said = words(sentence)
        val out = mutableMapOf<Int, MyFood>()
        val candidates = mine.filter { f -> words(f.name).let { it.size >= 2 && contains(said, it) } }
            .sortedByDescending { words(it.name).size }
        for (food in candidates) {
            val name = core(food.name)
            val i = parsedNames.indices.firstOrNull { i ->
                i !in out && core(parsedNames[i]).let { p -> p.isNotEmpty() && name.containsAll(p) && p != name }
            } ?: continue
            out[i] = food
        }
        return out
    }

    private val NON_WORD = Regex("""[^\p{L}\p{N}]+""")

    private fun words(s: String) = s.lowercase().split(NON_WORD).filter { it.isNotEmpty() }

    /** Words that name the food, Hindi fillers out ("ghar ki dal" and "ghar dal" are the same food). */
    private fun core(s: String) = words(TextRules.cleanName(s)).toSet()

    /** [part] as a run of whole words in [whole]. */
    private fun contains(whole: List<String>, part: List<String>): Boolean =
        part.isNotEmpty() && (0..whole.size - part.size).any { i -> whole.subList(i, i + part.size) == part }
}
