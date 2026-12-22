package com.yaksh.thali.ui.item

import com.yaksh.thali.ui.ThaliButton
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yaksh.thali.food.Candidate
import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.food.MyFood
import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.food.Portions
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.log.DraftItem
import com.yaksh.thali.log.Meal
import com.yaksh.thali.log.RecentFood
import com.yaksh.thali.online.BarcodeLookup
import com.yaksh.thali.online.OnlineSearch
import com.yaksh.thali.scan.BarcodeScanner
import com.yaksh.thali.ui.Choice
import com.yaksh.thali.ui.CountUp
import com.yaksh.thali.ui.RoundButton
import com.yaksh.thali.ui.ThaliIcons
import com.yaksh.thali.ui.myfoods.MyFoodForm
import com.yaksh.thali.ui.portions.VesselSlider
import com.yaksh.thali.ui.theme.Thali
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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

    /** "Search online" (Open Food Facts and USDA): a button, never as-you-type (10 searches a minute). */
    suspend fun searchOnline(query: String): OnlineSearch

    /** A scanned barcode: the user's own food if saved from it before, else Open Food Facts. */
    suspend fun lookupBarcode(code: String): BarcodeLookup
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
            ItemSheetBody(item, name, meal, searching, deleteLabel, actions)
        }
    }
}

/**
 * What's in the item sheet, whichever container holds it: [ItemSheet] for a chip, a [com.yaksh.thali.ui.MorphSheet]
 * grown out of a logged row.
 */
@Composable
fun ColumnScope.ItemSheetBody(
    item: DraftItem?,
    name: String,
    meal: Meal?,
    searching: Boolean,
    deleteLabel: String,
    actions: ItemActions,
    /** A saved entry's own numbers: its fibre and cholesterol are shown as logged ("–" from before chunk 28). */
    saved: Nutrients? = null,
) {
    when {
        searching -> SearchOrCreate(
            item?.parsed?.name ?: name,
            onCreate = actions::create,
            onPick = actions::pick,
            searchOnline = actions::searchOnline,
            lookupBarcode = actions::lookupBarcode,
        ) { hooks ->
            FoodSearch(
                hooks = hooks,
                search = actions::search,
                onPick = actions::pick,
                onCancel = if (item?.food != null) ({ actions.searching(false) }) else null,
                onDelete = actions::delete,
                deleteLabel = deleteLabel,
            )
        }
        item == null -> CircularProgressIndicator(
            Modifier.padding(24.dp).align(Alignment.CenterHorizontally).semantics { contentDescription = "Loading" },
            color = Thali.accent,
        )
        else -> Editor(item, meal, deleteLabel, actions, saved)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Editor(item: DraftItem, meal: Meal?, deleteLabel: String, actions: ItemActions, saved: Nutrients?) {
    val food = item.food ?: return
    val est = item.estimate
    var sizing by remember { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.Top) {
        Text(Amounts.foodLabel(food.name), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f).semantics { heading() })
        if (est != null) {
            // Read as the final figure, not the count-up's frames.
            val kcal = "${Amounts.kcal(est.nutrients.kcal)} kcal"
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.padding(start = 12.dp).clearAndSetSemantics { contentDescription = kcal },
            ) {
                CountUp(est.nutrients.kcal, MaterialTheme.typography.headlineMedium) { Amounts.kcal(it) }
                Text("kcal", style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
            }
        }
    }
    Text(
        est?.let {
            val n = it.nutrients
            "${Amounts.grams(it.grams)} g · protein ${Amounts.grams(n.proteinG)} g · carbs ${Amounts.grams(n.carbG)} g · fat ${Amounts.grams(n.fatG)} g"
        } ?: "How much is 1 ${item.unit}? Pick a measure below.",
        style = MaterialTheme.typography.labelMedium,
        color = if (est == null) Thali.accentText else Thali.textSecondary,
        modifier = Modifier.padding(top = 4.dp).then(
            if (est == null) Modifier
            else Modifier.semantics {
                val n = est.nutrients
                contentDescription = "${Amounts.grams(est.grams)} grams. Protein ${Amounts.grams(n.proteinG)} grams, " +
                    "carbs ${Amounts.grams(n.carbG)} grams, fat ${Amounts.grams(n.fatG)} grams"
            },
        ),
    )
    if (est != null) {
        val n = saved ?: est.nutrients
        Text(
            "fibre ${Amounts.fibre(n.fibreG)} · cholesterol ${Amounts.cholesterol(n.cholesterolMg)}",
            style = MaterialTheme.typography.labelMedium,
            color = Thali.textSecondary,
            modifier = Modifier.semantics {
                val fibre = n.fibreG?.let { "${if (it < 0.05) "0" else Amounts.grams(it)} grams" } ?: "not known"
                val cholesterol = n.cholesterolMg?.let { "${Amounts.mg(it)} milligrams" } ?: "not known"
                contentDescription = "Fibre $fibre, cholesterol $cholesterol"
            },
        )
    }
    if (!item.parsed.name.equals(food.name, ignoreCase = true)) {
        Text("You said “${item.parsed.name}”", style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
    }

    Section("Amount")
    Row(
        Modifier.fillMaxWidth().background(Thali.surfaceEdge.copy(alpha = 0.5f), Thali.shapes.pill).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton(Icons.Rounded.Remove, "Less", { actions.step(up = false) }, size = 52.dp, background = Thali.surfaceRaised, enabled = est != null)
        AnimatedContent(
            item.quantity to item.unit,
            transitionSpec = {
                val up = targetState.first > initialState.first
                (slideInVertically { if (up) it else -it } + fadeIn()) togetherWith (slideOutVertically { if (up) -it else it } + fadeOut())
            },
            // One node that says the new amount after −/+, not the two texts mid-slide.
            modifier = Modifier.weight(1f).clearAndSetSemantics {
                contentDescription = amountText(item.quantity, item.unit)
                liveRegion = LiveRegionMode.Polite
            },
            contentAlignment = Alignment.Center,
            label = "amount",
        ) { (q, u) ->
            Text(amountText(q, u), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        RoundButton(Icons.Rounded.Add, "More", { actions.step(up = true) }, size = 52.dp, background = Thali.accentFill, tint = Thali.onAccentFill, enabled = est != null)
    }

    Section("Measure")
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            // 48 dp to tap; the text sits where it did (16 dp above it, as 10 + 6 before).
            modifier = Modifier
                .clickable(onClickLabel = if (sizing) "hide the slider" else "change the size", role = Role.Button) { sizing = !sizing }
                .padding(vertical = 16.dp),
        )
        if (sizing) VesselSlider(item.unit, ml, { actions.size(item.unit, it) }, Modifier.padding(top = 4.dp), drawingHeight = 88.dp, showName = false)
    }

    if (meal != null) {
        Section("Meal")
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Meal.entries.forEach { m -> Choice(selected = m == meal, label = m.label, note = null) { actions.meal(m) } }
        }
    }

    Spacer(Modifier.padding(top = 12.dp))
    HorizontalDivider(color = Thali.surfaceEdge)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { actions.searching(true) }) { Text("Not this dish?", color = Thali.accentText) }
        TextButton(onClick = actions::delete) { Text(deleteLabel, color = Thali.textSecondary) }
        Spacer(Modifier.weight(1f))
        ThaliButton(onClick = actions::close) { Text("Done") }
    }
}

