package com.yaksh.thali.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SoupKitchen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yaksh.thali.RotationMode
import com.yaksh.thali.Settings
import com.yaksh.thali.ThemeChoice
import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.food.MyFood
import com.yaksh.thali.food.Portions
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.parse.ParserAvailability
import com.yaksh.thali.ui.Choice
import com.yaksh.thali.ui.IconBubble
import com.yaksh.thali.ui.Pill
import com.yaksh.thali.ui.RoundButton
import com.yaksh.thali.ui.Segmented
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.glow
import com.yaksh.thali.ui.myfoods.MyFoodForm
import com.yaksh.thali.ui.springClick
import com.yaksh.thali.ui.theme.Thali
import com.yaksh.thali.ui.today.TargetDialog
import com.yaksh.thali.ui.goals.ProteinDialog
import com.yaksh.thali.ui.goals.TargetCalculatorCard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The settings home and the pages it opens. One level deep: every page returns to the list. */
private enum class Page(val title: String, val icon: ImageVector) {
    HOME("Settings", Icons.Rounded.Info),
    APPEARANCE("Appearance", Icons.Rounded.Palette),
    GOALS("Goals", Icons.Rounded.Flag),
    PORTIONS("Your portions", Icons.Rounded.SoupKitchen),
    MY_FOODS("My foods", Icons.Rounded.Bookmarks),
    MODELS("Models", Icons.Rounded.AutoAwesome),
    FOOD_DATA("Food data & licences", Icons.AutoMirrored.Rounded.MenuBook),
    ABOUT("About", Icons.Rounded.Info),
}

/**
 * Opened from the gear on Today. A short list of categories (2026-10-24, Yaksh: "cluttered"),
 * each row saying where it stands now; tapping one slides its page in. Back, by gesture or button,
 * returns to the list, then to Today. Changes apply as they're tapped.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = viewModel()) {
    var page by rememberSaveable { mutableStateOf(Page.HOME) }
    var editingTarget by remember { mutableStateOf(false) }
    var editingProtein by remember { mutableStateOf(false) }
    /** The food form: null closed, [FoodForm.food] null for a new food. */
    var foodForm by remember { mutableStateOf<FoodForm?>(null) }
    BackHandler(enabled = page != Page.HOME) { page = Page.HOME }

    AnimatedContent(
        page,
        transitionSpec = {
            val forward = targetState != Page.HOME
            (slideInHorizontally { if (forward) it / 3 else -it / 3 } + fadeIn()) togetherWith
                (slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut())
        },
        label = "settings page",
    ) { p ->
        Column(
            // Insets outside the scroll, or the content scrolls up under the status bar.
            Modifier.fillMaxSize().glow(Thali.accent, if (Thali.dark) 0.10f else 0.16f).windowInsetsPadding(WindowInsets.statusBars)
                .imePadding().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 18.dp)) {
                RoundButton(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    if (p == Page.HOME) "Back to today" else "Back to settings",
                    onClick = { if (p == Page.HOME) onBack() else page = Page.HOME },
                )
                Text(p.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 14.dp))
            }
            when (p) {
                Page.HOME -> Home(vm) { page = it }
                Page.APPEARANCE -> Appearance(vm)
                Page.GOALS -> Goals(vm, editTarget = { editingTarget = true }, editProtein = { editingProtein = true })
                Page.PORTIONS -> Portions(vm)
                Page.MY_FOODS -> MyFoods(vm) { foodForm = it }
                Page.MODELS -> Models(vm)
                Page.FOOD_DATA -> FoodData()
                Page.ABOUT -> About()
            }
        }
    }

    if (editingTarget) {
        val target by vm.targetKcal.collectAsStateWithLifecycle()
        TargetDialog(target, onDone = { t -> t?.let(vm::setTarget); editingTarget = false })
    }
    if (editingProtein) {
        val goal by vm.proteinGoal.collectAsStateWithLifecycle()
        val weight by vm.latestWeight.collectAsStateWithLifecycle()
        ProteinDialog(goal, weight?.kg, onDone = { g -> g?.let(vm::setProteinGoal); editingProtein = false })
    }
    foodForm?.let { open ->
        val food = open.food
        ModalBottomSheet(
            onDismissRequest = { foodForm = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Thali.surfaceRaised,
            contentColor = Thali.textPrimary,
        ) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
                MyFoodForm(
                    initial = food?.let(LabelForm::of) ?: LabelForm(),
                    title = if (food == null) "Add your own food" else "Edit food",
                    onSave = { form -> vm.saveFood(form, food); foodForm = null },
                    onCancel = { foodForm = null },
                    cancelLabel = "Cancel",
                    onDelete = food?.let { f -> { vm.deleteFood(f); foodForm = null } },
                )
            }
        }
    }
}

