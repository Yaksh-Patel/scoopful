package com.yaksh.thali.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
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
    TODAY("Today", Icons.Rounded.RestaurantMenu),
    HISTORY("History", Icons.Rounded.Insights),
}

/**
 * Two destinations, Today and History (UI-PLAN: resist a third). A day tapped in History opens
 * inside the History tab, in Today's layout; today itself goes to the Today tab. Settings
 * opens inside the Today tab, from the gear in its header.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ThaliApp() {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var openDay by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    // Here rather than in the tab, so tapping Today again (or today in History) can bring it back to today.
    val todayVm = viewModel(key = "today") { TodayViewModel(this[APPLICATION_KEY]!!) }

    BackHandler(enabled = tab == Tab.HISTORY) {
        if (openDay != null) openDay = null else tab = Tab.TODAY
    }
    BackHandler(enabled = tab == Tab.TODAY && settingsOpen) { settingsOpen = false }

    // Rows grow into their sheets (chunk 24): every screen shares one transition scope, and sheets
    // that grow are drawn in the overlay, above the tab bar.
    val overlay = remember { OverlayLayer() }
    SharedTransitionLayout(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalSharedTransition provides this, LocalOverlay provides overlay) {
            Scaffold(
                containerColor = Thali.surface,
                bottomBar = {
                    NavPill(tab) { t ->
                        // Tapping a tab again goes back to its top: the month, or today from Settings.
                        if (t == tab) when (t) {
                            Tab.TODAY -> if (settingsOpen) settingsOpen = false else todayVm.showToday()
                            Tab.HISTORY -> openDay = null
                        }
                        tab = t
                    }
                },
            ) { padding ->
                // Only the bottom: screens draw under the status bar themselves. Consuming it lets the
                // input bar sit on the keyboard rather than a nav bar's height above it.
                val bottom = PaddingValues(bottom = padding.calculateBottomPadding())
                Box(Modifier.padding(bottom).consumeWindowInsets(bottom)) {
                    val screen = when {
                        tab == Tab.TODAY && settingsOpen -> "settings"
                        tab == Tab.TODAY -> "today"
                        openDay != null -> "day"
                        else -> "history"
                    }
                    AnimatedContent(
                        screen,
                        transitionSpec = {
                            (fadeIn(tween(260)) + scaleIn(Motion.soft(), initialScale = 0.97f)) togetherWith fadeOut(tween(160))
                        },
                        label = "screen",
                    ) { s ->
                        when (s) {
                            "settings" -> SettingsScreen(onBack = { settingsOpen = false })
                            "today" -> TodayScreen(todayVm, onSettings = { settingsOpen = true })
                            "day" -> openDay?.let { day ->
                                val vm = viewModel(key = "past-day") { TodayViewModel(this[APPLICATION_KEY]!!, pastDay = day) }
                                LaunchedEffect(vm, day) { vm.open(day) }
                                TodayScreen(vm, onBack = { openDay = null })
                            }
                            else -> HistoryScreen(onDay = { d ->
                                if (d == Days.logDay(LocalDateTime.now())) {
                                    todayVm.showToday()
                                    tab = Tab.TODAY
                                } else openDay = d
                            })
                        }
                    }
                }
            }
            overlay.Show()
        }
    }
}

/**
 * The tab bar as a floating pill: the selected tab is a saffron capsule with its name, the other
 * just its icon and name in grey. The capsule's size springs as it moves.
 */
@Composable
private fun NavPill(selected: Tab, onSelect: (Tab) -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.fillMaxWidth().background(Thali.surface).windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 48.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.shadow(if (Thali.dark) 0.dp else 12.dp, shape, ambientColor = Color(0x33000000), spotColor = Color(0x335A3A00))
                .background(Thali.surfaceRaised, shape)
                .then(if (Thali.dark) Modifier.border(1.dp, Thali.surfaceEdge, shape) else Modifier)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Tab.entries.forEach { t ->
                val on = t == selected
                val fill by animateColorAsState(if (on) Thali.accentFill else Color.Transparent, label = "tab fill")
                val ink by animateColorAsState(if (on) Thali.onAccentFill else Thali.textSecondary, label = "tab ink")
                Row(
                    Modifier.clip(shape).background(fill).springClick(role = Role.Tab) { onSelect(t) }
                        .semantics { this.selected = on }
                        .animateContentSize(Motion.bouncy())
                        .padding(horizontal = if (on) 22.dp else 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(t.icon, contentDescription = if (on) null else t.label, tint = ink, modifier = Modifier.size(22.dp))
                    if (on) Text("  ${t.label}", style = MaterialTheme.typography.labelLarge, color = ink)
                }
            }
        }
    }
}