/** "2 katori", "3 pieces": what the amount stepper shows and says. */
private fun amountText(q: Double, u: String): String =
    if (u == "piece" && q != 1.0) "${Amounts.quantity(q)} pieces" else Amounts.measure(q, u)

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
    lookupBarcode: suspend (String) -> BarcodeLookup,
    onClose: () -> Unit,
    /** Opened from the add hub's Scan: the scanner starts at once, the search is behind it. */
    startScan: Boolean = false,
) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Thali.surfaceRaised,
        contentColor = Thali.textPrimary,
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            SearchOrCreate(query, onCreate, onPick, searchOnline, lookupBarcode, startScan) { hooks ->
                FoodSearch(
                    hooks = hooks, search = search, onPick = onPick, onCancel = null,
                    onDelete = onClose, deleteLabel = "Cancel", title = "Add a food",
                    recent = recent ?: emptyList(), loadingRecent = recent == null, onRecent = onRecent,
                )
            }
        }
    }
}

/** What the search view can ask of [SearchOrCreate], each given what's typed. */
private class SearchHooks(
    val query: String,
    val create: (String) -> Unit,
    val online: (String) -> Unit,
    /** Why the last scan didn't work, if it didn't. */
    val notice: String?,
)

/**
 * A search that can turn into the "add a food" form, Open Food Facts results or a barcode lookup,
 * in the same sheet. The form starts with what was in the search box, or with the product's
 * numbers. Back steps back one view (form → results → search), keeping what was typed and found.
 * A barcode already saved goes straight to [onPick]; a product found opens the form to check.
 */
