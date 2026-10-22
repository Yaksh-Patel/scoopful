package com.yaksh.thali.ui.item

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.yaksh.thali.Settings
import com.yaksh.thali.food.Candidate
import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.food.MyFood
import com.yaksh.thali.food.Portions
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.log.DraftItem
import com.yaksh.thali.log.Meal
import com.yaksh.thali.log.RecentFood
import com.yaksh.thali.online.OnlineSearch
import com.yaksh.thali.ui.Choice
import com.yaksh.thali.ui.myfoods.MyFoodForm
import com.yaksh.thali.ui.theme.Thali
import kotlinx.coroutines.delay

/** What the item sheet can do. Every change applies at once; there's no separate save. */
interface ItemActions {
    fun step(up: Boolean)
    fun unit(unit: String)
    fun pick(candidate: Candidate)
    fun meal(meal: Meal)
    fun size(unit: String, ml: Double)
    fun searching(on: Boolean)
    fun delete()
    fun close()
    suspend fun search(query: String): List<Candidate>

    /** "Not in the list? Add it" (or a product from Open Food Facts): save the user's own food and pick it. */
    fun create(form: LabelForm)

    /** "Search Open Food Facts": a button, never as-you-type (10 searches a minute). */
    suspend fun searchOnline(query: String): OnlineSearch
}

/**
 * The item sheet (UI-PLAN screen 4): amount stepper, unit picker with real sizes, the user's own
 * katori/bowl, "Not this dish?" search, meal (saved entries only), delete.
 *
 * [item] null = still loading (or its food left the database, in which case [searching] is on).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemSheet(
    item: DraftItem?,
    /** Shown while [item] loads or when its food is gone. */
    name: String,
    /** Null for a chip that isn't saved yet: it has no meal. */
    meal: Meal?,
    searching: Boolean,
    deleteLabel: String,
    actions: ItemActions,
) {
    ModalBottomSheet(
        onDismissRequest = actions::close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Thali.surfaceRaised,
        contentColor = Thali.textPrimary,
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            when {
                searching -> SearchOrCreate(item?.parsed?.name ?: name, onCreate = actions::create, searchOnline = actions::searchOnline) { typed, create, online ->
                    FoodSearch(
                        initial = typed,
                        search = actions::search,
                        onPick = actions::pick,
                        onCancel = if (item?.food != null) ({ actions.searching(false) }) else null,
                        onDelete = actions::delete,
                        deleteLabel = deleteLabel,
                        onCreate = create,
                        onOnline = online,
                    )
                }
                item == null -> CircularProgressIndicator(Modifier.padding(24.dp).align(Alignment.CenterHorizontally), color = Thali.accent)
                else -> Editor(item, meal, deleteLabel, actions)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Editor(item: DraftItem, meal: Meal?, deleteLabel: String, actions: ItemActions) {
    val food = item.food ?: return
    val est = item.estimate
    var sizing by remember { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.Top) {
        Text(Amounts.foodLabel(food.name), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (est != null) Text("${Amounts.kcal(est.nutrients.kcal)} kcal", style = MaterialTheme.typography.titleLarge)
    }
    Text(
        est?.let {
            val n = it.nutrients
            "${Amounts.grams(it.grams)} g · protein ${Amounts.grams(n.proteinG)} g · carbs ${Amounts.grams(n.carbG)} g · fat ${Amounts.grams(n.fatG)} g"
        } ?: "How much is 1 ${item.unit}? Pick a measure below.",
        style = MaterialTheme.typography.labelMedium,
        color = if (est == null) Thali.accentText else Thali.textSecondary,
        modifier = Modifier.padding(top = 4.dp),
    )
    if (!item.parsed.name.equals(food.name, ignoreCase = true)) {
        Text("You said “${item.parsed.name}”", style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
    }

    Section("Amount")
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton("−", enabled = est != null) { actions.step(up = false) }
        Text(
            Amounts.measure(item.quantity, item.unit),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        StepButton("+", enabled = est != null) { actions.step(up = true) }
    }

    Section("Measure")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item.units().forEach { u ->
            Choice(
                selected = u == item.unit,
                label = if (u == "gram") "grams" else u,
                note = unitNote(item, u),
                onClick = { actions.unit(u) },
            )
        }
    }
    if (item.unit in Portions.HOUSEHOLD_CONTAINERS) {
        val ml = item.sizes.getValue(item.unit)
        Text(
            if (sizing) "How big is your ${item.unit}?" else "Your ${item.unit} is ${Amounts.grams(ml)} ml · change",
            style = MaterialTheme.typography.labelMedium,
            color = Thali.accentText,
            modifier = Modifier.padding(top = 10.dp).clickable { sizing = !sizing }.padding(vertical = 6.dp),
        )
        if (sizing) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Settings.SIZE_CHOICES.getValue(item.unit).zip(listOf("Small", "Medium", "Large")).forEach { (choice, label) ->
                    Choice(selected = choice == ml, label = label, note = "${Amounts.grams(choice)} ml") {
                        actions.size(item.unit, choice)
                        sizing = false
                    }
                }
            }
        }
    }

    if (meal != null) {
        Section("Meal")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Meal.entries.forEach { m -> Choice(selected = m == meal, label = m.label, note = null) { actions.meal(m) } }
        }
    }

    Spacer(Modifier.padding(top = 12.dp))
    HorizontalDivider(color = Thali.surfaceEdge)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { actions.searching(true) }) { Text("Not this dish?", color = Thali.accentText) }
        TextButton(onClick = actions::delete) { Text(deleteLabel, color = Thali.textSecondary) }
        Spacer(Modifier.weight(1f))
        Button(onClick = actions::close, colors = Thali.buttonColors()) { Text("Done") }
    }
}