// ---- Home ----

/** Every category with a line saying where it stands, grouped: you, your meals' reader, the app. */
@Composable
private fun Home(vm: SettingsViewModel, open: (Page) -> Unit) {
    val theme by vm.theme.collectAsStateWithLifecycle()
    val target by vm.targetKcal.collectAsStateWithLifecycle()
    val protein by vm.proteinGoal.collectAsStateWithLifecycle()
    val sizes by vm.sizes.collectAsStateWithLifecycle()
    val myFoods by vm.myFoods.collectAsStateWithLifecycle()
    val rows by vm.cloudRows.collectAsStateWithLifecycle()
    val rotation by vm.rotation.collectAsStateWithLifecycle()

    Group {
        Entry(Page.APPEARANCE, theme.label + if (theme == ThemeChoice.SYSTEM) " theme" else "", open)
        Entry(Page.GOALS, "${Amounts.kcal(target.toDouble())} kcal a day" + if (protein > 0) " · $protein g protein" else "", open)
        Entry(Page.PORTIONS, "Katori ${Amounts.grams(sizes.getValue("katori"))} ml · glass ${Amounts.grams(sizes.getValue("glass"))} ml", open)
        Entry(Page.MY_FOODS, myFoods?.size?.let { if (it == 0) "None yet" else "$it ${if (it == 1) "food" else "foods"}" } ?: "…", open, last = true)
    }
    Spacer(Modifier.padding(top = 14.dp))
    Group {
        Entry(Page.MODELS, modelsSummary(rows, rotation), open, last = true)
    }
    Spacer(Modifier.padding(top = 14.dp))
    Group {
        Entry(Page.FOOD_DATA, "INDB · USDA · Open Food Facts · fonts", open)
        Entry(Page.ABOUT, "Thali ${versionName()}", open, last = true)
    }
}

/** "Gemini ×3 · Groq · free first", or "None on · meals are read on this phone". */
internal fun modelsSummary(rows: List<SettingsViewModel.CloudRow>, rotation: RotationMode): String {
    val on = rows.filter { it.saved }.mapNotNull { r -> r.models.count { it.enabled }.takeIf { it > 0 }?.let { r.provider to it } }
    return if (on.isEmpty()) "None on · meals are read on this phone"
    else on.joinToString(" · ") { (p, n) -> p.label + if (n > 1) " ×$n" else "" } +
        if (on.sumOf { it.second } > 1) " · ${rotation.label.lowercase()}" else ""
}

@Composable
private fun Group(content: @Composable () -> Unit) = ThaliCard { content() }

@Composable
private fun Entry(page: Page, summary: String, open: (Page) -> Unit, last: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().springClick { open(page) }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBubble(page.icon, size = 40.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(page.title, style = MaterialTheme.typography.bodyLarge)
            Text(summary, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary, maxLines = 1)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Thali.textSecondary)
    }
    if (!last) HorizontalDivider(Modifier.padding(start = 70.dp, end = 16.dp), color = Thali.surfaceEdge)
}

// ---- Pages ----

@Composable
private fun Appearance(vm: SettingsViewModel) {
    val theme by vm.theme.collectAsStateWithLifecycle()
    Label("Theme")
    Segmented(ThemeChoice.entries, theme, { it.label }, vm::setTheme)
    Hint("System follows the phone's dark theme setting.")
}

