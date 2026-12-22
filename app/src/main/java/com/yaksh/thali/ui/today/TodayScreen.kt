package com.yaksh.thali.ui.today

import com.yaksh.thali.CardStyle
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.border
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.yaksh.thali.log.MealCopy
import com.yaksh.thali.log.RecentFood
import com.yaksh.thali.log.Repeats
import com.yaksh.thali.log.Suggestion
import com.yaksh.thali.ui.Motion
import com.yaksh.thali.ui.Pill
import kotlinx.coroutines.flow.drop
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import com.yaksh.thali.ui.ThaliCard
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.rounded.Close
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yaksh.thali.Settings
import com.yaksh.thali.food.Candidate
import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.goal.Goal
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.TodayCard
import com.yaksh.thali.food.Condition
import com.yaksh.thali.food.Mark
import com.yaksh.thali.food.Watch
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.LogEntry
import com.yaksh.thali.log.Meal
import com.yaksh.thali.parse.ParserAvailability
import com.yaksh.thali.ui.CountUp
import com.yaksh.thali.ui.IconBubble
import com.yaksh.thali.ui.RoundButton
import com.yaksh.thali.ui.glow
import com.yaksh.thali.ui.item.AddFoodSheet
import com.yaksh.thali.ui.item.ItemActions
import com.yaksh.thali.ui.item.ItemSheet
import com.yaksh.thali.ui.item.ItemSheetBody
import com.yaksh.thali.ui.InOverlay
import com.yaksh.thali.ui.MorphSheet
import com.yaksh.thali.ui.MorphSource
import com.yaksh.thali.ui.springClick
import com.yaksh.thali.ui.theme.Thali
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * A day's log with the input bar. [onBack]: a past day opened from History. [onSettings]: the
 * gear in the header, on today only (unused since chunk 27: Settings is the You tab).
 * [onCopyMeal]: on a day other than today, each meal can be copied onto today's strip.
 */
