package com.yaksh.thali.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yaksh.thali.AppGraph
import com.yaksh.thali.Settings
import com.yaksh.thali.ThemeChoice
import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.food.MyFood
import com.yaksh.thali.parse.ParserAvailability
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The settings screen is a view of [Settings]; every change shows on the other screens at once. */
class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = AppGraph.get(app)
    private val settings = graph.settings

    val theme: StateFlow<ThemeChoice> = settings.theme
    val targetKcal: StateFlow<Int> = settings.targetKcal
    val sizes: StateFlow<Map<String, Double>> = settings.sizes
    val parser: StateFlow<ParserAvailability?> = graph.parserAvailability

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