@Composable
private fun SearchOrCreate(
    initial: String,
    onCreate: (LabelForm) -> Unit,
    onPick: (Candidate) -> Unit,
    searchOnline: suspend (String) -> OnlineSearch,
    lookupBarcode: suspend (String) -> BarcodeLookup,
    startScan: Boolean = false,
    search: @Composable (SearchHooks) -> Unit,
) {
    var query by remember { mutableStateOf(initial) }
    var form by remember { mutableStateOf<LabelForm?>(null) }
    /** The form opened from an unknown barcode's "Photograph the label": the camera starts at once. */
    var formCamera by remember { mutableStateOf(false) }
    /** What was sent to Open Food Facts, while its results are showing. */
    var onlineQuery by remember { mutableStateOf<String?>(null) }
    /** The last answer and its query. Kept across Back, so returning costs no second search. */
    var online by remember { mutableStateOf<Pair<String, OnlineSearch>?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    /** A scanned code, while it's looked up or when there's nothing to fill the form with. */
    var barcode by remember { mutableStateOf<String?>(null) }
    var lookup by remember { mutableStateOf<BarcodeLookup?>(null) }
    var lookupAttempt by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Views with no text field wait for the keyboard to go first: a focused field leaving the screen
    // makes the keyboard restart on nothing and flash another layout as it hides (chunk 25).
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    fun keyboardGone(then: suspend () -> Unit) {
        scope.launch {
            keyboard?.hide()
            withTimeoutOrNull(1_000) { snapshotFlow { ime.getBottom(density) }.first { it == 0 } }
            focus.clearFocus()
            then()
        }
    }
    fun scan() {
        notice = null
        keyboardGone {
            when (val r = BarcodeScanner.scan(context)) {
                is BarcodeScanner.Result.Code -> barcode = r.value
                BarcodeScanner.Result.Cancelled -> Unit
                is BarcodeScanner.Result.Failed -> notice = r.message
            }
        }
    }
    LaunchedEffect(Unit) { if (startScan) scan() }
    val f = form
    val q = onlineQuery
    val b = barcode
    // The system back steps back one view, like the Back buttons, rather than closing the sheet
    // with what was typed in it.
    BackHandler(enabled = f != null || q != null || b != null) {
        when {
            f != null -> form = null
            b != null -> barcode = null
            else -> onlineQuery = null
        }
    }
    when {
        // Full height, so the sheet keeps its size as the keyboard opens and closes: the form is
        // taller than the space above the keyboard, and a sheet sized to it re-anchors (drops)
        // once the keyboard has gone (chunk 25).
        f != null -> MyFoodForm(
            initial = f,
            title = if (MyFood.sourceLink(f.source) != null) "Check and save" else "Add your own food",
            onSave = onCreate,
            onCancel = { form = null },
            modifier = Modifier.fillMaxHeight(),
            startCamera = formCamera,
        )
        b != null -> {
            LaunchedEffect(b, lookupAttempt) {
                lookup = null
                when (val r = lookupBarcode(b)) {
                    is BarcodeLookup.Mine -> { barcode = null; onPick(r.candidate) }
                    is BarcodeLookup.Found -> { barcode = null; form = r.food.toForm() }
                    else -> lookup = r
                }
            }
            BarcodeResult(
                code = b,
                result = lookup,
                // Saved with the barcode, so the next scan of this packet finds it.
                onAdd = { name, photo -> barcode = null; formCamera = photo; form = LabelForm(name = name.orEmpty(), source = MyFood.SOURCE_BARCODE + b) },
                onRetry = { lookupAttempt++ },
                onBack = { barcode = null },
            )
        }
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
                onAdd = { form = LabelForm(name = q.replaceFirstChar(Char::uppercase)) },
                onBack = { onlineQuery = null },
            )
        }
        else -> search(
            SearchHooks(
                query = query,
                create = { typed -> query = typed; form = LabelForm(name = typed.trim().replaceFirstChar(Char::uppercase)) },
                online = { typed -> query = typed; keyboardGone { onlineQuery = typed.trim() } },
                notice = notice,
            ),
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
    hooks: SearchHooks,
    search: suspend (String) -> List<Candidate>,
    onPick: (Candidate) -> Unit,
    onCancel: (() -> Unit)?,
    onDelete: () -> Unit,
    deleteLabel: String,
    title: String = "Which food?",
    recent: List<RecentFood> = emptyList(),
    loadingRecent: Boolean = false,
    onRecent: ((RecentFood) -> Unit)? = null,
) {
    val initial = hooks.query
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

    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        singleLine = true,
        placeholder = { Text("Search the food list") },
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).focusRequester(focus),
    )
    // Under the box, not the results: with the keyboard up, the end of the list is hidden.
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Link("Not in the list? Add it") { hooks.create(query.text) }
        // A button, not as-you-type: Open Food Facts allows 10 searches a minute.
        if (query.text.isNotBlank()) Link("Search online (USDA, Open Food Facts)") { hooks.online(query.text) }
    }
    hooks.notice?.let {
        Text(it, style = MaterialTheme.typography.labelMedium, color = Thali.accentText, modifier = Modifier.padding(bottom = 4.dp))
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
                    modifier = Modifier.padding(top = 16.dp).semantics { heading() },
                )
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(recent, key = { it.code }) { r ->
                        Column(Modifier.fillMaxWidth().clickable(onClickLabel = "add it") { onRecent(r) }.padding(vertical = 10.dp)) {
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
            if (query.text.isBlank()) "Type a food name."
            else "Nothing called “${query.text.trim()}” in the food list. Try a shorter name, search online, or add it as your own food.",
            style = MaterialTheme.typography.bodyMedium,
            color = Thali.textSecondary,
            modifier = Modifier.padding(vertical = 16.dp),
        )
        else -> LazyColumn(Modifier.heightIn(max = 360.dp).padding(top = 8.dp)) {
            items(list, key = { it.code }) { c ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "pick it") { onPick(c) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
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
    // 48 dp to tap (20 dp line + 14 + 14).
    modifier = Modifier.clickable(role = Role.Button, onClick = onClick).padding(vertical = 14.dp),
)

@Composable
private fun Section(title: String) = Text(
    title,
    style = MaterialTheme.typography.labelLarge,
    color = Thali.textSecondary,
    modifier = Modifier.padding(top = 20.dp, bottom = 8.dp).semantics { heading() },
)