@Composable
fun TodayScreen(
    vm: TodayViewModel,
    onBack: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    onCopyMeal: ((List<LogEntry>) -> Unit)? = null,
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val conditions by vm.conditions.collectAsStateWithLifecycle()
    // What's typed, held as a State and read only by the bar ([MealInputBar]); the chips row follows just its blankness.
    val input = vm.input.collectAsStateWithLifecycle()
    val inputBlank by remember(input) { derivedStateOf { input.value.isBlank() } }
    val snackbar = remember { SnackbarHostState() }
    var editingTarget by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    LifecycleResumeEffect(vm) {
        vm.onResume()
        onPauseOrDispose { }
    }
    LaunchedEffect(vm) {
        vm.events.collect { e ->
            when (e) {
                is TodayEvent.Saved -> {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    val n = e.ids.size
                    val r = snackbar.showSnackbar(
                        "Logged $n ${if (n == 1) "item" else "items"}", actionLabel = "Undo", duration = SnackbarDuration.Short,
                    )
                    if (r == SnackbarResult.ActionPerformed) vm.undo(e.ids)
                }
                is TodayEvent.Deleted -> {
                    val r = snackbar.showSnackbar("Deleted ${e.entry.foodName}", actionLabel = "Undo", duration = SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed) vm.restore(e.entry)
                }
                is TodayEvent.HiddenMeal -> {
                    val r = snackbar.showSnackbar("Won't suggest ${e.label}", actionLabel = "Undo", duration = SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed) vm.unhideSuggestion(e.key)
                }
            }
        }
    }
    val nextActions = remember(vm) {
        object : NextMealActions {
            override fun choose(meal: Meal) = vm.chooseMeal(meal)
            override fun ate(s: Suggestion) = vm.ateSuggestion(s)
            override fun skip(s: Suggestion) = vm.skipSuggestion(s)
            override fun hide(s: Suggestion, label: String) = vm.hideSuggestion(s, label)
        }
    }
    val actions = remember(vm) {
        object : DraftActions {
            override fun open(key: Long, search: Boolean) = vm.openDraft(key, search)
            override fun pick(key: Long, candidate: Candidate) = vm.pick(key, candidate)
            override fun setAmount(key: Long, quantity: Double, unit: String) = vm.setAmount(key, quantity, unit)
            override fun remove(key: Long) = vm.remove(key)
            override fun discard() = vm.discard()
            override fun save() = vm.save()
        }
    }

    Scaffold(
        containerColor = Thali.surface,
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Snackbar(
                    data,
                    shape = Thali.shapes.r(16.dp),
                    containerColor = Thali.textPrimary,
                    contentColor = Thali.surface,
                    actionColor = MaterialTheme.colorScheme.inversePrimary,   // the other theme's accent text: >= 4.5:1 on this inverse chip (palette_check)
                )
            }
        },
        bottomBar = {
            // A short fade into the page colour behind the chips, message and bar: the day scrolls under
            // them, and with nothing behind, its text read through the gaps (2026-10-28).
            val fade = Thali.surface
            Column(
                Modifier.drawBehind {
                    drawRect(Brush.verticalGradient(0f to fade.copy(alpha = 0f), 28.dp.toPx() / size.height.coerceAtLeast(1f) to fade, 1f to fade))
                }.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
            ) {
                AnimatedVisibility(
                    visible = !ui.draft.isEmpty || ui.parsing,
                    enter = expandVertically(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) + fadeIn(),
                    exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(),
                ) {
                    ConfirmationStrip(ui.draft, ui.parsing, ui.readBy, actions, saveLabel = saveLabel(ui.day, ui.today), conditions = conditions)
                }
                AnimatedVisibility(
                    visible = ui.draft.isEmpty && !ui.parsing && inputBlank && (ui.usuals.isNotEmpty() || ui.mealCopy != null),
                    enter = expandVertically(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) + fadeIn(),
                    exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(),
                ) {
                    QuickChips(ui.mealCopy, ui.today, ui.usuals, onCopy = vm::copyMeal, onUsual = vm::addRecent)
                }
                AnimatedVisibility(visible = ui.message != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    // On its own surface: the bar floats over the scrolling day, and bare text read through the hero (2026-10-28).
                    ThaliCard(Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp), round = 18.dp) {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                ui.message.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Thali.textPrimary,
                                // Spoken when it appears: it answers what was just sent.
                                modifier = Modifier.weight(1f).padding(vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
                            )
                            IconButton(onClick = vm::dismissMessage) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = Thali.textSecondary)
                            }
                        }
                        if (ui.searchFor != null) {
                            TextButton(onClick = vm::searchInstead, modifier = Modifier.padding(start = 6.dp, bottom = 4.dp)) {
                                Text("Search the food list for it", color = Thali.accentText)
                            }
                        }
                    }
                }
                MealInputBar(vm, input, parsing = ui.parsing, parser = ui.parser, listenNow = ui.listen, typeNow = ui.type)
            }
        },
    ) { padding ->
        val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        Column(Modifier.fillMaxSize().glow(Thali.accent, if (Thali.dark) 0.16f else 0.22f).padding(top = statusBar + 12.dp)) {
            Greeting(ui.day, ui.today, onSettings, onBack, onToday = if (onBack == null && !ui.isToday) vm::showToday else null,
                modifier = Modifier.padding(horizontal = 20.dp))
            WeekStrip(ui.week, ui.day, ui.today, ui.loggedInWeek, onPick = vm::swipeTo, modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 14.dp))
            // A page per day, today last; rebuilt when today rolls over so pages stay on their days.
            key(ui.today) {
                val today = ui.today
                fun dayAt(page: Int) = today.minusDays((DAY_PAGES - 1 - page).toLong())
                fun pageOf(d: LocalDate) = DAY_PAGES - 1 - ChronoUnit.DAYS.between(d, today).toInt().coerceIn(0, DAY_PAGES - 1)
                val pager = rememberPagerState(initialPage = pageOf(ui.day)) { DAY_PAGES }
                // Only pages the pager moved to: its first value is the page it was created on, which may be
                // a day the screen has since left (a past day opened from History bounced back, 2026-10-29).
                LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.drop(1).collect { vm.swipeTo(dayAt(it)) } }
                // Picked on the week strip, or back to today: slide there; a long way, jump.
                LaunchedEffect(ui.day) {
                    val target = pageOf(ui.day)
                    if (target == pager.currentPage) return@LaunchedEffect
                    if (abs(target - pager.currentPage) > 7) pager.scrollToPage(target) else pager.animateScrollToPage(target)
                }
                HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { dayAt(it).toEpochDay() }) { page ->
                    // The same LocalDate across recompositions, so DayPage can skip when nothing it shows changed.
                    val d = remember(page, today) { dayAt(page) }
                    DayPage(
                        vm, d,
                        targetFallback = ui.targetKcal,
                        glassMl = ui.sizes.getValue("glass"),
                        // Only today's target is editable: a past day shows the one it had.
                        onTargetTap = if (d == today) ({ editingTarget = true }) else null,
                        contentPadding = padding,
                        parserReady = ui.parser == null || ui.parser == ParserAvailability.Ready,
                        openEntryId = (ui.sheet as? Sheet.OfEntry)?.entry?.id,
                        onCopyMeal = onCopyMeal.takeIf { d != ui.today },
                        next = ui.next.takeIf { d == ui.today },
                        nextActions = nextActions,
                        conditions = conditions,
                    )
                }
            }
        }
    }

    val itemActions = rememberItemActions(vm)
    ui.sheet?.let { sheet -> SheetFor(sheet, ui, vm, itemActions) }
    EntrySheet(ui.sheet as? Sheet.OfEntry, itemActions)

    if (editingTarget) {
        TargetDialog(ui.targetKcal, onDone = { t -> t?.let(vm::setTarget); editingTarget = false })
    }
}

