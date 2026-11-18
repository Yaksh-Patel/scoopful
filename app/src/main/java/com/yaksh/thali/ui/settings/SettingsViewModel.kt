package com.yaksh.thali.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yaksh.thali.AppGraph
import com.yaksh.thali.goal.Goal
import com.yaksh.thali.log.Meal
import com.yaksh.thali.remind.Reminder
import com.yaksh.thali.Settings
import com.yaksh.thali.Appearance
import com.yaksh.thali.ThemeChoice
import com.yaksh.thali.food.Candidate
import com.yaksh.thali.food.Food
import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.food.MyFood
import com.yaksh.thali.food.Recipe
import com.yaksh.thali.goal.Profile
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.WeightEntry
import com.yaksh.thali.parse.CloudModel
import com.yaksh.thali.parse.CloudProvider
import com.yaksh.thali.parse.CloudRotation
import com.yaksh.thali.parse.KeyCheck
import com.yaksh.thali.parse.ParserAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.roundToInt

/** The settings screen is a view of [Settings]; every change shows on the other screens at once. */
class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = AppGraph.get(app)
    private val settings = graph.settings
    val suggestionsOn = settings.suggestionsOn
    val hiddenMeals = settings.hiddenMeals
    val conditions = settings.conditions

    val theme: StateFlow<ThemeChoice> = settings.theme
    val targetKcal: StateFlow<Int> = settings.targetKcal
    val sizes: StateFlow<Map<String, Double>> = settings.sizes
    val parser: StateFlow<ParserAvailability?> = graph.nanoAvailability
    val profile: StateFlow<Profile> = settings.profile

    /** Today's goals ([Goal]); 0 = none. */
    val goals: StateFlow<Map<Goal, Int>> = settings.goals.map { m -> m.mapValues { it.value.on(Days.logDay(LocalDateTime.now())) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Goal.entries.associateWith { 0 })

    /** Today's protein goal in grams; 0 = none. */
    val proteinGoal: StateFlow<Int> = goals.map { it.getValue(Goal.PROTEIN) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** The last weigh-in, for the calculator's weight and the protein suggestion. */
    val latestWeight: StateFlow<WeightEntry?> = graph.log.weights().map { it.lastOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The calculator's "Use": its inputs, its target, and today's weight if it isn't the last one logged. */
    fun useCalculated(p: Profile, weightKg: Double, kcal: Int) {
        val kg = (weightKg * 10).roundToInt() / 10.0
        val last = latestWeight.value?.kg
        viewModelScope.launch {
            settings.setProfile(p)
            settings.setTargetKcal(kcal.coerceIn(Settings.TARGET_RANGE))
            if (last == null || abs(last - kg) >= 0.05) graph.log.setWeight(Days.logDay(LocalDateTime.now()), kg)
        }
    }

    fun finishOnboarding(skipped: Boolean) {
        viewModelScope.launch { settings.finishOnboarding(skipped) }
    }

    fun setGoal(goal: Goal, amount: Int) {
        viewModelScope.launch { settings.setGoal(goal, if (amount == 0) 0 else amount.coerceIn(goal.range)) }
    }

    /** One card per provider (its key), in the order Settings lists them. */
    data class CloudRow(
        val provider: CloudProvider,
        val saved: Boolean,
        val checking: Boolean,
        /** The last key check's outcome, as a sentence; null before any. */
        val note: String?,
        /** Its seats in the rotation: three for Gemini, one for the others. */
        val models: List<ModelRow>,
    )

    data class ModelRow(
        val model: CloudModel,
        /** Sitting out after a limit or error, until [CloudRotation.Rest.untilMs]. */
        val rest: CloudRotation.Rest?,
        val lastUsed: Boolean,
        /** The "Use in rotation" switch. Off keeps the key. */
        val enabled: Boolean,
        val usesToday: Int,
    )

    fun setModelOn(m: CloudModel, on: Boolean) {
        graph.rotation.reset(m)
        viewModelScope.launch { settings.setModelOn(m, on) }
    }

    private val notes = MutableStateFlow<Map<CloudProvider, String>>(emptyMap())
    private val checking = MutableStateFlow<Set<CloudProvider>>(emptySet())

    val cloudRows: StateFlow<List<CloudRow>> = combine(
        combine(graph.cloudKeys.values.map { k -> k.saved }) { it.toList() },
        graph.rotation.rests,
        combine(checking, notes, ::Pair),
        combine(graph.rotation.lastUsed, settings.modelsOn, ::Pair),
        settings.usesToday,
    ) { saved, rests, (busy, said), (last, on), uses ->
        CloudProvider.entries.mapIndexed { i, p ->
            CloudRow(
                provider = p,
                saved = saved[i],
                checking = p in busy,
                note = said[p],
                models = p.models.map { m ->
                    ModelRow(
                        model = m,
                        rest = rests[m]?.takeIf { it.untilMs > System.currentTimeMillis() },
                        lastUsed = m == last,
                        enabled = m in on,
                        usesToday = uses[m] ?: 0,
                    )
                },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Saves [key] only if the provider accepts it. Sends no meal text. */
    fun saveKey(p: CloudProvider, key: String) {
        val k = key.trim()
        if (p.looksLikeOther(k)) {
            notes.update { it + (p to "That looks like a key for another provider. Paste it in that row instead.") }
            return
        }
        checkKey(p, k, save = true)
    }

    fun testKey(p: CloudProvider) = graph.cloudKeys.getValue(p).get()?.let { checkKey(p, it, save = false) }

    fun removeKey(p: CloudProvider) {
        notes.update { it - p }
        graph.rotation.reset(p)
        viewModelScope.launch { graph.cloudKeys.getValue(p).remove() }
    }

    private fun checkKey(p: CloudProvider, key: String, save: Boolean) {
        if (p in checking.value || key.isBlank()) return
        checking.update { it + p }
        notes.update { it - p }
        viewModelScope.launch {
            try {
                // A key is checked on the provider's first model; every model of it shares the key.
                val result = graph.clouds.getValue(p.models.first()).check(key)
                if (result == KeyCheck.Ok) {
                    if (save) {
                        graph.cloudKeys.getValue(p).save(key)
                        // Paid per call: never spent without the user turning it on.
                        if (!p.free) p.models.forEach { settings.setModelOn(it, false) }
                    }
                    graph.rotation.reset(p)
                }
                notes.update { it + (p to describe(p, result, save)) }
            } finally {
                checking.update { it - p }
            }
        }
    }

    private fun describe(p: CloudProvider, r: KeyCheck, save: Boolean): String = when (r) {
        KeyCheck.Ok -> when {
            !save -> "The key works."
            p.free -> "Saved. ${p.company} accepted the key."
            else -> "Saved. ${p.company} accepted the key. It's paid per meal, so it's off until you switch it on."
        }
        KeyCheck.Invalid -> "${p.company} didn't accept that key. Check it was copied whole."
        KeyCheck.Offline -> "No connection to ${p.company}. Try again when you're online."
        KeyCheck.ModelMissing -> "The key works, but ${p.models.first().id} is no longer offered. Scoopful needs an update."
        is KeyCheck.Failed -> "${p.company} answered with an error (HTTP ${r.code}). Try again later."
    }

    /** Null while loading. */
    val myFoods: StateFlow<List<MyFood>?> = graph.log.myFoodList()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val healthConnect: StateFlow<Boolean> = settings.healthConnect

    /** Meal reminders ([Reminder]); scheduling follows from Settings (AppGraph). */
    val reminders: StateFlow<Map<Meal, Reminder>> = settings.reminders

    fun setReminder(meal: Meal, r: Reminder) {
        viewModelScope.launch { settings.setReminder(meal, r) }
    }

    fun setTheme(choice: ThemeChoice) {
        viewModelScope.launch { settings.setTheme(choice) }
    }

    /** Corners, cards, buttons, density, font, motion, haptics (chunk 38). */
    val appearance: StateFlow<Appearance> = settings.appearance

    fun setAppearance(change: (Appearance) -> Appearance) {
        viewModelScope.launch { settings.setAppearance(change(settings.appearance.value)) }
    }

    fun setTarget(kcal: Int) {
        viewModelScope.launch { settings.setTargetKcal(kcal.coerceIn(Settings.TARGET_RANGE)) }
    }

    fun setSize(unit: String, ml: Double) {
        viewModelScope.launch { settings.setSize(unit, ml) }
    }

    /** A new food ([editing] null) or an edit of [editing], keeping its id, source and date. */
    fun saveFood(form: LabelForm, editing: MyFood?) {
        val food = (if (editing == null) form.toMyFood() else form.toMyFood(editing.id, editing.source, editing.created)) ?: return
        viewModelScope.launch { graph.log.saveMyFood(food) }
    }

    /** The food list's search, for a recipe's ingredients. */
    suspend fun search(query: String): List<Candidate> = graph.foods.search(query)

    /** Foods by code, for a recipe's ingredients; a deleted one is absent. */
    suspend fun foods(codes: Collection<String>): Map<String, Food> =
        codes.distinct().mapNotNull { c -> graph.foods.food(c)?.let { c to it } }.toMap()

    /** A home recipe as one of the user's foods: its numbers as they come out now ([Recipe.make]). */
    fun saveRecipe(name: String, recipe: Recipe, servingUnit: String, editing: MyFood?) {
        viewModelScope.launch {
            val made = recipe.make(foods(recipe.parts.map { it.code }), settings.sizes.value) ?: return@launch
            graph.log.saveMyFood(
                MyFood(
                    id = editing?.id ?: 0, name = name.trim(), per100g = made.per100g, servingUnit = servingUnit,
                    servingGrams = made.servingGrams, source = MyFood.SOURCE_RECIPE, created = editing?.created ?: LocalDate.now(),
                    recipe = recipe,
                ),
            )
        }
    }

    fun deleteFood(food: MyFood) {
        viewModelScope.launch { graph.log.deleteMyFood(food.id) }
    }
}
