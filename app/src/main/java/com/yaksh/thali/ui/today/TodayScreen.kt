package com.yaksh.thali.ui.today

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.NightsStay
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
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
import com.yaksh.thali.log.Amounts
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
import com.yaksh.thali.ui.springClick
import com.yaksh.thali.ui.theme.Thali
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * A day's log with the input bar. [onBack]: a past day opened from History. [onSettings]: the
 * gear in the header, on today only.
 */
@Composable
fun TodayScreen(vm: TodayViewModel, onBack: (() -> Unit)? = null, onSettings: (() -> Unit)? = null) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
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
            }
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
                    shape = RoundedCornerShape(16.dp),
                    containerColor = Thali.textPrimary,
                    contentColor = Thali.surface,
                    actionColor = Thali.accentFill,
                )
            }
        },
        bottomBar = {
            Column(Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))) {
                AnimatedVisibility(
                    visible = !ui.draft.isEmpty || ui.parsing,
                    enter = expandVertically(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) + fadeIn(),
                    exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(),
                ) {
                    ConfirmationStrip(ui.draft, ui.parsing, ui.readBy, actions)
                }
                AnimatedVisibility(visible = ui.message != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    Text(
                        ui.message.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Thali.textSecondary,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 10.dp),
                    )
                }
                InputBar(
                    text = ui.input,
                    parsing = ui.parsing,
                    parser = ui.parser,
                    onText = vm::onInput,
                    onSubmit = vm::submit,
                    onMessage = vm::showMessage,
                    onSearch = { vm.openAdd() },
                )
            }
        },
    ) { padding ->
        DayLog(
            day = ui.day,
            entries = entries,
            targetKcal = ui.targetKcal,
            // Only today's target is editable: a past day shows the one it had.
            onTargetTap = if (onBack == null) ({ editingTarget = true }) else null,
            onEntryTap = vm::openEntry,
            contentPadding = padding,
            onSettings = onSettings,
            onBack = onBack,
            parserReady = ui.parser == null || ui.parser == ParserAvailability.Ready,
            onSuggestion = vm::onInput,
        )
    }

    ui.sheet?.let { sheet -> SheetFor(sheet, ui, vm) }

    if (editingTarget) {
        TargetDialog(ui.targetKcal, onDone = { t -> t?.let(vm::setTarget); editingTarget = false })
    }
}

/**
 * One day's log: a greeting, the day at a glance, then each meal as a grouped list. Every row is
 * its own lazy item, so adding, moving or deleting one animates in place. Today and past days alike.
 */
@Composable
fun DayLog(
    day: LocalDate,
    entries: List<LogEntry>,
    targetKcal: Int,
    onTargetTap: (() -> Unit)?,
    onEntryTap: (LogEntry) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onSettings: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    /** False: typing searches the food list, so the empty day says that instead. */
    parserReady: Boolean = true,
    onSuggestion: (String) -> Unit = {},
) {
    val total = remember(entries) { Days.total(entries) }
    val meals = remember(entries) { Days.byMeal(entries) }
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(modifier.fillMaxSize().glow(Thali.accent, if (Thali.dark) 0.16f else 0.22f)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp,
                top = statusBar + 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 20.dp,
            ),
        ) {
            item(key = "header") { Greeting(day, onSettings, onBack) }
            item(key = "hero") { DayHero(total, targetKcal, onTargetTap, Modifier.padding(top = 18.dp).animateItem()) }
            if (entries.isEmpty()) {
                item(key = "empty") { EmptyPlate(parserReady, onSuggestion, Modifier.padding(top = 24.dp).animateItem()) }
            }
            meals.forEach { (meal, items) ->
                item(key = "meal-$meal") { MealHeader(meal, items, Modifier.padding(top = 22.dp).animateItem()) }
                itemsIndexed(items, key = { _, e -> "entry-${e.id}" }) { i, e ->
                    EntryRow(e, first = i == 0, last = i == items.lastIndex, onTap = onEntryTap, modifier = Modifier.animateItem())
                }
            }
        }
        // A scrim under the status bar, so the list doesn't scroll into the clock.
        Box(
            Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
                .background(Brush.verticalGradient(listOf(Thali.surface, Thali.surface.copy(alpha = 0.85f)))),
        )
    }
}