private fun unitNote(item: DraftItem, u: String): String? {
    if (u == "gram") return null
    val g = item.gramsPerUnit(u) ?: return null
    return if (u in Portions.HOUSEHOLD_CONTAINERS) "${Amounts.grams(g)} ml" else "${Amounts.grams(g)} g"
}

/**
 * Search the food list to add an item (the input bar's search icon). With nothing typed it lists
 * the user's usual foods: tapping one adds it in its usual amount. Works without the parser.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFoodSheet(
    /** Null while loading. */
    recent: List<RecentFood>?,
    /** Already typed (a sentence the parser couldn't take); usually empty. */
    query: String,
    search: suspend (String) -> List<Candidate>,
    onPick: (Candidate) -> Unit,
    onRecent: (RecentFood) -> Unit,
    onCreate: (LabelForm) -> Unit,
    searchOnline: suspend (String) -> OnlineSearch,
    onClose: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Thali.surfaceRaised,
        contentColor = Thali.textPrimary,
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            SearchOrCreate(query, onCreate, searchOnline) { typed, create, online ->
                FoodSearch(
                    initial = typed, search = search, onPick = onPick, onCancel = null,
                    onDelete = onClose, deleteLabel = "Cancel", title = "Add a food",
                    recent = recent ?: emptyList(), loadingRecent = recent == null, onRecent = onRecent,
                    onCreate = create, onOnline = online,
                )
            }
        }
    }
}

/**
 * A search that can turn into the "add a food" form or Open Food Facts results, in the same sheet.
 * The form starts with what was in the search box, or with the picked product's numbers. Back
 * steps back one view (form → results → search), keeping what was typed and what was found.
 */