/** How far back days can be swiped: ten years of pages, composed only when on screen. */
private const val DAY_PAGES = 3660

/**
 * The input bar with what's typed. [text] is read here, so a keystroke recomposes this bar only,
 * not the screen and its day pages.
 */
@Composable
private fun MealInputBar(
    vm: TodayViewModel,
    text: State<String>,
    parsing: Boolean,
    parser: ParserAvailability?,
    listenNow: Boolean,
    typeNow: Boolean,
) {
    InputBar(
        text = text.value,
        parsing = parsing,
        parser = parser,
        onText = vm::onInput,
        onSubmit = vm::submit,
        onMessage = vm::showMessage,
        onSearch = { vm.openAdd() },
        listenNow = listenNow,
        onListenStarted = vm::listenStarted,
        typeNow = typeNow,
        onTypeStarted = vm::typeStarted,
    )
}

/** One day's page: its log, collected here so the pages either side are ready mid-swipe. */
@Composable
private fun DayPage(
    vm: TodayViewModel,
    day: LocalDate,
    targetFallback: Int,
    glassMl: Double,
    onTargetTap: (() -> Unit)?,
    contentPadding: PaddingValues,
    parserReady: Boolean,
    openEntryId: Long?,
    onCopyMeal: ((List<LogEntry>) -> Unit)?,
    next: NextMealUi?,
    nextActions: NextMealActions,
    conditions: Set<Condition>,
) {
    val entries by remember(day) { vm.entriesOn(day) }.collectAsStateWithLifecycle(null)
    val tags by remember(day) { vm.tagsOn(day) }.collectAsStateWithLifecycle(emptyMap())
    val target by remember(day) { vm.targetOn(day) }.collectAsStateWithLifecycle(targetFallback)
    val goals by remember(day) { vm.goalsOn(day) }.collectAsStateWithLifecycle(emptyMap())
    val water by remember(day) { vm.waterOn(day) }.collectAsStateWithLifecycle(0.0)
    DayLog(
        entries = entries,
        targetKcal = target,
        goals = goals,
        waterMl = water,
        glassMl = glassMl,
        onGlass = { up -> vm.glass(day, up) },
        onTargetTap = onTargetTap,
        onEntryTap = vm::openEntry,
        onEntryDelete = vm::delete,
        contentPadding = contentPadding,
        parserReady = parserReady,
        onSuggestion = vm::onInput,
        openEntryId = openEntryId,
        onCopyMeal = onCopyMeal,
        nextMeal = next?.let { n -> { m: Modifier -> NextMealCard(n, nextActions, m) } },
        // Remembered: a new DayWatch on every pass would keep DayLog from skipping.
        watch = remember(conditions, tags) { conditions.takeIf { it.isNotEmpty() }?.let { DayWatch(it, tags) } },
    )
}

/**
 * One day's log: the day at a glance, then each meal as a grouped list. Every row is its own lazy
 * item, so adding, moving or deleting one animates in place. Rows swipe: left deletes (Undo on
 * the snackbar), right opens the item sheet. [entries] null: still loading, so no empty plate yet.
 */