@Composable
private fun Greeting(day: LocalDate, onSettings: (() -> Unit)?, onBack: (() -> Unit)?) {
    val today = Days.logDay(LocalDateTime.now())
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back to History", onBack)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                if (day == today) greeting(LocalDateTime.now().hour) else relativeDay(day, today),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                day.format(DateTimeFormatter.ofPattern(if (day == today) "EEEE, d MMMM" else "EEEE, yyyy")),
                style = MaterialTheme.typography.bodyMedium,
                color = Thali.textSecondary,
            )
        }
        if (onSettings != null) RoundButton(Icons.Rounded.Settings, "Settings", onSettings, tint = Thali.textSecondary)
    }
}

private fun greeting(hour: Int) = when (hour) {
    in 4..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}

private fun relativeDay(day: LocalDate, today: LocalDate) = when (day) {
    today.minusDays(1) -> "Yesterday"
    else -> day.format(DateTimeFormatter.ofPattern("d MMMM"))
}

private val Meal.icon: ImageVector
    get() = when (this) {
        Meal.MORNING -> Icons.Rounded.WbTwilight
        Meal.AFTERNOON -> Icons.Rounded.WbSunny
        Meal.EVENING -> Icons.Rounded.NightsStay
    }

@Composable
private fun MealHeader(meal: Meal, entries: List<LogEntry>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBubble(meal.icon, size = 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(meal.label, style = MaterialTheme.typography.titleLarge)
            Text(
                "${entries.size} ${if (entries.size == 1) "item" else "items"}",
                style = MaterialTheme.typography.labelMedium,
                color = Thali.textSecondary,
            )
        }
        CountUp(Days.total(entries).kcal, MaterialTheme.typography.titleLarge) { Amounts.kcal(it) }
        Text(" kcal", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
    }
}

/**
 * One logged food, as a row of its meal's grouped list: the amount in a badge, the name, the
 * grams, the kcal. Rounded only at the group's top and bottom.
 */
@Composable
private fun EntryRow(e: LogEntry, first: Boolean, last: Boolean, onTap: (LogEntry) -> Unit, modifier: Modifier = Modifier) {
    val big = 22.dp
    val small = 6.dp
    val shape = RoundedCornerShape(
        topStart = if (first) big else small, topEnd = if (first) big else small,
        bottomStart = if (last) big else small, bottomEnd = if (last) big else small,
    )
    Column(modifier.padding(bottom = if (last) 0.dp else 2.dp)) {
        Surface(shape = shape, color = Thali.surfaceRaised, contentColor = Thali.textPrimary, modifier = Modifier.fillMaxWidth().springClick(role = null) { onTap(e) }) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                AmountBadge(e.quantity, e.unit)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(Amounts.foodLabel(e.foodName), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${Amounts.grams(e.grams)} g", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                }
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 12.dp)) {
                    Text(Amounts.kcal(e.nutrients.kcal), style = MaterialTheme.typography.titleMedium)
                    Text("kcal", style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
                }
            }
        }
    }
}

/** "2×" for counted things; "½" over "katori" for measures; "150" over "g" for weights. */
@Composable
private fun AmountBadge(quantity: Double, unit: String) {
    Box(
        Modifier.size(46.dp).background(Thali.accentWash, RoundedCornerShape(14.dp)),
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

/** The item sheet for whatever it's open on: a chip (edits the draft) or a saved entry (edits the log). */
@Composable
private fun SheetFor(sheet: Sheet, ui: TodayUi, vm: TodayViewModel) {
    val actions = remember(vm) {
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
    when (sheet) {
        is Sheet.OfDraft -> {
            val item = ui.draft.items.firstOrNull { it.key == sheet.key } ?: return
            ItemSheet(item, item.parsed.name, meal = null, searching = sheet.searching || item.food == null,
                deleteLabel = "Remove", actions = actions)
        }
        is Sheet.OfEntry -> ItemSheet(sheet.item, sheet.entry.foodName, sheet.entry.meal, sheet.searching,
            deleteLabel = "Delete", actions = actions)
        is Sheet.Add -> AddFoodSheet(sheet.recent, sheet.query, search = vm::search, onPick = vm::addFood, onRecent = vm::addRecent,
            onCreate = { form -> vm.createFood(form, vm::addFood) }, searchOnline = vm::searchOnline,
            lookupBarcode = vm::lookupBarcode, onClose = vm::closeSheet)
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
                    Text("${Settings.TARGET_RANGE.first}–${Settings.TARGET_RANGE.last}", color = Thali.textSecondary)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = { TextButton(onClick = { onDone(value) }, enabled = value != null) { Text("Set") } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel", color = Thali.textSecondary) } },
    )
}
