package com.yaksh.thali.goal

import kotlin.math.roundToInt

/** Mifflin–St Jeor has one constant per sex; "Average" sits halfway, for anyone neither fits. */
enum class Sex(val label: String, val constant: Double) {
    MALE("Male", 5.0),
    FEMALE("Female", -161.0),
    AVERAGE("Average", -78.0),
}

/** The usual activity factors (FAO/WHO-style multipliers on resting burn). */
enum class Activity(val label: String, val note: String, val factor: Double) {
    SEDENTARY("Sedentary", "Desk job, little exercise", 1.2),
    LIGHT("Light", "Exercise 1–3 days a week", 1.375),
    MODERATE("Moderate", "Exercise 3–5 days a week", 1.55),
    VERY("Very active", "Exercise 6–7 days a week", 1.725),
    EXTRA("Extra active", "Hard training or a physical job", 1.9),
}

/** Weekly change in kg. A kilo of body weight is taken as 7,700 kcal, so 0.5 kg a week = 550 a day. */
enum class Pace(val label: String, val kgPerWeek: Double) {
    LOSE_HALF("Lose 0.5 kg", -0.5),
    LOSE_QUARTER("Lose 0.25 kg", -0.25),
    KEEP("Keep", 0.0),
    GAIN_QUARTER("Gain 0.25 kg", 0.25),
    ;

    val kcalPerDay: Double get() = kgPerWeek * KCAL_PER_KG / 7
}

const val KCAL_PER_KG = 7700.0

/** What the calculator needs. Weight comes from the weight log when there is one. */
data class Body(val sex: Sex, val ageYears: Int, val heightCm: Double, val weightKg: Double) {
    val valid get() = ageYears in AGE && heightCm in HEIGHT_CM && weightKg in WEIGHT_KG

    companion object {
        val AGE = 15..100
        val HEIGHT_CM = 120.0..230.0
        val WEIGHT_KG = 30.0..250.0
    }
}

/**
 * The daily target worked out in code, never by the model: resting burn (Mifflin–St Jeor), times
 * the activity factor, plus or minus the pace. Every step is kept so the screen can show its working.
 */
data class TargetWorking(
    val body: Body,
    val activity: Activity,
    val pace: Pace,
    /** 10 × kg + 6.25 × cm − 5 × age + the sex constant. */
    val bmr: Double,
    /** bmr × activity factor: the day's burn. */
    val maintenance: Double,
    val raw: Double,
    /** True when [raw] was below [bmr] and the suggestion was raised to it. */
    val raisedToBmr: Boolean,
    /** Rounded to the nearest 10 kcal. */
    val suggested: Int,
)

object TargetCalculator {

    fun bmr(b: Body): Double = 10 * b.weightKg + 6.25 * b.heightCm - 5 * b.ageYears + b.sex.constant

    /**
     * Null when the body is out of range. Never suggests eating below resting burn: a pace that
     * would needs more activity, not less food, and the working says so.
     */
    fun work(body: Body, activity: Activity, pace: Pace): TargetWorking? {
        if (!body.valid) return null
        val bmr = bmr(body)
        val maintenance = bmr * activity.factor
        val raw = maintenance + pace.kcalPerDay
        val raised = raw < bmr
        return TargetWorking(
            body, activity, pace, bmr, maintenance, raw, raised,
            suggested = roundTo10(if (raised) bmr else raw),
        )
    }

    /** Half up: 1,985 → 1,990. */
    fun roundTo10(kcal: Double): Int = (kcal / 10).roundToInt() * 10

    /** A protein goal from body weight: [gramsPerKg] × kg, to the nearest 5 g. */
    fun protein(weightKg: Double, gramsPerKg: Double = PROTEIN_G_PER_KG): Int = (weightKg * gramsPerKg / 5).roundToInt() * 5

    /** The middle of the usual 0.8–1.6 g/kg range for active adults; only ever a suggestion. */
    const val PROTEIN_G_PER_KG = 1.2
}

/** The calculator's inputs as last used, kept in Settings so they're there next time. Weight isn't: it's in the log. */
data class Profile(
    val sex: Sex = Sex.AVERAGE,
    val ageYears: Int? = null,
    val heightCm: Double? = null,
    val activity: Activity = Activity.LIGHT,
    val pace: Pace = Pace.KEEP,
)