@Composable
fun DayLog(
    entries: List<LogEntry>?,
    targetKcal: Int,
    onTargetTap: (() -> Unit)?,
    onEntryTap: (LogEntry) -> Unit,
    onEntryDelete: (LogEntry) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    /** False: typing searches the food list, so the empty day says that instead. */
    parserReady: Boolean = true,
    onSuggestion: (String) -> Unit = {},
    /** The day's own goals; 0 or absent = none. */
    goals: Map<Goal, Int> = emptyMap(),
    /** Water drunk that day, and the user's glass; [onGlass] adds (true) or takes off one. */
    waterMl: Double = 0.0,
    glassMl: Double = 250.0,
    onGlass: ((Boolean) -> Unit)? = null,
    /** The entry whose sheet is open: its row has grown into the sheet, so it isn't drawn. */
    openEntryId: Long? = null,
    /** A past day: each meal's header offers "Copy to today". */
    onCopyMeal: ((List<LogEntry>) -> Unit)? = null,
    /** Today: the next-meal card, under the day's numbers. */
    nextMeal: (@Composable (Modifier) -> Unit)? = null,
    /** The ticked health conditions and the day's food tags (chunk 45); null when nothing is ticked. */
    watch: DayWatch? = null,
) {
    val total = remember(entries) { Days.total(entries.orEmpty()) }
    val unknowns = remember(entries) { Days.unknowns(entries.orEmpty()) }
    val meals = remember(entries) { Days.byMeal(entries.orEmpty()) }
    val sittings = remember(entries) { Days.sittings(entries.orEmpty()) }
    val watchDay = remember(entries, watch) { watch?.let { w -> Watch.day(entries.orEmpty()) { w.tags[it].orEmpty() } } }
    val layout = Thali.look.today
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = contentPadding.calculateBottomPadding() + 20.dp),
    ) {
        // Today's cards in the look's order (chunk 43), leaving out the hidden ones and any this day doesn't have.
        val cards = layout.shown.filter { card ->
            when (card) {
                TodayCard.NEXT -> nextMeal != null
                TodayCard.WATER -> onGlass != null
                else -> true
            }
        }
        cards.forEachIndexed { index, card ->
            // The first card sits a little further from the week strip than the cards from each other.
            val first = index == 0
            when (card) {
                TodayCard.HERO -> item(key = "hero") {
                    DayHero(
                        total, targetKcal, onTargetTap, Modifier.padding(top = cardGap(first)).animateItem(), goals, unknowns, sittings,
                        watch = watch?.let { w -> watchDay?.let { w.conditions to it } },
                    )
                }
                TodayCard.NEXT -> nextMeal?.let { c -> item(key = "next") { c(Modifier.padding(top = cardGap(first)).animateItem()) } }
                TodayCard.WATER -> onGlass?.let { glass ->
                    item(key = "water") { WaterCard(waterMl, glassMl, glass, Modifier.padding(top = cardGap(first)).animateItem()) }
                }
                TodayCard.MEALS -> {
                    if (entries?.isEmpty() == true) {
                        item(key = "empty") { EmptyPlate(parserReady, onSuggestion, Modifier.padding(top = 24.dp).animateItem()) }
                    }
                    meals.forEach { (meal, items) ->
                        item(key = "meal-$meal") {
                            MealHeader(
                                meal, items, Modifier.padding(top = Thali.space(22.dp, 14.dp)).animateItem(),
                                onCopy = onCopyMeal?.let { copy -> { copy(items) } },
                                toWatch = watch?.let { w -> items.count { w.marks(it).isNotEmpty() } } ?: 0,
                            )
                        }
                        itemsIndexed(items, key = { _, e -> "entry-${e.id}" }) { i, e ->
                            EntryRow(e, first = i == 0, last = i == items.lastIndex, open = e.id == openEntryId, onTap = onEntryTap, onDelete = onEntryDelete,
                                modifier = Modifier.animateItem(), marks = watch?.marks(e).orEmpty())
                        }
                    }
                }
            }
        }
    }
}

/** The space above one of Today's cards: the first a little more, as the hero always had. */
@Composable
private fun cardGap(first: Boolean) = if (first) Thali.space(14.dp, 8.dp) else Thali.space(12.dp, 8.dp)