@Composable
private fun Goals(vm: SettingsViewModel, editTarget: () -> Unit, editProtein: () -> Unit) {
    val target by vm.targetKcal.collectAsStateWithLifecycle()
    val protein by vm.proteinGoal.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val weight by vm.latestWeight.collectAsStateWithLifecycle()
    Label("Daily target")
    ThaliCard(onClick = editTarget) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${Amounts.kcal(target.toDouble())} kcal", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text("Type your own", style = MaterialTheme.typography.labelLarge, color = Thali.accentText)
        }
    }
    Hint("Past days keep the target they had.")

    Label("Work it out")
    TargetCalculatorCard(profile, weight?.kg, target, onUse = vm::useCalculated)
    Hint("An estimate to start from: if your weight moves differently over a few weeks, adjust it.")

    Label("Protein goal")
    ThaliCard(onClick = editProtein) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (protein > 0) "$protein g a day" else "Off", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text(if (protein > 0) "Change" else "Set one", style = MaterialTheme.typography.labelLarge, color = Thali.accentText)
        }
    }
    Hint("Optional. Shown on Today under the macros.")
}

@Composable
private fun Portions(vm: SettingsViewModel) {
    val sizes by vm.sizes.collectAsStateWithLifecycle()
    Hint("What “1 katori” or “a glass” means when you log it. Entries already saved keep their numbers.", top = 0)
    Spacer(Modifier.padding(top = 10.dp))
    ThaliCard {
        Portions.HOUSEHOLD_CONTAINERS.forEachIndexed { i, unit ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Thali.surfaceEdge)
            SizeRow(unit, sizes.getValue(unit)) { vm.setSize(unit, it) }
        }
    }
}

@Composable
private fun MyFoods(vm: SettingsViewModel, edit: (FoodForm) -> Unit) {
    val myFoods by vm.myFoods.collectAsStateWithLifecycle()
    Hint("Foods you've added from a label, a barcode or Open Food Facts. Changes apply to what you log next; entries already saved keep their numbers.", top = 0)
    Spacer(Modifier.padding(top = 10.dp))
    ThaliCard {
        myFoods.orEmpty().forEach { f ->
            Column(Modifier.fillMaxWidth().springClick { edit(FoodForm(f)) }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(f.name, style = MaterialTheme.typography.bodyLarge)
                Text(myFoodNote(f), style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Thali.surfaceEdge)
        }
        Row(Modifier.fillMaxWidth().springClick { edit(FoodForm(null)) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = Thali.accentText, modifier = Modifier.size(20.dp))
            Text("  Add a food", style = MaterialTheme.typography.labelLarge, color = Thali.accentText)
        }
    }
}

/**
 * Everything about who reads the meals: how they're shared out, then a card per provider (free or
 * paid, its key, and a row per model with its switch and how it's doing today), then the
 * on-device model.
 */
@Composable
private fun Models(vm: SettingsViewModel) {
    val rows by vm.cloudRows.collectAsStateWithLifecycle()
    val rotation by vm.rotation.collectAsStateWithLifecycle()
    val parser by vm.parser.collectAsStateWithLifecycle()
    Hint(
        "Models only turn what you say into food names and amounts; the numbers always come from the food list. " +
            "Only what you type or say about a meal is sent, nothing else from your log.",
        top = 0,
    )
    Label("Sharing meals out")
    Segmented(RotationMode.entries, rotation, { it.label }, vm::setRotation)
    Hint(
        when (rotation) {
            RotationMode.FREE_FIRST -> "Free models take turns; a paid one is asked only when every free one is busy, out of its daily limit, or off. Each Gemini model has its own daily limit, so one key gives three."
            RotationMode.TAKE_TURNS -> "Every model that's on takes its turn, paid ones included."
        },
    )
    Label("Cloud models")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.forEach { row -> ModelCard(row, vm) }
    }
    Label("On this phone")
    OnPhoneCard(parser, cloud = rows.any { r -> r.saved && r.models.any { it.enabled } })
}

