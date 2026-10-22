package com.yaksh.thali.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yaksh.thali.AppGraph
import com.yaksh.thali.Settings
import com.yaksh.thali.ThemeChoice
import com.yaksh.thali.parse.ParserAvailability
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** The settings screen is a view of [Settings]; every change shows on the other screens at once. */
class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = AppGraph.get(app)
    private val settings = graph.settings

    val theme: StateFlow<ThemeChoice> = settings.theme
    val targetKcal: StateFlow<Int> = settings.targetKcal
    val sizes: StateFlow<Map<String, Double>> = settings.sizes
    val parser: StateFlow<ParserAvailability?> = graph.parserAvailability

    fun setTheme(choice: ThemeChoice) {
        viewModelScope.launch { settings.setTheme(choice) }
    }

    fun setTarget(kcal: Int) {
        viewModelScope.launch { settings.setTargetKcal(kcal.coerceIn(Settings.TARGET_RANGE)) }
    }

    fun setSize(unit: String, ml: Double) {
        viewModelScope.launch { settings.setSize(unit, ml) }
    }
}
