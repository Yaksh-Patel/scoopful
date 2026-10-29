package com.yaksh.thali.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yaksh.thali.food.Candidate
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.LogEntry
import com.yaksh.thali.AppGraph
import com.yaksh.thali.ui.add.AddHub
import com.yaksh.thali.ui.add.HubActions
import com.yaksh.thali.ui.add.PhotoChooser
import com.yaksh.thali.ui.history.HistoryScreen
import com.yaksh.thali.ui.settings.SettingsScreen
import com.yaksh.thali.ui.theme.Thali
import com.yaksh.thali.ui.today.TodayScreen
import com.yaksh.thali.ui.today.TodayViewModel
import com.yaksh.thali.widget.WidgetAction
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Rounded.RestaurantMenu),
    HISTORY("History", Icons.Rounded.Insights),
    YOU("You", Icons.Rounded.Person),
}

/**
 * Three destinations and an add button (chunk 27, Yaksh picked option C of docs/nav-options):
 * Today, History, You (goals, weight, portions, my foods, models, the app), and a + beside the bar
 * that opens the add hub from any tab. A day tapped in History opens inside the History tab, in
 * Today's layout; today itself goes to the Today tab. Food added from the hub lands on today's
 * strip, so the hub switches to Today.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ThaliApp(
    /** A home-screen widget button that opened the app; [onWidgetAction] once it's been acted on. */
    widgetAction: WidgetAction? = null,
    onWidgetAction: () -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var openDay by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var hub by rememberSaveable { mutableStateOf(false) }
    var photo by rememberSaveable { mutableStateOf(false) }
    // Here rather than in the tab, so tapping Today again (or today in History) can bring it back to today.
    val todayVm = viewModel(key = "today") { TodayViewModel(this[APPLICATION_KEY]!!) }

    BackHandler(enabled = tab != Tab.TODAY) {
        if (tab == Tab.HISTORY && openDay != null) openDay = null else tab = Tab.TODAY
    }
    fun toToday() {
        tab = Tab.TODAY
        todayVm.showToday()
    }
    /** A meal from another day onto today's strip. */
    val copyToToday: (List<LogEntry>) -> Unit = { es ->
        todayVm.copyEntries(es)
        openDay = null
        toToday()
    }

    LaunchedEffect(widgetAction) {
        val a = widgetAction ?: return@LaunchedEffect
        onWidgetAction()
        openDay = null
        toToday()
        when (a) {
            WidgetAction.SAY -> todayVm.requestListen()
            WidgetAction.TYPE -> todayVm.requestType()
            WidgetAction.SCAN -> todayVm.openAdd(scan = true)
            WidgetAction.HUB -> hub = true
            WidgetAction.PHOTO -> photo = true
        }
    }

    // Rows grow into their sheets (chunk 24): every screen shares one transition scope, and sheets
    // that grow are drawn in the overlay, above the tab bar.
    val overlay = remember { OverlayLayer() }
    SharedTransitionLayout(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalSharedTransition provides this, LocalOverlay provides overlay) {
            Scaffold(
                containerColor = Thali.surface,
                bottomBar = {
                    NavBar(tab, onAdd = { hub = true }) { t ->
                        // Tapping a tab again goes back to its top: the month, or today.
                        if (t == tab) when (t) {
                            Tab.TODAY -> todayVm.showToday()
                            Tab.HISTORY -> openDay = null
                            Tab.YOU -> Unit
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
                        tab == Tab.YOU -> "you"
                        tab == Tab.TODAY -> "today"
                        openDay != null -> "day"
                        else -> "history"
                    }
                    // A plain, quick fade: the scale-in on top of the bar's animation stuttered (chunk 27).
                    AnimatedContent(
                        screen,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                        label = "screen",
                    ) { s ->
                        when (s) {
                            "you" -> SettingsScreen(onWeight = { openDay = null; tab = Tab.HISTORY })
                            "today" -> TodayScreen(todayVm, onCopyMeal = { es -> todayVm.copyEntries(es); todayVm.showToday() })
                            "day" -> openDay?.let { day ->
                                val vm = viewModel(key = "past-day") { TodayViewModel(this[APPLICATION_KEY]!!, pastDay = day) }
                                // Before the screen first reads it: one shared view model, still on the last day opened.
                                remember(vm, day) { vm.open(day); day }
                                TodayScreen(vm, onBack = { openDay = null }, onCopyMeal = copyToToday)
                            }
                            else -> HistoryScreen(onDay = { d ->
                                if (d == Days.logDay(LocalDateTime.now())) toToday() else openDay = d
                            })
                        }
                    }
                }
            }
            overlay.Show()
        }
    }

    if (photo) {
        val settings = AppGraph.get(LocalContext.current).settings
        val consented by settings.photoConsent.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()
        PhotoChooser(
            consented = consented,
            onConsent = { if (!consented) scope.launch { settings.agreePhotos() } },
            onPhoto = { uri, temp -> toToday(); todayVm.onPhoto(uri, temp) },
            onMessage = todayVm::showMessage,
            onClose = { photo = false },
        )
    }

    if (hub) {
        val ui by todayVm.ui.collectAsStateWithLifecycle()
        val mine by todayVm.myFoods.collectAsStateWithLifecycle()
        fun then(act: () -> Unit) {
            hub = false
            toToday()
            act()
        }
        AddHub(
            meal = Days.meal(LocalDateTime.now().toLocalTime()),
            today = ui.today,
            copy = ui.mealCopy.takeIf { ui.isToday },
            usuals = ui.usuals,
            mine = mine,
            actions = HubActions(
                type = { t -> then { todayVm.onInput(t); todayVm.submit() } },
                say = { then(todayVm::requestListen) },
                scan = { then { todayVm.openAdd(scan = true) } },
                photo = { then { photo = true } },
                search = { then { todayVm.openAdd() } },
                copy = { then(todayVm::copyMeal) },
                pickDay = { hub = false; openDay = null; tab = Tab.HISTORY },
                usual = { r -> then { todayVm.addRecent(r) } },
                mine = { f -> then { todayVm.addFood(Candidate(f.code, f.name)) } },
            ),
            onClose = { hub = false },
        )
    }
}

