package com.yaksh.thali

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import com.yaksh.thali.food.Condition
import com.yaksh.thali.food.Portions
import com.yaksh.thali.goal.Activity
import com.yaksh.thali.goal.Goal
import com.yaksh.thali.goal.Pace
import com.yaksh.thali.goal.Profile
import com.yaksh.thali.goal.Sex
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.Meal
import com.yaksh.thali.log.TargetHistory
import com.yaksh.thali.parse.CloudModel
import com.yaksh.thali.remind.Reminder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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

    /** Protein, fibre and cholesterol goals ([Goal]); 0 = none. Kept per day like the target, so past days keep theirs. */
    private val _goals = MutableStateFlow(Goal.entries.associateWith { TargetHistory.decode(null, 0, SINCE_ALWAYS) })
    val goals: StateFlow<Map<Goal, TargetHistory>> = _goals.asStateFlow()

    /** Health Connect (chunk 34): off until switched on and permitted. */
    private val _healthConnect = MutableStateFlow(false)
    val healthConnect: StateFlow<Boolean> = _healthConnect.asStateFlow()

    /** The user has read what a meal photo sends, and where (chunk 30). Asked once. */
    private val _photoConsent = MutableStateFlow(false)
    val photoConsent: StateFlow<Boolean> = _photoConsent.asStateFlow()

    suspend fun agreePhotos() {
        _photoConsent.value = true
        withContext(Dispatchers.IO) { prefs.edit().putBoolean(PHOTO_CONSENT, true).apply() }
    }

    /** Next-meal suggestions on Today (chunk 37): on until switched off in You → Meal suggestions. */
    private val _suggestionsOn = MutableStateFlow(true)
    val suggestionsOn: StateFlow<Boolean> = _suggestionsOn.asStateFlow()

    /** Meals the user said never to suggest: [Suggestions.key] → how the card named it, for the You page's list. */
    /** Health conditions ticked in You → About you (chunk 45): what Today marks and adds ([com.yaksh.thali.food.Watch]). */
    private val _conditions = MutableStateFlow<Set<Condition>>(emptySet())
    val conditions: StateFlow<Set<Condition>> = _conditions.asStateFlow()

    suspend fun setCondition(condition: Condition, ticked: Boolean) {
        val c = if (ticked) _conditions.value + condition else _conditions.value - condition
        _conditions.value = c
        withContext(Dispatchers.IO) { prefs.edit().putStringSet(CONDITIONS, c.map { it.name }.toSet()).apply() }
    }

    private val _hiddenMeals = MutableStateFlow<Map<String, String>>(emptyMap())
    val hiddenMeals: StateFlow<Map<String, String>> = _hiddenMeals.asStateFlow()

    /** "Not today": [skipKey]s, each for one log day and meal. Older days are dropped on [load]. */
    private val _skippedMeals = MutableStateFlow<Set<String>>(emptySet())
    val skippedMeals: StateFlow<Set<String>> = _skippedMeals.asStateFlow()

    suspend fun setSuggestionsOn(on: Boolean) {
        _suggestionsOn.value = on
        withContext(Dispatchers.IO) { prefs.edit().putBoolean(SUGGESTIONS_ON, on).apply() }
    }

    suspend fun setMealHidden(key: String, label: String, hidden: Boolean) {
        val m = if (hidden) _hiddenMeals.value + (key to label) else _hiddenMeals.value - key
        _hiddenMeals.value = m
        withContext(Dispatchers.IO) { prefs.edit().putStringSet(HIDDEN_MEALS, m.map { (k, l) -> "$k\t$l" }.toSet()).apply() }
    }

    suspend fun skipMeal(day: LocalDate, meal: Meal, key: String) {
        val s = _skippedMeals.value + skipKey(day, meal, key)
        _skippedMeals.value = s
        withContext(Dispatchers.IO) { prefs.edit().putStringSet(SKIPPED_MEALS, s).apply() }
    }

    /** Meal reminders (chunk 32), all off until switched on. */
    private val _reminders = MutableStateFlow(Reminder.DEFAULTS)
    val reminders: StateFlow<Map<Meal, Reminder>> = _reminders.asStateFlow()

    /** The target calculator's inputs, as last used (Settings → Goals). */
    private val _profile = MutableStateFlow(Profile())
    val profile: StateFlow<Profile> = _profile.asStateFlow()

    /** The user's katori/bowl/glass/cup in ml: [Portions.HOUSEHOLD_ML] with their changes on top. */
    private val _sizes = MutableStateFlow(Portions.HOUSEHOLD_ML)
    val sizes: StateFlow<Map<String, Double>> = _sizes.asStateFlow()

    private val _theme = MutableStateFlow(ThemeChoice.SYSTEM)
    val theme: StateFlow<ThemeChoice> = _theme.asStateFlow()

    /** Corners, cards, buttons, density, font, motion, haptics (chunk 38); today's look until changed. */
    private val _appearance = MutableStateFlow(Appearance())
    val appearance: StateFlow<Appearance> = _appearance.asStateFlow()

    suspend fun setAppearance(a: Appearance) {
        _appearance.value = a
        withContext(Dispatchers.IO) {
            val e = prefs.edit()
            Appearance.write(a).forEach { (k, v) -> if (v is Boolean) e.putBoolean(k, v) else e.putString(k, v as String) }
            e.apply()
        }
    }

    /**
     * The "Use in rotation" switches the user has flipped. A model never flipped is on if it's free
     * and **off if it's paid** (Yaksh, 2026-10-24): a paid model is never spent on without a tap.
     */
    @Volatile private var modelChoices = emptyMap<CloudModel, Boolean>()
    private val _modelsOn = MutableStateFlow(modelsOn(emptyMap()))
    /** Cloud models in the rotation (when their provider has a key); the rest keep their keys. */
    val modelsOn: StateFlow<Set<CloudModel>> = _modelsOn.asStateFlow()

    /** Meals each model read on the current log day (04:00 to 04:00). */
    private val _usesToday = MutableStateFlow<Map<CloudModel, Int>>(emptyMap())
    val usesToday: StateFlow<Map<CloudModel, Int>> = _usesToday.asStateFlow()
    @Volatile private var usesDay: LocalDate? = null

    /** Whether to walk through first-run setup; null until [load] has read the file. */
    private val _onboarding = MutableStateFlow<Boolean?>(null)
    val onboarding: StateFlow<Boolean?> = _onboarding.asStateFlow()

    private val loaded = MutableStateFlow(false)

    /** Returns once [load] has run: for readers outside the UI (the home-screen widget) that can't show defaults first. */
    suspend fun awaitLoaded() {
        loaded.first { it }
    }

    suspend fun load() = withContext(Dispatchers.IO) {
        // First, before anything below writes to the file: an empty one is a fresh install.
        val stage = prefs.getString(ONBOARDING, null)
        val decided = onboardingStage(stage, anyPrefs = prefs.all.isNotEmpty())
        if (decided != stage) prefs.edit().putString(ONBOARDING, decided).apply()
        // Before onboarding below: that's what first shows a screen, and it should already have the user's look.
        _appearance.value = Appearance.read(
            { prefs.getString(it, null) },
            { if (prefs.contains(it)) prefs.getBoolean(it, true) else null },
        )
        _onboarding.value = decided == STAGE_PENDING
        _theme.value = prefs.getString(THEME, null)?.let { n -> ThemeChoice.entries.firstOrNull { it.name == n } }
            ?: ThemeChoice.SYSTEM
        applyNightMode(_theme.value)
        _targetKcal.value = prefs.getInt(TARGET_KCAL, DEFAULT_TARGET_KCAL)
        val stored = prefs.getString(TARGET_HISTORY, null)
        _targetHistory.value = TargetHistory.decode(stored, _targetKcal.value, SINCE_ALWAYS)
        // The first run with history: the target so far has held since always.
        if (stored == null) prefs.edit().putString(TARGET_HISTORY, _targetHistory.value.encode()).apply()
        _goals.value = Goal.entries.associateWith { TargetHistory.decode(prefs.getString(it.prefsKey, null), 0, SINCE_ALWAYS) }
        _healthConnect.value = prefs.getBoolean(HEALTH_CONNECT, false)
        _photoConsent.value = prefs.getBoolean(PHOTO_CONSENT, false)
        _suggestionsOn.value = prefs.getBoolean(SUGGESTIONS_ON, true)
        // An unknown name (a later version's condition, in a restored backup) is skipped, not a crash.
        _conditions.value = prefs.getStringSet(CONDITIONS, emptySet()).orEmpty()
            .mapNotNull { n -> Condition.entries.firstOrNull { it.name == n } }.toSet()
        _hiddenMeals.value = prefs.getStringSet(HIDDEN_MEALS, emptySet()).orEmpty()
            .mapNotNull { it.split('\t', limit = 2).takeIf { p -> p.size == 2 }?.let { (k, l) -> k to l } }.toMap()
        val logDay = Days.logDay(LocalDateTime.now()).toString()
        val skips = prefs.getStringSet(SKIPPED_MEALS, emptySet()).orEmpty()
        _skippedMeals.value = skips.filter { it.startsWith("$logDay/") }.toSet()
        if (_skippedMeals.value.size != skips.size) prefs.edit().putStringSet(SKIPPED_MEALS, _skippedMeals.value).apply()
        _reminders.value = Reminder.DEFAULTS.mapValues { (m, d) -> Reminder.decode(prefs.getString(REMINDER + m.name, null), d) }
        _profile.value = Profile(
            sex = prefs.getString(SEX, null)?.let { n -> Sex.entries.firstOrNull { it.name == n } } ?: Sex.AVERAGE,
            ageYears = prefs.getInt(AGE, 0).takeIf { it > 0 },
            heightCm = prefs.getFloat(HEIGHT_CM, 0f).takeIf { it > 0 }?.toDouble(),
            activity = prefs.getString(ACTIVITY, null)?.let { n -> Activity.entries.firstOrNull { it.name == n } } ?: Activity.LIGHT,
            pace = prefs.getString(PACE, null)?.let { n -> Pace.entries.firstOrNull { it.name == n } } ?: Pace.KEEP,
        )
        _sizes.value = Portions.HOUSEHOLD_ML + Portions.HOUSEHOLD_CONTAINERS.mapNotNull { u ->
            prefs.getFloat(SIZE + u, 0f).takeIf { it > 0 }?.let { u to it.toDouble() }
        }
        modelChoices = prefs.getString(MODEL_CHOICES, null)?.let(::decodeChoices)
            // Before 2026-10-24 only "off" was stored, and an unflipped paid model counted as on.
            ?: decodeChoices(prefs.getStringSet(MODELS_OFF, emptySet()).orEmpty().joinToString(",") { "$it=0" })
        _modelsOn.value = modelsOn(modelChoices)
        // Chunks 19–24 stored "Free first / Take turns"; free first is the only way now.
        if (prefs.contains(ROTATION)) prefs.edit().remove(ROTATION).apply()
        val day = prefs.getString(USES_DAY, null)?.let(LocalDate::parse)
        if (day == Days.logDay(LocalDateTime.now())) {
            usesDay = day
            _usesToday.value = decodeUses(prefs.getString(USES, null))
        }
        loaded.value = true
    }

    /** Finished or skipped: either way it's never shown again. */
    suspend fun finishOnboarding(skipped: Boolean) {
        _onboarding.value = false
        withContext(Dispatchers.IO) { prefs.edit().putString(ONBOARDING, if (skipped) "skipped" else "done").apply() }
    }

    suspend fun setModelOn(m: CloudModel, on: Boolean) {
        val choices = synchronized(this) { (modelChoices + (m to on)).also { modelChoices = it } }
        _modelsOn.value = modelsOn(choices)
        withContext(Dispatchers.IO) { prefs.edit().putString(MODEL_CHOICES, encodeChoices(choices)).apply() }
    }

    /** One more meal read by [p] today. Any thread; the write is asynchronous. */
    fun countUse(p: CloudModel) {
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

    /** 0 turns the goal off from today; past days keep theirs. */
    suspend fun setGoal(goal: Goal, amount: Int) {
        val history = _goals.value.getValue(goal).with(Days.logDay(LocalDateTime.now()), amount)
        _goals.update { it + (goal to history) }
        withContext(Dispatchers.IO) { prefs.edit().putString(goal.prefsKey, history.encode()).apply() }
    }

    suspend fun setHealthConnect(on: Boolean) {
        _healthConnect.value = on
        withContext(Dispatchers.IO) { prefs.edit().putBoolean(HEALTH_CONNECT, on).apply() }
    }

    suspend fun setReminder(meal: Meal, r: Reminder) {
        _reminders.update { it + (meal to r) }
        withContext(Dispatchers.IO) { prefs.edit().putString(REMINDER + meal.name, r.encode()).apply() }
    }

    suspend fun setProfile(p: Profile) {
        _profile.value = p
        withContext(Dispatchers.IO) {
            prefs.edit().putString(SEX, p.sex.name).putInt(AGE, p.ageYears ?: 0)
                .putFloat(HEIGHT_CM, p.heightCm?.toFloat() ?: 0f)
                .putString(ACTIVITY, p.activity.name).putString(PACE, p.pace.name).apply()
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

        /** How far each container's slider goes, ml: wide, from a small steel katori to a soup bowl. */
        val SIZE_RANGES = mapOf(
            "katori" to 50.0..400.0,
            "bowl" to 100.0..1000.0,
            "glass" to 100.0..600.0,
            "cup" to 50.0..400.0,
        )

        /** [ml] to a round number in [unit]'s range: the nearest 5 ml under 200, 10 under 500, 25 above. */
        fun snapSize(unit: String, ml: Double): Double {
            val step = stepAt(ml)
            return (Math.round(ml / step) * step).coerceIn(SIZE_RANGES.getValue(unit))
        }

        /** One round number up or down from [ml] (the slider's − and +). */
        fun nudgeSize(unit: String, ml: Double, up: Boolean): Double =
            snapSize(unit, if (up) ml + stepAt(ml) else ml - stepAt(ml - 0.01))

        private fun stepAt(ml: Double) = when {
            ml < 200 -> 5.0
            ml < 500 -> 10.0
            else -> 25.0
        }
        private const val SIZE = "size_"
        private const val REMINDER = "reminder_"
        private const val HEALTH_CONNECT = "health_connect"
        private const val PHOTO_CONSENT = "photo_consent"
        private const val SUGGESTIONS_ON = "suggestions_on"
        private const val CONDITIONS = "health_conditions"
        private const val HIDDEN_MEALS = "hidden_meals"
        private const val SKIPPED_MEALS = "skipped_meals"

        /** One "not today": the log day, the meal, and the meal's [Suggestions.key]. */
        fun skipKey(day: LocalDate, meal: Meal, key: String) = "$day/${meal.name}/$key"
        const val DEFAULT_TARGET_KCAL = 2000
        val TARGET_RANGE = 800..5000
        private const val TARGET_KCAL = "target_kcal"
        private const val TARGET_HISTORY = "target_history"
        private const val SEX = "body_sex"
        private const val AGE = "body_age"
        private const val HEIGHT_CM = "body_height_cm"
        private const val ACTIVITY = "activity"
        private const val PACE = "pace"
        private val SINCE_ALWAYS: LocalDate = LocalDate.of(1970, 1, 1)
        private const val THEME = "theme"
        /** Read once to carry chunk 19's switches over; [MODEL_CHOICES] replaces it. */
        private const val MODELS_OFF = "models_off"
        private const val MODEL_CHOICES = "model_choices"
        /** Removed on load: chunk 25 dropped the choice. */
        private const val ROTATION = "rotation"
        private const val USES_DAY = "uses_day"
        private const val USES = "uses"
        private const val ONBOARDING = "onboarding"
        internal const val STAGE_PENDING = "pending"
        internal const val STAGE_EXISTING = "existing"

        /**
         * "pending" until finished ("done") or skipped ("skipped"). A file with settings in it but no
         * stage is an install from before onboarding (chunk 23): "existing", never shown it.
         */
        internal fun onboardingStage(stored: String?, anyPrefs: Boolean): String =
            stored ?: if (anyPrefs) STAGE_EXISTING else STAGE_PENDING

        /** "GEMINI=3,CLAUDE=1" ↔ counts; unknown names (a model removed later) are dropped. */
        internal fun encodeUses(m: Map<CloudModel, Int>) = m.entries.joinToString(",") { "${it.key.name}=${it.value}" }
        internal fun decodeUses(s: String?): Map<CloudModel, Int> = s.orEmpty().split(',').mapNotNull { part ->
            val (name, n) = part.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            val m = CloudModel.entries.firstOrNull { it.name == name } ?: return@mapNotNull null
            n.toIntOrNull()?.let { m to it }
        }.toMap()

        /** "GEMINI=0,CLAUDE=1": the switches flipped, same encoding as the counts. */
        internal fun encodeChoices(m: Map<CloudModel, Boolean>) = encodeUses(m.mapValues { if (it.value) 1 else 0 })
        internal fun decodeChoices(s: String): Map<CloudModel, Boolean> = decodeUses(s).mapValues { it.value != 0 }

        /** Flipped switches win; an unflipped model is as it [starts][CloudModel.startsOn]. */
        internal fun modelsOn(choices: Map<CloudModel, Boolean>): Set<CloudModel> =
            CloudModel.entries.filter { choices[it] ?: it.startsOn }.toSet()
    }
}