/** The heading over the week strip. [onToday]: on another day in the Today tab, a way back. */
@Composable
private fun Greeting(
    day: LocalDate,
    today: LocalDate,
    onSettings: (() -> Unit)?,
    onBack: (() -> Unit)?,
    onToday: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back to History", onBack, modifier = Modifier.minimumInteractiveComponentSize())
            Spacer(Modifier.width(10.dp))
        }
        // One heading for the screen: "Good morning, Tuesday, 22 December".
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
            Text(
                if (day == today) greeting(LocalDateTime.now().hour) else relativeDay(day, today),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                // The title names the date except on yesterday: say it here instead.
                day.format(if (day >= today.minusDays(1)) WEEKDAY_DAY_MONTH else WEEKDAY_YEAR),
                style = MaterialTheme.typography.bodyMedium,
                color = Thali.textSecondary,
            )
        }
        AnimatedVisibility(onToday != null, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
            Pill(
                "Today",
                modifier = Modifier.padding(end = 8.dp).minimumInteractiveComponentSize().springClick { onToday?.invoke() },
                icon = Icons.Rounded.Today,
            )
        }
        if (onSettings != null) RoundButton(Icons.Rounded.Settings, "Settings", onSettings, modifier = Modifier.minimumInteractiveComponentSize(), tint = Thali.textSecondary)
    }
}

/**
 * The week of the day on screen: a cell per day, the shown day filled saffron, today's number in
 * saffron, a dot under each day with something logged. Tapping a day goes there; later days can't be
 * picked. Swiping the page moves through weeks.
 */
@Composable
private fun WeekStrip(
    week: List<LocalDate>,
    shown: LocalDate,
    today: LocalDate,
    logged: Set<LocalDate>,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (week.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        week.forEach { d ->
            val on = d == shown
            val future = d > today
            val fill by animateColorAsState(if (on) Thali.accentFill else Color.Transparent, Motion.soft(), label = "day fill")
            val ink by animateColorAsState(
                when {
                    on -> Thali.onAccentFill
                    d == today -> Thali.accentText
                    else -> Thali.textPrimary
                },
                label = "day ink",
            )
            Column(
                Modifier.weight(1f).alpha(if (future) 0.35f else 1f).clip(Thali.shapes.r(16.dp))
                    .springClick(enabled = !future, role = Role.Tab) { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); onPick(d) }
                    // Spoken as the whole date, not the cell's "M 21": "Today, Tuesday 22 December, food logged".
                    .semantics {
                        selected = on
                        contentDescription = (if (d == today) "Today, " else "") + d.format(WEEKDAY_DAY_MONTH_SPOKEN) +
                            if (d in logged) ", food logged" else ""
                    }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    color = Thali.textSecondary,
                    modifier = Modifier.clearAndSetSemantics { },
                )
                Box(Modifier.padding(top = 4.dp).size(36.dp).background(fill, CircleShape), contentAlignment = Alignment.Center) {
                    Text("${d.dayOfMonth}", style = MaterialTheme.typography.titleSmall, color = ink, modifier = Modifier.clearAndSetSemantics { })
                }
                Box(
                    Modifier.padding(top = 4.dp).size(5.dp)
                        .background(if (d in logged) Thali.accent else Color.Transparent, CircleShape),
                )
            }
        }
    }
}

/**
 * One-tap logging above the input bar: "Same as yesterday's lunch", then the user's usual foods in
 * their usual amounts. A tap puts them on the strip, to check and save as usual.
 */
@Composable
private fun QuickChips(copy: MealCopy?, today: LocalDate, usuals: List<RecentFood>, onCopy: () -> Unit, onUsual: (RecentFood) -> Unit) {
    // The list scrolls under the bottom bar: fade it out behind the chips so they read.
    val surface = Thali.surface
    // The copy chip arrives in front of the usuals: bring it into view rather than keep the old first chip.
    val row = rememberLazyListState()
    LaunchedEffect(copy?.from, copy?.meal) { if (copy != null) row.scrollToItem(0) }
    LazyRow(
        state = row,
        // 8 dp, not 18: each chip's 48 dp touch target adds 10 dp above (and below) it, so the fade above stays as it was.
        modifier = Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to surface.copy(alpha = 0f), 0.45f to surface))
            .padding(top = 8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (copy != null) {
            item(key = "copy") {
                val from = if (copy.from == today.minusDays(1)) "yesterday" else copy.from.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
                Pill(
                    "Same as $from's ${Repeats.mealName(copy.meal)}",
                    modifier = Modifier.animateItem().minimumInteractiveComponentSize().springClick(onClick = onCopy),
                    icon = Icons.Rounded.History,
                )
            }
        }
        items(usuals, key = { it.code }) { r ->
            Pill(
                Amounts.label(r.quantity, r.unit, r.name),
                modifier = Modifier.animateItem().minimumInteractiveComponentSize().springClick { onUsual(r) }
                    .border(1.dp, Thali.surfaceEdge, Thali.shapes.pill),
                color = Thali.surfaceRaised,
                textColor = Thali.textPrimary,
                icon = Icons.Rounded.Add,
            )
        }
    }
}

