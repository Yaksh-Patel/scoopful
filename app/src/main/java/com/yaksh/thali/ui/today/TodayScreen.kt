package com.yaksh.thali.ui.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yaksh.thali.Settings
import com.yaksh.thali.food.Candidate
import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.LogEntry
import com.yaksh.thali.log.Meal
import com.yaksh.thali.parse.ParserAvailability
import com.yaksh.thali.ui.MacroStrip
import com.yaksh.thali.ui.ThaliIcons
import com.yaksh.thali.ui.item.AddFoodSheet
import com.yaksh.thali.ui.item.ItemActions
import com.yaksh.thali.ui.item.ItemSheet
import com.yaksh.thali.ui.theme.Thali
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * A day's log with the input bar. [onBack]: a past day opened from the calendar. [onSettings]: the
 * gear in the header, on today only.
 */
@Composable
fun TodayScreen(vm: TodayViewModel, onBack: (() -> Unit)? = null, onSettings: (() -> Unit)? = null) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var editingTarget by remember { mutableStateOf(false) }

    LifecycleResumeEffect(vm) {
        vm.onResume()
        onPauseOrDispose { }
    }
    LaunchedEffect(vm) {
        vm.events.collect { e ->
            when (e) {
                is TodayEvent.Saved -> {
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
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (onBack != null) {
                Row(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = 8.dp, top = 4.dp)) {
                    IconButton(onClick = onBack) { Icon(ThaliIcons.Back, contentDescription = "Back to calendar") }
                }
            }
        },
        bottomBar = {
            Column(Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))) {
                AnimatedVisibility(
                    visible = !ui.draft.isEmpty,
                    enter = expandVertically(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) + fadeIn(),
                    exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(),
                ) {
                    ConfirmationStrip(ui.draft, actions)
                }
                ui.message?.let {
                    Text(
                        it,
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
            parserReady = ui.parser == null || ui.parser == ParserAvailability.Ready,
        )
    }

    ui.sheet?.let { sheet -> SheetFor(sheet, ui, vm) }

    if (editingTarget) {
        TargetDialog(ui.targetKcal, onDone = { t -> t?.let(vm::setTarget); editingTarget = false })
    }
}

/** One day's log: total against target, macros, entries by meal. Today and past days alike. */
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
    /** False: typing searches the food list, so the empty day says that instead. */
    parserReady: Boolean = true,
) {
    val total = remember(entries) { Days.total(entries) }
    val meals = remember(entries) { Days.byMeal(entries) }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp, end = 20.dp,
            top = contentPadding.calculateTopPadding() + 16.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") { DayHeader(day, total, targetKcal, onTargetTap, onSettings) }
        if (entries.isEmpty()) {
            item(key = "empty") { EmptyDay(parserReady) }
        }
        meals.forEach { (meal, items) ->
            item(key = meal) { MealCard(meal, items, onEntryTap) }
        }
    }
}

@Composable
private fun DayHeader(day: LocalDate, total: Nutrients, targetKcal: Int, onTargetTap: (() -> Unit)?, onSettings: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(dayLabel(day), style = MaterialTheme.typography.labelLarge, color = Thali.textSecondary, modifier = Modifier.weight(1f))
            // Laid out icon-high so the label doesn't move; Material still gives it a 48 dp touch
            // target. Offset so the glyph lines up with the content edge.
            if (onSettings != null) {
                IconButton(onClick = onSettings, modifier = Modifier.offset(x = 8.dp).height(24.dp)) {
                    Icon(ThaliIcons.Settings, contentDescription = "Settings", tint = Thali.textSecondary)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        // The only large type on the screen (UI-PLAN).
        Text(Amounts.kcal(total.kcal), style = MaterialTheme.typography.displayLarge)
        Text(
            "of ${Amounts.kcal(targetKcal.toDouble())} kcal",
            style = MaterialTheme.typography.bodyMedium,
            color = Thali.textSecondary,
            modifier = (if (onTargetTap != null) Modifier.clickable(onClick = onTargetTap) else Modifier).padding(vertical = 4.dp),
        )
        Spacer(Modifier.height(10.dp))
        // Accent only, no red past the target: a quiet day is dimmer, not a failure (UI-PLAN).
        LinearProgressIndicator(
            progress = { (total.kcal / targetKcal).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(4.dp),
            color = Thali.accent,
            trackColor = Thali.surfaceEdge,
            drawStopIndicator = {},
        )
        Spacer(Modifier.height(14.dp))
        MacroStrip(total)
    }
}

@Composable
private fun MealCard(meal: Meal, entries: List<LogEntry>, onTap: (LogEntry) -> Unit) {
    Column {
        Row(Modifier.padding(start = 4.dp, bottom = 6.dp)) {
            Text(meal.label, style = MaterialTheme.typography.labelLarge, color = Thali.textSecondary, modifier = Modifier.weight(1f))
            Text(
                "${Amounts.kcal(Days.total(entries).kcal)} kcal",
                style = MaterialTheme.typography.labelLarge,
                color = Thali.textSecondary,
                modifier = Modifier.padding(end = 4.dp),
            )
        }
        Surface(color = Thali.surfaceRaised, contentColor = Thali.textPrimary, shape = RoundedCornerShape(16.dp)) {
            Column {
                entries.forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Thali.surfaceEdge)
                    EntryRow(e, onTap)
                }
            }
        }
    }
}

@Composable
private fun EntryRow(e: LogEntry, onTap: (LogEntry) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onTap(e) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(Amounts.label(e.quantity, e.unit, e.foodName), style = MaterialTheme.typography.bodyLarge)
            Text("${Amounts.grams(e.grams)} g", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
        }
        Text(Amounts.kcal(e.nutrients.kcal), style = MaterialTheme.typography.bodyLarge)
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
private fun EmptyDay(parserReady: Boolean) {
    Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
        Text(
            if (parserReady) "Nothing logged yet.\nTry “2 roti, dal tadka, chai without sugar”."
            else "Nothing logged yet.\nType a food to find it in the food list.",
            style = MaterialTheme.typography.bodyMedium,
            color = Thali.textSecondary,
            textAlign = TextAlign.Center,
        )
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

private fun dayLabel(day: LocalDate): String {
    val today = Days.logDay(java.time.LocalDateTime.now())
    val date = day.format(DateTimeFormatter.ofPattern("EEE d MMM"))
    return when (day) {
        today -> "Today · $date"
        today.minusDays(1) -> "Yesterday · $date"
        else -> date
    }
}
