package com.yaksh.thali.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yaksh.thali.AppGraph
import com.yaksh.thali.Settings
import com.yaksh.thali.ThemeChoice
import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.food.MyFood
import com.yaksh.thali.parse.GeminiCloudMealParser
import com.yaksh.thali.parse.GeminiCloudMealParser.KeyCheck
import com.yaksh.thali.parse.ParserAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The settings screen is a view of [Settings]; every change shows on the other screens at once. */
class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = AppGraph.get(app)
    private val settings = graph.settings

    val theme: StateFlow<ThemeChoice> = settings.theme
    val targetKcal: StateFlow<Int> = settings.targetKcal
    val sizes: StateFlow<Map<String, Double>> = settings.sizes
    val parser: StateFlow<ParserAvailability?> = graph.nanoAvailability

    val cloudSaved: StateFlow<Boolean> = graph.cloudKey.saved
    val cloudModel: String = graph.cloud.model

    /** The last key check's outcome, as a sentence; null before any. */
    private val _cloudNote = MutableStateFlow<String?>(null)
    val cloudNote: StateFlow<String?> = _cloudNote.asStateFlow()
    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    /** Saves [key] only if Google accepts it. Sends no meal text. */
    fun saveKey(key: String) = checkKey(key, save = true)

    fun testKey() = graph.cloudKey.get()?.let { checkKey(it, save = false) }

    fun removeKey() {
        _cloudNote.value = null
        viewModelScope.launch { graph.cloudKey.remove() }
    }

    private fun checkKey(key: String, save: Boolean) {
        if (_checking.value || key.isBlank()) return
        _checking.value = true
        _cloudNote.value = null
        viewModelScope.launch {
            try {
                val result = graph.cloud.check(key)
                if (save && result == KeyCheck.Ok) graph.cloudKey.save(key)
                _cloudNote.value = describe(result, save)
            } finally {
                _checking.value = false
            }
        }
    }

    private fun describe(r: KeyCheck, save: Boolean): String = when (r) {
        KeyCheck.Ok -> if (save) "Saved. Google accepted the key." else "The key works."
        KeyCheck.Invalid -> "Google didn't accept that key. Check it was copied whole."
        KeyCheck.Offline -> "No connection to Google. Try again when you're online."
        KeyCheck.ModelMissing -> "The key works, but ${graph.cloud.model} is no longer offered. Thali needs an update."
        is KeyCheck.Failed -> "Google answered with an error (HTTP ${r.code}). Try again later."
    }

    /** Null while loading. */
    val myFoods: StateFlow<List<MyFood>?> = graph.log.myFoodList()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setTheme(choice: ThemeChoice) {
        viewModelScope.launch { settings.setTheme(choice) }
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

    fun deleteFood(food: MyFood) {
        viewModelScope.launch { graph.log.deleteMyFood(food.id) }
    }
}