/** The strip's button names the day when it isn't today: things saved land on the day on screen. */
private fun saveLabel(day: LocalDate, today: LocalDate) = when (day) {
    today -> "Save to log"
    today.minusDays(1) -> "Save to yesterday"
    else -> "Save to ${day.format(DAY_SHORT_MONTH)}"
}

/**
 * Date formats, made once rather than on every recomposition (a formatter is immutable and thread-safe).
 * Each takes the default locale when this file's class loads, as ofPattern did on each call.
 */
private val WEEKDAY_DAY_MONTH = DateTimeFormatter.ofPattern("EEEE, d MMMM")
private val WEEKDAY_YEAR = DateTimeFormatter.ofPattern("EEEE, yyyy")
private val DAY_SHORT_MONTH = DateTimeFormatter.ofPattern("d MMM")
private val DAY_MONTH = DateTimeFormatter.ofPattern("d MMMM")
/** The week strip's spoken date: "Tuesday 22 December". */
private val WEEKDAY_DAY_MONTH_SPOKEN = DateTimeFormatter.ofPattern("EEEE d MMMM")

private fun greeting(hour: Int) = when (hour) {
    in 4..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}

private fun relativeDay(day: LocalDate, today: LocalDate) = when (day) {
    today.minusDays(1) -> "Yesterday"
    else -> day.format(DAY_MONTH)
}

internal val Meal.icon: ImageVector
    get() = when (this) {
        Meal.MORNING -> Icons.Rounded.WbTwilight
        Meal.AFTERNOON -> Icons.Rounded.WbSunny
        Meal.EVENING -> Icons.Rounded.NightsStay
    }

