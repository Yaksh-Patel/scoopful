package com.yaksh.thali.log

import java.time.LocalDate
import java.util.Locale

/** One weigh-in. One per log day: a second on the same day replaces the first. */
data class WeightEntry(val day: LocalDate, val kg: Double)

/** A weigh-in with its trend: the mean of every weigh-in in the [Weights.WINDOW_DAYS] days ending on it. */
data class WeightPoint(val day: LocalDate, val kg: Double, val trend: Double)

/** The weigh-ins in a week, month or year, for History's weight card. */
data class WeightView(
    val from: LocalDate,
    val to: LocalDate,
    val points: List<WeightPoint>,
    /** Trend at the last weigh-in in the span minus at the first; null with fewer than two. */
    val change: Double?,
) {
    val latest: WeightPoint? get() = points.lastOrNull()
}

/**
 * Day-to-day weight swings by a kilo or more with water and salt, so the line drawn is a trailing
 * mean, not the readings: a plain 7-day mean is easy to explain and needs no tuning.
 */
object Weights {
    const val WINDOW_DAYS = 7L
    val RANGE_KG = 30.0..250.0

    fun trend(readings: List<WeightEntry>): List<WeightPoint> {
        val sorted = readings.sortedBy { it.day }
        return sorted.map { r ->
            val from = r.day.minusDays(WINDOW_DAYS - 1)
            val window = sorted.filter { it.day in from..r.day }
            WeightPoint(r.day, r.kg, window.sumOf { it.kg } / window.size)
        }
    }

    /** The span's points; weigh-ins before [from] still feed the trend of the first days. */
    fun view(from: LocalDate, to: LocalDate, readings: List<WeightEntry>): WeightView {
        val points = trend(readings.filter { it.day <= to }).filter { it.day >= from }
        val change = if (points.size >= 2) points.last().trend - points.first().trend else null
        return WeightView(from, to, points, change)
    }

    /** 72.45 → "72.5": one decimal, as a scale shows it. */
    fun kg(kg: Double): String = String.format(Locale.US, "%.1f", kg)
}
