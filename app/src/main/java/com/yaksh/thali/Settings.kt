package com.yaksh.thali

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import com.yaksh.thali.food.Portions
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.TargetHistory
import com.yaksh.thali.parse.CloudProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime

/** How meals are shared between cloud models (Settings → Models). */
enum class RotationMode(val label: String) { FREE_FIRST("Free first"), TAKE_TURNS("Take turns") }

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

    /** Cloud models switched out of the rotation; their keys stay saved. */
    private val _modelsOff = MutableStateFlow<Set<CloudProvider>>(emptySet())
    val modelsOff: StateFlow<Set<CloudProvider>> = _modelsOff.asStateFlow()

    private val _rotation = MutableStateFlow(RotationMode.FREE_FIRST)
    val rotation: StateFlow<RotationMode> = _rotation.asStateFlow()

    /** Meals each model read on the current log day (04:00 to 04:00). */
    private val _usesToday = MutableStateFlow<Map<CloudProvider, Int>>(emptyMap())
    val usesToday: StateFlow<Map<CloudProvider, Int>> = _usesToday.asStateFlow()
    @Volatile private var usesDay: LocalDate? = null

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
        _modelsOff.value = prefs.getStringSet(MODELS_OFF, emptySet()).orEmpty()
            .mapNotNull { n -> CloudProvider.entries.firstOrNull { it.name == n } }.toSet()
        _rotation.value = prefs.getString(ROTATION, null)?.let { n -> RotationMode.entries.firstOrNull { it.name == n } }
            ?: RotationMode.FREE_FIRST
        val day = prefs.getString(USES_DAY, null)?.let(LocalDate::parse)
        if (day == Days.logDay(LocalDateTime.now())) {
            usesDay = day
            _usesToday.value = decodeUses(prefs.getString(USES, null))
        }
    }

    suspend fun setModelOn(p: CloudProvider, on: Boolean) {
        _modelsOff.update { if (on) it - p else it + p }
        withContext(Dispatchers.IO) { prefs.edit().putStringSet(MODELS_OFF, _modelsOff.value.map { it.name }.toSet()).apply() }
    }

    suspend fun setRotation(mode: RotationMode) {
        _rotation.value = mode
        withContext(Dispatchers.IO) { prefs.edit().putString(ROTATION, mode.name).apply() }
    }

    /** One more meal read by [p] today. Any thread; the write is asynchronous. */
    fun countUse(p: CloudProvider) {
        val today = Days.logDay(LocalDateTime.now())
        synchronized(this) {
            if (usesDay != today) { usesDay = today; _usesToday.value = emptyMap() }
            _usesToday.update { it + (p to (it[p] ?: 0) + 1) }
            prefs.edit().putString(USES_DAY, today.toString()).putString(USES, encodeUses(_usesToday.value)).apply()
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
        private const val MODELS_OFF = "models_off"
        private const val ROTATION = "rotation"
        private const val USES_DAY = "uses_day"
        private const val USES = "uses"

        /** "GEMINI=3,CLAUDE=1" ↔ counts; unknown names (a provider removed later) are dropped. */
        internal fun encodeUses(m: Map<CloudProvider, Int>) = m.entries.joinToString(",") { "${it.key.name}=${it.value}" }
        internal fun decodeUses(s: String?): Map<CloudProvider, Int> = s.orEmpty().split(',').mapNotNull { part ->
            val (name, n) = part.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            val p = CloudProvider.entries.firstOrNull { it.name == name } ?: return@mapNotNull null
            n.toIntOrNull()?.let { p to it }
        }.toMap()
    }
}
