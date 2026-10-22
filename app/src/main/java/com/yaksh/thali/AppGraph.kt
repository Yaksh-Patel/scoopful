package com.yaksh.thali

import android.content.Context
import com.yaksh.thali.food.FoodDatabase
import com.yaksh.thali.food.PrefsChoiceMemory
import com.yaksh.thali.log.MealLog
import com.yaksh.thali.parse.GeminiNanoMealParser
import com.yaksh.thali.parse.MealParser
import com.yaksh.thali.parse.ParserAvailability
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * One of each for the whole app. Today, a past day and the calendar share them, so an edit on one
 * screen shows on the others: [MealLog] re-queries its flows on its own writes only.
 */
class AppGraph private constructor(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val nano = GeminiNanoMealParser()

    val parser: MealParser = nano
    val log = MealLog(context)
    /** The user's own foods live in the log DB; the food database merges them in. */
    val foods = FoodDatabase(context, mine = log)
    val memory = PrefsChoiceMemory(context)
    val settings = Settings(context).also { s -> scope.launch { s.load() } }

    /**
     * Download / wait / warm up once per process. Null until first checked. A status check that
     * throws (AICore missing or broken) must not take the app down: the log still works, and the
     * input bar says why parsing can't.
     */
    val parserAvailability: StateFlow<ParserAvailability?> = nano.prepare()
        .catch { e -> emit(ParserAvailability.Unavailable("On-device model unavailable: ${e.message}")) }
        .stateIn(scope, SharingStarted.Lazily, null)

    companion object {
        @Volatile private var instance: AppGraph? = null

        fun get(context: Context): AppGraph =
            instance ?: synchronized(this) { instance ?: AppGraph(context.applicationContext).also { instance = it } }
    }
}
