package com.yaksh.thali.goal

import kotlin.math.roundToInt

/**
 * The optional daily goals beside the energy target, each a whole number of [unit] a day; 0 = off.
 * Kept per day like the target ([com.yaksh.thali.log.TargetHistory]), so past days keep theirs.
 *
 * Protein and fibre are amounts to reach; cholesterol is a [limit] to stay under. Neither way is a
 * score: met or over reads in the same quiet ink (no red, CLAUDE.md).
 */
enum class Goal(val label: String, val unit: String, val range: IntRange, val limit: Boolean, internal val prefsKey: String) {
    PROTEIN("Protein", "g", 20..400, limit = false, "protein_history"),
    FIBRE("Fibre", "g", 5..100, limit = false, "fibre_history"),
    CHOLESTEROL("Cholesterol", "mg", 50..1000, limit = true, "cholesterol_history");

    /** "90 g protein", "30 g fibre", "under 300 mg cholesterol". */
    fun describe(amount: Int) = (if (limit) "under " else "") + "$amount $unit ${label.lowercase()}"

    companion object {
        /**
         * Fibre: 14 g per 1,000 kcal eaten, the US Adequate Intake (Institute of Medicine 2005, kept by the
         * Dietary Guidelines for Americans), scaled to the user's own target.
         */
        const val FIBRE_G_PER_1000_KCAL = 14.0

        fun fibre(targetKcal: Int): Int = (targetKcal * FIBRE_G_PER_1000_KCAL / 1000).roundToInt()

        /**
         * Cholesterol: 300 mg a day, the limit US dietary guidelines gave until 2015 (they now say "as
         * little as possible" without a number). Offered as a starting point, not a prescription.
         */
        const val CHOLESTEROL_LIMIT_MG = 300
    }
}