@Composable
private fun MealHeader(meal: Meal, entries: List<LogEntry>, modifier: Modifier = Modifier, onCopy: (() -> Unit)? = null, toWatch: Int = 0) {
    // A heading, read as one: "Breakfast, 3 items, 450 kcal". The copy button stays its own stop.
    Row(
        modifier.fillMaxWidth().padding(bottom = 10.dp).semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBubble(meal.icon, size = 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(meal.label, style = MaterialTheme.typography.titleLarge)
            Text(
                "${entries.size} ${if (entries.size == 1) "item" else "items"}" + if (toWatch > 0) " · $toWatch to watch" else "",
                style = MaterialTheme.typography.labelMedium,
                color = Thali.textSecondary,
            )
        }
        CountUp(Days.total(entries).kcal, MaterialTheme.typography.titleLarge) { Amounts.kcal(it) }
        Text(" kcal", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
        if (onCopy != null) {
            // 2 dp: the button's 48 dp touch target adds 6 dp either side of its 36 dp bubble.
            Spacer(Modifier.width(2.dp))
            RoundButton(
                Icons.Rounded.ContentCopy, "Copy ${meal.label.lowercase()} to today", onCopy, Modifier.minimumInteractiveComponentSize(),
                size = 36.dp, tint = Thali.accentText, background = Thali.accentWash,
            )
        }
    }
}

/**
 * One logged food, as a row of its meal's grouped list: the amount in a badge, the name, the
 * grams, the kcal. Rounded only at the group's top and bottom. Tapped, it grows into its item
 * sheet ([open]: the sheet is up, so the row keeps its place but isn't drawn).
 */
@Composable
private fun EntryRow(
    e: LogEntry,
    first: Boolean,
    last: Boolean,
    open: Boolean,
    onTap: (LogEntry) -> Unit,
    onDelete: (LogEntry) -> Unit,
    modifier: Modifier = Modifier,
    /** Why the ticked health conditions would watch this food (chunk 45); empty draws the row as before. */
    marks: List<Mark> = emptyList(),
) {
    val big = Thali.shapes.radius(22.dp)
    val small = Thali.shapes.radius(6.dp)
    val shape = RoundedCornerShape(
        topStart = if (first) big else small, topEnd = if (first) big else small,
        bottomStart = if (last) big else small, bottomEnd = if (last) big else small,
    )
    val haptics = LocalHapticFeedback.current
    MorphSource(entryKey(e.id), hidden = open, shape = shape, modifier = modifier.padding(bottom = if (last) 0.dp else 2.dp)) { grows ->
        // Inside the morph: a row that comes back from its sheet starts unswiped.
        val swipe = rememberSwipeToDismissBoxState()
        val scope = rememberCoroutineScope()
        // A tick as the swipe crosses the point where letting go acts, either way.
        LaunchedEffect(swipe) {
            snapshotFlow { swipe.targetValue }.drop(1).collect { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
        }
        SwipeToDismissBox(
            swipe,
            backgroundContent = { SwipeBackground(swipe.dismissDirection, shape) },
            // Filled, not just clipped: shrinking back from the sheet, the bounds are taller than the row for a while.
            modifier = grows.clip(shape).background(Thali.surfaceRaised),
            onDismiss = { value ->
                when (value) {
                    // Right: the item sheet. The row slides back; nothing was removed.
                    SwipeToDismissBoxValue.StartToEnd -> { onTap(e); scope.launch { swipe.reset() } }
                    // Left: gone, with Undo on the snackbar. The row leaves with the list update.
                    SwipeToDismissBoxValue.EndToStart -> { haptics.performHapticFeedback(HapticFeedbackType.Confirm); onDelete(e) }
                    SwipeToDismissBoxValue.Settled -> Unit
                }
            },
        ) {
            // Grouped rows have no shadow or edge, except in the Outlined look, where everything does.
            val edge = if (Thali.look.cards == CardStyle.OUTLINED) BorderStroke(1.dp, Thali.surfaceEdge) else null
            // Swiping left deletes; screen readers get the same as an action on the row.
            val rowSemantics = Modifier.semantics {
                customActions = listOf(CustomAccessibilityAction("Delete") { onDelete(e); true })
            }
            Surface(shape = shape, color = Thali.surfaceRaised, contentColor = Thali.textPrimary, border = edge, modifier = Modifier.fillMaxWidth().springClick(role = null) { onTap(e) }.then(rowSemantics)) {
                // Read as one line, name first: "Dal tadka, 1 katori, 180 g, 180 kcal".
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = Thali.space(12.dp, 8.dp)).clearAndSetSemantics { contentDescription = spokenEntry(e, marks) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AmountBadge(e.quantity, e.unit)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(Amounts.foodLabel(e.foodName), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${Amounts.grams(e.grams)} g", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                        WatchTags(marks, Modifier.padding(top = 4.dp))
                    }
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 12.dp)) {
                        Text(Amounts.kcal(e.nutrients.kcal), style = MaterialTheme.typography.titleMedium)
                        Text("kcal", style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
                    }
                }
            }
        }
    }
}

/** A logged row as a screen reader says it: name, amount, grams (unless the amount is grams), kcal, then any watch tags. */
private fun spokenEntry(e: LogEntry, marks: List<Mark>): String {
    val amount = when {
        e.unit != "piece" -> Amounts.amount(e.quantity, e.unit)
        e.quantity == 1.0 -> "1 piece"
        else -> "${Amounts.quantity(e.quantity)} pieces"
    }
    val grams = if (e.unit == "gram") "" else ", ${Amounts.grams(e.grams)} g"
    val tags = marks.joinToString("") { ", ${it.label}" }
    return "${Amounts.foodLabel(e.foodName)}, $amount$grams, ${Amounts.kcal(e.nutrients.kcal)} kcal$tags"
}

/** The key a logged row and its sheet share. */
private fun entryKey(id: Long) = "entry-$id"

/**
 * Under a swiped row: saffron wash with "Edit" when swiping right, a quiet grey with "Delete" when
 * swiping left. No red (UI-PLAN): Undo is the safety net, not a warning colour.
 */
