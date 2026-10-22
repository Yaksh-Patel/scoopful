package com.yaksh.thali.food

/**
 * The bundled foods and the user's own as one list: what matching, search and lookups see.
 * Pure, so the merge is JVM-tested; [FoodDatabase] rebuilds one whenever the user's foods change.
 *
 * Matching rules are the same for both: a food of the user's is confident only on its whole name.
 * Their foods come first in the index, so on an equal score they're offered first.
 */
class FoodCatalog(private val loader: FoodLoader, base: List<FoodNames>, mine: List<MyFood>) {

    private val mine: Map<String, MyFood> = mine.associateBy { it.code }

    private val matcher = FoodMatcher(mine.map { FoodNames(it.code, it.name, emptyList()) } + base)

    fun match(name: String, memory: ChoiceMemory? = null): MatchResult = matcher.match(name, memory)

    fun search(query: String): List<Candidate> = matcher.search(query)

    /** Null for a food of the user's that's been deleted (its logged entries keep their numbers). */
    fun food(code: String): Food? = if (MyFood.isMine(code)) mine[code]?.toFood() else loader.food(code)
}
