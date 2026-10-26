package com.yaksh.thali.log

import kotlin.math.roundToInt

/** Water drunk (chunk 32): kept in ml per day, counted in the user's own glasses. */
object Water {

    /** [now] plus [ml], never below 0: a long-press on an empty day takes nothing off. */
    fun add(now: Double, ml: Double): Double = (now + ml).coerceAtLeast(0.0)

    /** Whole glasses of [glassMl] in [ml], rounded: 600 ml in 250 ml glasses is "2 glasses", not 2.4. */
    fun glasses(ml: Double, glassMl: Double): Int = if (glassMl <= 0) 0 else (ml / glassMl).roundToInt()

    /** "750 ml", "1.5 l", "2 l". */
    fun litres(ml: Double): String = when {
        ml < 1000 -> "${ml.roundToInt()} ml"
        else -> "%.1f".format(ml / 1000).removeSuffix(".0") + " l"
    }
}