/** Gemini Nano and whether it's ready. */
@Composable
internal fun OnPhoneCard(parser: ParserAvailability?, cloud: Boolean) {
    ThaliCard {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBubble(Icons.Rounded.PhoneAndroid, size = 40.dp)
            Column(Modifier.padding(start = 14.dp)) {
                Text("Gemini Nano", style = MaterialTheme.typography.bodyLarge)
                Text(parserStatus(parser, cloud), style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary)
            }
        }
    }
}

@Composable
internal fun ModelCard(row: SettingsViewModel.CloudRow, vm: SettingsViewModel) {
    var pasted by remember { mutableStateOf("") }
    var confirmRemove by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val p = row.provider
    // The keyboard goes, so the result line under the field is in view.
    val submit = { if (pasted.isNotBlank()) { focus.clearFocus(); vm.saveKey(p, pasted); pasted = "" } }
    ThaliCard {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBubble(Icons.Rounded.AutoAwesome, size = 40.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.label, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.width(8.dp))
                        if (p.free) Pill("Free") else Pill("Paid", color = Thali.surfaceEdge, textColor = Thali.textSecondary)
                    }
                    Text(
                        if (row.saved) "Key saved · ${modelCount(row.models.size)}" else "No key yet · ${modelCount(row.models.size)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Thali.textSecondary,
                    )
                }
            }
            row.models.forEach { m ->
                HorizontalDivider(Modifier.padding(top = 12.dp), color = Thali.surfaceEdge)
                ModelSwitch(m, saved = row.saved) { vm.setModelOn(m.model, it) }
            }
            if (!row.saved) {
                Text(
                    "${p.terms} Get a key at ${p.keyWhere}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Thali.textSecondary,
                    modifier = Modifier.padding(top = 12.dp),
                )
                OutlinedTextField(
                    value = pasted,
                    onValueChange = { pasted = it.trim() },
                    label = { Text("${p.label} API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
            when {
                row.checking -> Note("Checking with ${p.company}…")
                row.note != null -> Note(row.note)
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (row.saved) {
                    TextButton(onClick = { confirmRemove = true }) { Text("Remove key", color = Thali.textSecondary) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { vm.testKey(p) }, enabled = !row.checking) { Text("Test") }
                } else {
                    Spacer(Modifier.weight(1f))
                    Button(onClick = submit, enabled = pasted.isNotBlank() && !row.checking, colors = Thali.buttonColors()) { Text("Check and save") }
                }
            }
        }
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove the ${p.label} key?") },
            text = {
                Text(
                    (if (row.models.size > 1) "All ${row.models.size} ${p.label} models stop. " else "") +
                        "To stop using one but keep the key, switch it off instead. You can paste a key again any time.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmRemove = false; vm.removeKey(p) }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } },
        )
    }
}

/** One seat in the rotation: its name and id, how it's doing, and its "Use in rotation" switch. */
@Composable
private fun ModelSwitch(m: SettingsViewModel.ModelRow, saved: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(m.model.label, style = MaterialTheme.typography.bodyLarge)
            Text(m.model.id, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
            if (saved) Text(modelStatus(m), style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary, modifier = Modifier.padding(top = 2.dp))
        }
        Switch(
            checked = saved && m.enabled,
            onCheckedChange = onChange,
            enabled = saved,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Thali.accentFill,
                checkedThumbColor = Thali.onAccentFill,
                checkedBorderColor = Thali.accentFill,
            ),
        )
    }
}

private fun modelCount(n: Int) = if (n == 1) "1 model" else "$n models"