/**
 * The tab bar: a floating pill of three tabs, each its icon and name, with one saffron capsule that
 * slides to the selected tab, and the + beside it. The tabs keep their sizes and the capsule is its
 * own layer, placed and sized in its own layout pass: a switch moves one small layer, and neither
 * the tabs nor the pill's shadow are measured or redrawn (chunk 27: the old bar re-measured every
 * frame as a label grew, and a capsule drawn into the pill redrew its shadow every frame; both
 * stuttered).
 */
@Composable
private fun NavBar(selected: Tab, onAdd: () -> Unit, onSelect: (Tab) -> Unit) {
    val shape = RoundedCornerShape(50)
    val bounds = remember { mutableStateMapOf<Tab, Rect>() }
    val target = bounds[selected]
    val left = animateFloatAsState(target?.left ?: 0f, Motion.soft(), label = "capsule left")
    val right = animateFloatAsState(target?.right ?: 0f, Motion.soft(), label = "capsule right")
    Row(
        Modifier.fillMaxWidth().background(Thali.surface).windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The pill takes what the + leaves (weight): at a large display size, a large font or on a small
        // phone it used to keep its full width and squeeze the + into a sliver (2026-10-28).
        BoxWithConstraints(Modifier.weight(1f, fill = false)) {
        // Three labels need ~310 dp at 1× font; narrower, only the selected tab keeps its label.
        val compact = maxWidth < (310 * LocalDensity.current.fontScale).dp
        Box(
            Modifier.shadow(if (Thali.dark) 0.dp else 12.dp, shape, ambientColor = Color(0x33000000), spotColor = Color(0x335A3A00))
                .background(Thali.surfaceRaised, shape)
                .then(if (Thali.dark) Modifier.border(1.dp, Thali.surfaceEdge, shape) else Modifier)
                .padding(5.dp),
        ) {
            if (target != null) {
                Box(
                    Modifier
                        .layout { m, _ ->
                            // Read here, in layout: only this box moves as the springs run.
                            val w = (right.value - left.value).roundToInt().coerceAtLeast(0)
                            val h = target.height.roundToInt()
                            val p = m.measure(Constraints.fixed(w, h))
                            layout(w, h) { p.place(left.value.roundToInt(), target.top.roundToInt()) }
                        }
                        .graphicsLayer()
                        .background(Thali.accentFill, shape),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Tab.entries.forEach { t ->
                    val on = t == selected
                    val ink by animateColorAsState(if (on) Thali.onAccentFill else Thali.textSecondary, tween(180), label = "tab ink")
                    Row(
                        Modifier.clip(shape).springClick(role = Role.Tab) { onSelect(t) }
                            .semantics { this.selected = on }
                            // Written only when it moves: an equal write still invalidates the bar, which places it again (a loop).
                            .onPlaced { c -> c.parentLayoutCoordinates?.let { p -> p.localBoundingBoxOf(c).let { r -> if (bounds[t] != r) bounds[t] = r } } }
                            .padding(horizontal = if (compact) 12.dp else 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(t.icon, contentDescription = if (compact && !on) t.label else null, tint = ink, modifier = Modifier.size(20.dp))
                        if (!compact || on) Text(" ${t.label}", style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier.size(54.dp)
                .background(Thali.accentFill, CircleShape).springClick(onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add food", tint = Thali.onAccentFill, modifier = Modifier.size(28.dp))
        }
    }
}
