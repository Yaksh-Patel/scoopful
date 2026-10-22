package com.yaksh.thali

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import com.yaksh.thali.food.Portions
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.TargetHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime

/** Light / dark: follow the phone (the default), or the user's pick. */
enum class ThemeChoice(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/**
 * The user's few settings. SharedPreferences, read and written on IO. One instance for the app
 * ([AppGraph]), so a change on one screen shows on the others: the flows hold the defaults until
 * [load] has read the file.
 */
class Settings(context: Context) {
    private val app = context.applicationContext
    private val prefs by lazy { app.getSharedPreferences("settings", Context.MODE_PRIVATE) }

    private val _targetKcal = MutableStateFlow(DEFAULT_TARGET_KCAL)
    val targetKcal: StateFlow<Int> = _targetKcal.asStateFlow()

    /** What the target was on each day; past days are measured against their own. */
    private val _targetHistory = MutableStateFlow(TargetHistory.decode(null, DEFAULT_TARGET_KCAL, SINCE_ALWAYS))
    val targetHistory: StateFlow<TargetHistory> = _targetHistory.asStateFlow()

    /** The user's katori/bowl/glass/cup in ml: [Portions.HOUSEHOLD_ML] with their changes on top. */
    private val _sizes = MutableStateFlow(Portions.HOUSEHOLD_ML)
    val sizes: StateFlow<Map<String, Double>> = _sizes.asStateFlow()

    private val _theme = MutableStateFlow(ThemeChoice.SYSTEM)
    val theme: StateFlow<ThemeChoice> = _theme.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        _theme.value = prefs.getString(THEME, null)?.let { n -> ThemeChoice.entries.firstOrNull { it.name == n } }
            ?: ThemeChoice.SYSTEM
        applyNightMode(_theme.value)
        _targetKcal.value = prefs.getInt(TARGET_KCAL, DEFAULT_TARGET_KCAL)
        val stored = prefs.getString(TARGET_HISTORY, null)
        _targetHistory.value = TargetHistory.decode(stored, _targetKcal.value, SINCE_ALWAYS)
        // The first run with history: the target so far has held since always.
        if (stored == null) prefs.edit().putString(TARGET_HISTORY, _targetHistory.value.encode()).apply()
        _sizes.value = Portions.HOUSEHOLD_ML + Portions.HOUSEHOLD_CONTAINERS.mapNotNull { u ->
            prefs.getFloat(SIZE + u, 0f).takeIf { it > 0 }?.let { u to it.toDouble() }
        }
    }

    suspend fun setTargetKcal(kcal: Int) {
        _targetKcal.value = kcal
        val history = _targetHistory.value.with(Days.logDay(LocalDateTime.now()), kcal)
        _targetHistory.value = history
        withContext(Dispatchers.IO) {
            prefs.edit().putInt(TARGET_KCAL, kcal).putString(TARGET_HISTORY, history.encode()).apply()
        }
    }

    suspend fun setTheme(choice: ThemeChoice) {
        _theme.value = choice
        withContext(Dispatchers.IO) {
            prefs.edit().putString(THEME, choice.name).apply()
            applyNightMode(choice)
        }
    }

    /**
     * Tells the system too, so the launch window and the first frame are already in the user's
     * theme: until [load] finishes, [theme] says SYSTEM, which then reads the app's night mode.
     * Persisted by the system; MainActivity handles the uiMode change itself, so no recreate.
     */
    private fun applyNightMode(choice: ThemeChoice) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        app.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(
            when (choice) {
                ThemeChoice.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                ThemeChoice.LIGHT -> UiModeManager.MODE_NIGHT_NO
                ThemeChoice.DARK -> UiModeManager.MODE_NIGHT_YES
            },
        )
    }

    suspend fun setSize(unit: String, ml: Double) {
        require(unit in Portions.HOUSEHOLD_CONTAINERS) { "not a container: $unit" }
        _sizes.update { it + (unit to ml) }
        withContext(Dispatchers.IO) { prefs.edit().putFloat(SIZE + unit, ml.toFloat()).apply() }
    }

    companion object {
        /** Small / medium / large for each container, ml. Medium is the household default. */
        val SIZE_CHOICES = mapOf(
            "katori" to listOf(100.0, 150.0, 200.0),
            "bowl" to listOf(200.0, 300.0, 450.0),
            "glass" to listOf(200.0, 250.0, 350.0),
            "cup" to listOf(100.0, 150.0, 200.0),
        )
        private const val SIZE = "size_"
        const val DEFAULT_TARGET_KCAL = 2000
        val TARGET_RANGE = 800..5000
        private const val TARGET_KCAL = "target_kcal"
        private const val TARGET_HISTORY = "target_history"
        private val SINCE_ALWAYS: LocalDate = LocalDate.of(1970, 1, 1)
        private const val THEME = "theme"
    }
}
