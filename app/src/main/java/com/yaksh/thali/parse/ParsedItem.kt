package com.yaksh.thali.parse

/**
 * One food item as understood from the user's text. Domain type — deliberately free of any
 * ML Kit types so the parser behind [MealParser] can be swapped without touching anything else.
 *
 * Carries no nutrition data. Numbers come from the food database after matching, never from
 * the model.
 */
data class ParsedItem(
    val name: String,
    val quantity: Double,
    val unit: String,
    /** Whether the user said how much. Drives the confirmation chips; see evals/CONVENTIONS.md. */
    val basis: PortionBasis,
    /** Only for drinks where the user mentioned sugar. */
    val sugar: Sugar? = null,
)

enum class PortionBasis {
    /** The user gave the amount: "2 roti", "ek glass doodh". Logged as said. */
    STATED,

    /** No amount given; a default applied. Shown as a highlighted chip to confirm. */
    ASSUMED,

    /** Too imprecise to default safely ("some", "a handful"). The app asks. */
    VAGUE,
}

enum class Sugar { NONE, LESS, EXTRA }