@Composable
private fun SwipeBackground(direction: SwipeToDismissBoxValue, shape: Shape) {
    val edit = direction == SwipeToDismissBoxValue.StartToEnd
    if (direction == SwipeToDismissBoxValue.Settled) return
    Row(
        Modifier.fillMaxSize().background(if (edit) Thali.accentWash else Thali.surfaceEdge, shape).padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (edit) Arrangement.Start else Arrangement.End,
    ) {
        val ink = if (edit) Thali.accentText else Thali.textPrimary
        if (edit) {
            Icon(Icons.Rounded.Edit, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
            Text("  Edit", style = MaterialTheme.typography.labelLarge, color = ink)
        } else {
            Text("Delete  ", style = MaterialTheme.typography.labelLarge, color = ink)
            Icon(Icons.Rounded.Delete, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
        }
    }
}

/** "2×" for counted things; "½" over "katori" for measures; "150" over "g" for weights. */
@Composable
private fun AmountBadge(quantity: Double, unit: String) {
    Box(
        Modifier.size(46.dp).background(Thali.accentWash, Thali.shapes.r(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val q = Amounts.quantity(quantity)
            if (unit == "piece") {
                Text("$q×", style = MaterialTheme.typography.titleMedium, color = Thali.accentText)
            } else {
                Text(q, style = MaterialTheme.typography.titleSmall, color = Thali.accentText, maxLines = 1)
                Text(
                    when (unit) { "gram" -> "g"; "millilitre" -> "ml"; else -> unit },
                    style = MaterialTheme.typography.labelSmall,
                    color = Thali.accentText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun rememberItemActions(vm: TodayViewModel): ItemActions = remember(vm) {
    object : ItemActions {
        override fun step(up: Boolean) = vm.sheetStep(up)
        override fun unit(unit: String) = vm.sheetUnit(unit)
        override fun pick(candidate: Candidate) = vm.sheetPick(candidate)
        override fun meal(meal: Meal) = vm.sheetMeal(meal)
        override fun size(unit: String, ml: Double) = vm.setSize(unit, ml)
        override fun searching(on: Boolean) = vm.setSearching(on)
        override fun delete() = vm.sheetDelete()
        override fun close() = vm.closeSheet()
        override suspend fun search(query: String) = vm.search(query)
        override fun create(form: LabelForm) = vm.createFood(form, vm::sheetPick)
        override suspend fun searchOnline(query: String) = vm.searchOnline(query)
        override suspend fun lookupBarcode(code: String) = vm.lookupBarcode(code)
    }
}

/** The sheets in their own window: a chip's item sheet and Add. A logged entry's is [EntrySheet]. */
@Composable
private fun SheetFor(sheet: Sheet, ui: TodayUi, vm: TodayViewModel, actions: ItemActions) {
    when (sheet) {
        is Sheet.OfDraft -> {
            val item = ui.draft.items.firstOrNull { it.key == sheet.key } ?: return
            ItemSheet(item, item.parsed.name, meal = null, searching = sheet.searching || item.food == null,
                deleteLabel = "Remove", actions = actions)
        }
        is Sheet.OfEntry -> Unit
        is Sheet.Add -> AddFoodSheet(sheet.recent, sheet.query, search = vm::search, onPick = vm::addFood, onRecent = vm::addRecent,
            onCreate = { form -> vm.createFood(form, vm::addFood) }, searchOnline = vm::searchOnline,
            lookupBarcode = vm::lookupBarcode, onClose = vm::closeSheet, startScan = sheet.scan)
    }
}

/**
 * A logged entry's item sheet, grown out of its row and shrunk back into it. Drawn above the whole
 * app. The last entry shown is kept after closing, so there's a sheet to shrink back.
 */
@Composable
private fun EntrySheet(sheet: Sheet.OfEntry?, actions: ItemActions) {
    val last = remember { arrayOfNulls<Sheet.OfEntry>(1) }
    if (sheet != null) last[0] = sheet
    val shown = last[0] ?: return
    InOverlay((sheet != null) to shown) { (open, s) ->
        MorphSheet(open = open, key = entryKey(s.entry.id), onClose = actions::close) {
            ItemSheetBody(s.item, s.entry.foodName, s.entry.meal, s.searching, deleteLabel = "Delete", actions = actions, saved = s.entry.nutrients)
        }
    }
}

@Composable
internal fun TargetDialog(current: Int, onDone: (Int?) -> Unit) {
    var text by remember { mutableStateOf(current.toString()) }
    val value = text.toIntOrNull()?.takeIf { it in Settings.TARGET_RANGE }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        containerColor = Thali.surfaceRaised,
        title = { Text("Daily target") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(4) },
                suffix = { Text("kcal") },
                singleLine = true,
                isError = value == null,
                supportingText = {
                    // Invalid: the range in the error colour (the accent text, never red), not grey.
                    Text("${Settings.TARGET_RANGE.first}–${Settings.TARGET_RANGE.last}", color = if (value == null) Thali.error else Thali.textSecondary)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = { TextButton(onClick = { onDone(value) }, enabled = value != null) { Text("Set") } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel", color = Thali.textSecondary) } },
    )
}