@Composable
private fun FoodData() {
    ThaliCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Credit("Indian dishes", "Indian Nutrient Databank (INDB), Anuvaad Solutions")
            Credit("Eggs, drinks and other basics", "USDA FoodData Central, SR Legacy (public domain)")
            Credit(
                "Packaged foods you add from Open Food Facts",
                "© Open Food Facts contributors. Database under the Open Database License (ODbL).",
            )
        }
    }
    Label("Fonts and icons")
    ThaliCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Credit("Bricolage Grotesque", "© The Bricolage Grotesque Project Authors · SIL Open Font License 1.1")
            Credit("Plus Jakarta Sans", "© The Plus Jakarta Sans Project Authors · SIL Open Font License 1.1")
            Credit("Material Icons", "© Google · Apache License 2.0")
        }
    }
    Hint("The licence texts ship inside the app (assets/licenses).")
}

@Composable
private fun About() {
    ThaliCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Credit("Thali ${versionName()}", "A diet log you can talk to, for Indian food.")
            Credit("How numbers are worked out", "Models only read what you said. Every number comes from the food list and plain arithmetic.")
            Credit("Your data", "Your log, foods and keys stay on this phone. Keys are encrypted and never backed up.")
        }
    }
}

// ---- Pieces ----

@Composable
private fun Label(text: String) = Text(
    text,
    style = MaterialTheme.typography.titleMedium,
    modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 10.dp),
)

@Composable
private fun Hint(text: String, top: Int = 8) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = Thali.textSecondary,
    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = top.dp),
)

@Composable
private fun Note(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = Thali.textSecondary,
    modifier = Modifier.padding(top = 10.dp),
)

@Composable
private fun Credit(what: String, source: String) = Column {
    Text(what, style = MaterialTheme.typography.bodyMedium)
    Text(source, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
}

@Composable
private fun versionName(): String {
    val context = LocalContext.current
    return remember(context) { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
}

/** Which food the form is open on; [food] null = a new one. */
private data class FoodForm(val food: MyFood?)

/** "320 kcal per 100 g · 1 packet = 30 g" */
private fun myFoodNote(f: MyFood): String {
    val serving = if (f.servingUnit != null && f.servingGrams != null) " · 1 ${f.servingUnit} = ${Amounts.grams(f.servingGrams)} g" else ""
    val from = if (MyFood.sourceLink(f.source) != null) " · Open Food Facts" else ""
    return "${Amounts.kcal(f.per100g.kcal)} kcal per 100 g$serving$from"
}

/** "Taking turns · read 3 meals today", "Sitting out until 3:40 pm (busy)", "Off · key kept". */
private fun modelStatus(row: SettingsViewModel.ModelRow): String {
    val today = if (row.usesToday > 0) " · read ${row.usesToday} ${if (row.usesToday == 1) "meal" else "meals"} today" else ""
    if (!row.enabled) return "Off · key kept$today"
    val rest = row.rest ?: return "Taking turns$today"
    val at = Instant.ofEpochMilli(rest.untilMs).atZone(ZoneId.systemDefault()).toLocalTime()
    return "Sitting out until ${at.format(DateTimeFormatter.ofPattern("h:mm a"))} (${rest.why})$today"
}

@Composable
internal fun SizeRow(unit: String, ml: Double, onPick: (Double) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(unit.replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(64.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            Settings.SIZE_CHOICES.getValue(unit).zip(listOf("Small", "Medium", "Large")).forEach { (choice, label) ->
                Choice(selected = choice == ml, label = label, note = "${Amounts.grams(choice)} ml") { onPick(choice) }
            }
        }
    }
}

private fun parserStatus(p: ParserAvailability?, cloud: Boolean): String {
    val instead = if (cloud) "the cloud reads meals when you're online; offline, typing searches the food list"
    else "typing searches the food list"
    return when (p) {
        null -> "Checking…"
        ParserAvailability.Ready -> if (cloud) "Ready, on this phone. Used when you're offline." else "Ready, on this phone."
        ParserAvailability.Downloadable, ParserAvailability.Downloading ->
            "Downloading to this phone (needs internet the first time). Until then, ${instead}."
        is ParserAvailability.Unavailable -> "${p.reason}. Instead, ${instead}."
    }
}
