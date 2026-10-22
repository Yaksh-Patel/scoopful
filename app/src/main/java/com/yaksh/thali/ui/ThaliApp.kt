package com.yaksh.thali.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yaksh.thali.log.Days
import com.yaksh.thali.ui.history.HistoryScreen
import com.yaksh.thali.ui.settings.SettingsScreen
import com.yaksh.thali.ui.theme.Thali
import com.yaksh.thali.ui.today.TodayScreen
import com.yaksh.thali.ui.today.TodayViewModel
import java.time.LocalDate
import java.time.LocalDateTime

private enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Today", ThaliIcons.Today),
    HISTORY("History", ThaliIcons.Calendar),
}

/**
 * Two destinations, Today and History (UI-PLAN: resist a third). A day tapped in History opens
 * inside the History tab, in Today's layout; today itself goes to the Today tab. Settings
 * opens inside the Today tab, from the gear in its header.
 */
@Composable
fun ThaliApp() {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var openDay by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = tab == Tab.HISTORY) {
        if (openDay != null) openDay = null else tab = Tab.TODAY
    }
    BackHandler(enabled = tab == Tab.TODAY && settingsOpen) { settingsOpen = false }

    Scaffold(
        containerColor = Thali.surface,
        bottomBar = {
            NavigationBar(containerColor = Thali.surfaceRaised) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = {
                            // Tapping a tab again goes back to its top: the month, or today from Settings.
                            if (t == tab) when (t) {
                                Tab.TODAY -> settingsOpen = false
                                Tab.HISTORY -> openDay = null
                            }
                            tab = t
                        },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Thali.accent,
                            selectedTextColor = Thali.textPrimary,
                            indicatorColor = Thali.accentWash,
                            unselectedIconColor = Thali.textSecondary,
                            unselectedTextColor = Thali.textSecondary,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        // Only the bottom: screens draw under the status bar themselves. Consuming it lets the
        // input bar sit on the keyboard rather than a nav bar's height above it.
        val bottom = PaddingValues(bottom = padding.calculateBottomPadding())
        Box(Modifier.padding(bottom).consumeWindowInsets(bottom)) {
            val day = openDay
            when {
                tab == Tab.TODAY && settingsOpen -> SettingsScreen(onBack = { settingsOpen = false })
                tab == Tab.TODAY -> TodayScreen(
                    viewModel(key = "today") { TodayViewModel(this[APPLICATION_KEY]!!) },
                    onSettings = { settingsOpen = true },
                )
                day != null -> {
                    val vm = viewModel(key = "past-day") { TodayViewModel(this[APPLICATION_KEY]!!, pastDay = day) }
                    LaunchedEffect(vm, day) { vm.show(day) }
                    TodayScreen(vm, onBack = { openDay = null })
                }
                else -> HistoryScreen(onDay = { d ->
                    if (d == Days.logDay(LocalDateTime.now())) tab = Tab.TODAY else openDay = d
                })
            }
        }
    }
}