@Composable
private fun SearchOrCreate(
    initial: String,
    onCreate: (LabelForm) -> Unit,
    searchOnline: suspend (String) -> OnlineSearch,
    /** The search, given what to show in its box, what "Add it" does and what "Search Open Food Facts" does. */
    search: @Composable (query: String, create: (String) -> Unit, online: (String) -> Unit) -> Unit,
) {
    var query by remember { mutableStateOf(initial) }
    var form by remember { mutableStateOf<LabelForm?>(null) }
    /** What was sent to Open Food Facts, while its results are showing. */
    var onlineQuery by remember { mutableStateOf<String?>(null) }
    /** The last answer and its query. Kept across Back, so returning costs no second search. */
    var online by remember { mutableStateOf<Pair<String, OnlineSearch>?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val f = form
    val q = onlineQuery
    when {
        f != null -> MyFoodForm(
            initial = f,
            title = if (MyFood.sourceLink(f.source) != null) "Check and save" else "Add your own food",
            onSave = onCreate,
            onCancel = { form = null },
        )
        q != null -> {
            LaunchedEffect(q, attempt) {
                if (online?.let { it.first == q && it.second is OnlineSearch.Found } == true) return@LaunchedEffect
                online = null
                online = q to searchOnline(q)
            }
            OnlineResults(
                query = q,
                result = online?.takeIf { it.first == q }?.second,
                onPick = { form = it.toForm() },
                onRetry = { attempt++ },
                onBack = { onlineQuery = null },
            )
        }
        else -> search(
            query,
            { typed -> query = typed; form = LabelForm(name = typed.trim().replaceFirstChar(Char::uppercase)) },
            { typed -> query = typed; onlineQuery = typed.trim() },
        )
    }
}

/**
 * Search box + results. Opens with what the user said, so the alternatives are already listed.
 * With [onRecent], an empty query lists [recent] instead.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FoodSearch(
    initial: String,
    search: suspend (String) -> List<Candidate>,
    onPick: (Candidate) -> Unit,
    onCancel: (() -> Unit)?,
    onDelete: () -> Unit,
    deleteLabel: String,
    title: String = "Which food?",
    recent: List<RecentFood> = emptyList(),
    loadingRecent: Boolean = false,
    onRecent: ((RecentFood) -> Unit)? = null,
    /** "Not in the list? Add it", with what's typed. */
    onCreate: ((String) -> Unit)? = null,
    /** "Search Open Food Facts", with what's typed. */
    onOnline: ((String) -> Unit)? = null,
) {
    var query by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    var results by remember { mutableStateOf<List<Candidate>?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(query.text) {
        delay(150) // typing debounce; the search itself is in-memory
        results = search(query.text)
    }
    // The keyboard would cover the usual foods, so it only opens by itself when there are none.
    LaunchedEffect(loadingRecent) {
        if (onRecent == null || initial.isNotBlank() || (!loadingRecent && recent.isEmpty())) focus.requestFocus()
    }

    Text(title, style = MaterialTheme.typography.titleLarge)
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        singleLine = true,
        placeholder = { Text("Search the food list") },
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).focusRequester(focus),
    )
    // Under the box, not the results: with the keyboard up, the end of the list is hidden.
    FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        onCreate?.let { create -> Link("Not in the list? Add it") { create(query.text) } }
        // A button, not as-you-type: Open Food Facts allows 10 searches a minute.
        if (onOnline != null && query.text.isNotBlank()) Link("Search Open Food Facts") { onOnline(query.text) }
    }
    val list = results
    when {
        onRecent != null && query.text.isBlank() -> when {
            loadingRecent -> Unit
            recent.isEmpty() -> Text(
                "Type a food name. Foods you log often will be listed here.",
                style = MaterialTheme.typography.bodyMedium,
                color = Thali.textSecondary,
                modifier = Modifier.padding(vertical = 16.dp),
            )
            else -> {
                Text(
                    "Your usual foods",
                    style = MaterialTheme.typography.labelLarge,
                    color = Thali.textSecondary,
                    modifier = Modifier.padding(top = 16.dp),
                )
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(recent, key = { it.code }) { r ->
                        Column(Modifier.fillMaxWidth().clickable { onRecent(r) }.padding(vertical = 10.dp)) {
                            Text(r.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                Amounts.measure(r.quantity, r.unit),
                                style = MaterialTheme.typography.labelMedium,
                                color = Thali.textSecondary,
                            )
                        }
                    }
                }
            }
        }
        list == null -> Unit
        list.isEmpty() -> Text(
            if (query.text.isBlank()) "Type a food name." else "Nothing called “${query.text.trim()}” in the food list.",
            style = MaterialTheme.typography.bodyMedium,
            color = Thali.textSecondary,
            modifier = Modifier.padding(vertical = 16.dp),
        )
        else -> LazyColumn(Modifier.heightIn(max = 360.dp).padding(top = 8.dp)) {
            items(list, key = { it.code }) { c ->
                Row(Modifier.fillMaxWidth().clickable { onPick(c) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Amounts.foodLabel(c.name), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (MyFood.isMine(c.code)) Text("Your food", style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        TextButton(onClick = onDelete) { Text(deleteLabel, color = Thali.textSecondary) }
        Spacer(Modifier.weight(1f))
        onCancel?.let { TextButton(onClick = it) { Text("Back") } }
    }
}

@Composable
private fun Link(text: String, onClick: () -> Unit) = Text(
    text,
    style = MaterialTheme.typography.labelLarge,
    color = Thali.accentText,
    modifier = Modifier.clickable(onClick = onClick).padding(vertical = 8.dp),
)

@Composable
private fun Section(title: String) = Text(
    title,
    style = MaterialTheme.typography.labelLarge,
    color = Thali.textSecondary,
    modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
)

@Composable
private fun StepButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = Thali.surfaceEdge,
        modifier = Modifier.size(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.headlineSmall, color = if (enabled) Thali.textPrimary else Thali.textSecondary)
        }
    }
}
