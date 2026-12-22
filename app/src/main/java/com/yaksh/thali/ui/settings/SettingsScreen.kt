package com.yaksh.thali.ui.settings

import com.yaksh.thali.ui.ThaliButton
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SoupKitchen
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yaksh.thali.Settings
import com.yaksh.thali.ThemeChoice
import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.food.MyFood
import com.yaksh.thali.food.Portions
import com.yaksh.thali.goal.Goal
import com.yaksh.thali.parse.CloudProvider
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.parse.ParserAvailability
import com.yaksh.thali.ui.IconBubble
import com.yaksh.thali.ui.Pill
import com.yaksh.thali.ui.RoundButton
import com.yaksh.thali.ui.Segmented
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.glow
import com.yaksh.thali.ui.goals.GoalDialog
import com.yaksh.thali.ui.myfoods.RecipeForm
import com.yaksh.thali.ui.goals.goalSuggestions
import com.yaksh.thali.ui.goals.TargetCalculatorCard
import com.yaksh.thali.ui.myfoods.MyFoodForm
import com.yaksh.thali.ui.portions.VesselSlider
import com.yaksh.thali.ui.springClick
import com.yaksh.thali.ui.theme.Thali
import com.yaksh.thali.ui.today.TargetDialog
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The settings home and the pages it opens. One level deep: every page returns to the list. */
private enum class Page(val title: String, val icon: ImageVector) {
    HOME("You", Icons.Rounded.Info),
    APPEARANCE("Appearance", Icons.Rounded.Palette),
    REMINDERS("Reminders", Icons.Rounded.Notifications),
    SUGGESTIONS("Meal suggestions", Icons.Rounded.TipsAndUpdates),
    BACKUP("Backup & export", Icons.Rounded.CloudUpload),
    HEALTH("Health Connect", Icons.Rounded.Favorite),
    ABOUT_YOU("About you", Icons.Rounded.Person),
    GOALS("Goals", Icons.Rounded.Flag),
    PORTIONS("Your portions", Icons.Rounded.SoupKitchen),
    MY_FOODS("My foods", Icons.Rounded.Bookmarks),
    MODELS("Models", Icons.Rounded.AutoAwesome),
    FOOD_DATA("Food data & licences", Icons.AutoMirrored.Rounded.MenuBook),
    ABOUT("About", Icons.Rounded.Info),
}

/**
 * The You tab (chunk 27; before it, a page behind Today's gear): goals, weight, portions, your
 * foods, then the models and the app. A short list of categories (2026-10-24, Yaksh: "cluttered"),
 * each row saying where it stands now; tapping one slides its page in, and back returns to the
 * list. [onWeight]: weigh-ins live on History's weight card. Changes apply as they're tapped.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onWeight: () -> Unit, vm: SettingsViewModel = viewModel()) {
    var page by rememberSaveable { mutableStateOf(Page.HOME) }
    var editingTarget by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<Goal?>(null) }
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
                .imePadding()
                // Appearance scrolls its knobs under a pinned preview, so it scrolls itself.
                .then(if (p == Page.APPEARANCE) Modifier else Modifier.verticalScroll(rememberScrollState()))
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = if (p == Page.APPEARANCE) 0.dp else 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 18.dp).heightIn(min = 44.dp)) {
                if (p != Page.HOME) {
                    RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back to You", onClick = { page = Page.HOME }, modifier = Modifier.minimumInteractiveComponentSize())
                    Spacer(Modifier.width(12.dp))
                }
                Text(p.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            }
            when (p) {
                Page.HOME -> Home(vm, onWeight) { page = it }
                Page.APPEARANCE -> AppearancePage(vm)
                Page.GOALS -> Goals(vm, editTarget = { editingTarget = true }, editGoal = { editingGoal = it })
                Page.PORTIONS -> Portions(vm)
                Page.MY_FOODS -> MyFoods(vm) { foodForm = it }
                Page.MODELS -> Models(vm)
                Page.FOOD_DATA -> FoodData()
                Page.ABOUT -> About()
                Page.REMINDERS -> RemindersPage(vm)
                Page.SUGGESTIONS -> SuggestionsPage()
                Page.BACKUP -> BackupPage()
                Page.HEALTH -> HealthPage()
                Page.ABOUT_YOU -> AboutYouPage()
            }
        }
    }

    if (editingTarget) {
        val target by vm.targetKcal.collectAsStateWithLifecycle()
        TargetDialog(target, onDone = { t -> t?.let(vm::setTarget); editingTarget = false })
    }
    editingGoal?.let { goal ->
        val goals by vm.goals.collectAsStateWithLifecycle()
        val weight by vm.latestWeight.collectAsStateWithLifecycle()
        val target by vm.targetKcal.collectAsStateWithLifecycle()
        GoalDialog(goal, goals.getValue(goal), goalSuggestions(goal, weight?.kg, target), onDone = { g ->
            g?.let { vm.setGoal(goal, it) }
            editingGoal = null
        })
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
                if (open.recipe || food?.recipe != null) {
                    val sizes by vm.sizes.collectAsStateWithLifecycle()
                    RecipeForm(
                        editing = food,
                        sizes = sizes,
                        search = vm::search,
                        foods = vm::foods,
                        onSave = { name, recipe, unit -> vm.saveRecipe(name, recipe, unit, food); foodForm = null },
                        onCancel = { foodForm = null },
                        onDelete = food?.let { f -> { vm.deleteFood(f); foodForm = null } },
                    )
                } else {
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
}

// ---- Home ----

/** Every category with a line saying where it stands, grouped: you, your meals' reader, the app. */
@Composable
private fun Home(vm: SettingsViewModel, onWeight: () -> Unit, open: (Page) -> Unit) {
    val parser by vm.parser.collectAsStateWithLifecycle()
    val weight by vm.latestWeight.collectAsStateWithLifecycle()
    val theme by vm.theme.collectAsStateWithLifecycle()
    val look by vm.appearance.collectAsStateWithLifecycle()
    val target by vm.targetKcal.collectAsStateWithLifecycle()
    val goals by vm.goals.collectAsStateWithLifecycle()
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val health by vm.healthConnect.collectAsStateWithLifecycle()
    val sizes by vm.sizes.collectAsStateWithLifecycle()
    val myFoods by vm.myFoods.collectAsStateWithLifecycle()
    val rows by vm.cloudRows.collectAsStateWithLifecycle()
    val suggestionsOn by vm.suggestionsOn.collectAsStateWithLifecycle()
    val hiddenMeals by vm.hiddenMeals.collectAsStateWithLifecycle()
    val conditions by vm.conditions.collectAsStateWithLifecycle()

    Group {
        Entry(Page.ABOUT_YOU, conditionsSummary(conditions), open)
        Entry(Page.GOALS, "${Amounts.kcal(target.toDouble())} kcal a day" + goalsSummary(goals), open)
        Row(
            Modifier.fillMaxWidth().springClick(onClick = onWeight).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBubble(Icons.Rounded.MonitorWeight, size = 40.dp)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text("Weight", style = MaterialTheme.typography.bodyLarge)
                Text(
                    weight?.let { "Last weighed ${Amounts.quantity(it.kg)} kg · chart in History" } ?: "Log a weigh-in in History",
                    style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary, maxLines = 1,
                )
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Thali.textSecondary)
        }
        HorizontalDivider(Modifier.padding(start = 70.dp, end = 16.dp), color = Thali.surfaceEdge)
        Entry(Page.PORTIONS, "Katori ${Amounts.grams(sizes.getValue("katori"))} ml · glass ${Amounts.grams(sizes.getValue("glass"))} ml", open)
        Entry(Page.MY_FOODS, myFoods?.size?.let { if (it == 0) "None yet" else "$it ${if (it == 1) "food" else "foods"}" } ?: "…", open, last = true)
    }
    Spacer(Modifier.padding(top = 14.dp))
    Group {
        Entry(Page.MODELS, modelsSummary(rows, parser), open, last = true)
    }
    Spacer(Modifier.padding(top = 14.dp))
    Group {
        Entry(Page.REMINDERS, remindersSummary(reminders), open)
        Entry(Page.SUGGESTIONS, if (!suggestionsOn) "Off" else "On" + (if (hiddenMeals.isEmpty()) " · next meal on Today" else " · ${hiddenMeals.size} hidden"), open)
        Entry(Page.BACKUP, "To a file you choose · CSV for spreadsheets", open)
        Entry(Page.HEALTH, if (health) "On · meals out, weigh-ins in" else "Off", open)
        Entry(Page.APPEARANCE, (listOf(theme.label + if (theme == ThemeChoice.SYSTEM) " theme" else "") + look.changes()).joinToString(" · "), open)
        Entry(Page.FOOD_DATA, "INDB · USDA · Open Food Facts · fonts", open)
        Entry(Page.ABOUT, "Scoopful ${versionName()}", open, last = true)
    }
}

/** " · 90 g protein" with one goal on, " · 3 goals" with more: the home row has one line. */
internal fun goalsSummary(goals: Map<Goal, Int>): String {
    val on = goals.filterValues { it > 0 }
    return when (on.size) {
        0 -> ""
        1 -> on.entries.single().let { (g, n) -> " · " + g.describe(n) }
        else -> " · ${on.size} goals"
    }
}

/**
 * "Gemini ×3 · Groq · Claude"; with none on, "meals are read on this phone" only where Gemini Nano
 * is ([parser]); elsewhere typing only searches (most phones: 2026-10-29, Android 8 AVD).
 */
internal fun modelsSummary(rows: List<SettingsViewModel.CloudRow>, parser: ParserAvailability?): String {
    val on = rows.filter { it.saved }.mapNotNull { r -> r.models.count { it.enabled }.takeIf { it > 0 }?.let { r.provider to it } }
    return when {
        on.isNotEmpty() -> on.joinToString(" · ") { (p, n) -> p.label + if (n > 1) " ×$n" else "" }
        parser is ParserAvailability.Unavailable -> "None on · add a free key to type meals"
        else -> "None on · meals are read on this phone"
    }
}

@Composable
private fun Group(content: @Composable () -> Unit) = ThaliCard { content() }

@Composable
private fun Entry(page: Page, summary: String, open: (Page) -> Unit, last: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().springClick { open(page) }.padding(horizontal = 16.dp, vertical = Thali.space(14.dp, 9.dp)),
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
private fun Goals(vm: SettingsViewModel, editTarget: () -> Unit, editGoal: (Goal) -> Unit) {
    val target by vm.targetKcal.collectAsStateWithLifecycle()
    val goals by vm.goals.collectAsStateWithLifecycle()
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

    Label("Other goals")
    ThaliCard {
        Goal.entries.forEachIndexed { i, goal ->
            val amount = goals.getValue(goal)
            Row(
                Modifier.fillMaxWidth().springClick { editGoal(goal) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(goal.label, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                    Text(
                        if (amount > 0) (if (goal.limit) "Under " else "") + "$amount ${goal.unit} a day" else "Off",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Text(if (amount > 0) "Change" else "Set one", style = MaterialTheme.typography.labelLarge, color = Thali.accentText)
            }
            if (i < Goal.entries.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Thali.surfaceEdge)
        }
    }
    Hint("Optional, each one. Shown on Today under the macros; cholesterol is a limit to stay under.")
}

@Composable
private fun Portions(vm: SettingsViewModel) {
    val sizes by vm.sizes.collectAsStateWithLifecycle()
    Hint("What “1 katori” or “a glass” means when you log it. Entries already saved keep their numbers.", top = 0)
    Spacer(Modifier.padding(top = 10.dp))
    ThaliCard {
        Portions.HOUSEHOLD_CONTAINERS.forEachIndexed { i, unit ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Thali.surfaceEdge)
            VesselSlider(unit, sizes.getValue(unit), { vm.setSize(unit, it) }, Modifier.padding(horizontal = 16.dp, vertical = 14.dp))
        }
    }
}

@Composable
private fun MyFoods(vm: SettingsViewModel, edit: (FoodForm) -> Unit) {
    val myFoods by vm.myFoods.collectAsStateWithLifecycle()
    Hint("Foods you've added from a label, a barcode or Open Food Facts. Changes apply to what you log next; entries already saved keep their numbers.", top = 0)
    if (myFoods?.isEmpty() == true) Hint("No foods of your own yet. Add one from its label, or build a home recipe.")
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
            Text("  Add a food from its label", style = MaterialTheme.typography.labelLarge, color = Thali.accentText)
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Thali.surfaceEdge)
        Row(Modifier.fillMaxWidth().springClick { edit(FoodForm(null, recipe = true)) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.SoupKitchen, contentDescription = null, tint = Thali.accentText, modifier = Modifier.size(20.dp))
            Text("  Add a home recipe", style = MaterialTheme.typography.labelLarge, color = Thali.accentText)
        }
    }
}

/**
 * Everything about who reads the meals: a card per provider (free or paid, its key, and a row per
 * model with its switch and how it's doing today), then the on-device model. Switches only: every
 * model that's on takes turns, free ones before paid ones ([com.yaksh.thali.parse.CloudRotation]).
 */
@Composable
private fun Models(vm: SettingsViewModel) {
    val rows by vm.cloudRows.collectAsStateWithLifecycle()
    val parser by vm.parser.collectAsStateWithLifecycle()
    Hint(
        "Models only turn what you say into food names and amounts; the numbers always come from the food list. " +
            "Only what you type or say about a meal is sent, nothing else from your log.",
        top = 0,
    )
    Label("Cloud models")
    Hint(
        "Every model that's on takes turns, free ones first. A paid one is asked only when no free one can answer; " +
            "when none can, the phone reads the meal itself. Each Gemini model has its own daily limit, so one key gives three.",
        top = 0,
    )
    Spacer(Modifier.height(12.dp))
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
                    p.terms,
                    style = MaterialTheme.typography.bodySmall,
                    color = Thali.textSecondary,
                    modifier = Modifier.padding(top = 12.dp),
                )
                KeySteps(p)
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
                    ThaliButton(onClick = submit, enabled = pasted.isNotBlank() && !row.checking) { Text("Check and save") }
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

/**
 * How to get a key, for someone who has never made one (2026-10-28, Yaksh): numbered steps, the first a
 * link that opens the provider's key page in the browser.
 */
@Composable
private fun KeySteps(p: CloudProvider) {
    val uris = LocalUriHandler.current
    val site = p.keyUrl.removePrefix("https://")
    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp).background(Thali.surface, Thali.shapes.r(14.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("How to get ${if (p.free) "a free" else "a"} key", style = MaterialTheme.typography.labelLarge)
        Row {
            Text("1. ", style = MaterialTheme.typography.bodySmall)
            Text(
                "Open $site \u2197",
                style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.Underline),
                color = Thali.accentText,
                // No browser is not worth a crash. Spoken without the arrow; the touch area already
                // reaches 48 dp through Compose's hit-test expansion, so the line spacing stays as it is.
                modifier = Modifier
                    .clickable(onClickLabel = "Open in your browser", role = Role.Button) { runCatching { uris.openUri(p.keyUrl) } }
                    .semantics { contentDescription = "Open $site" },
            )
        }
        (p.steps + "Come back here and paste it below, then tap Check and save.").forEachIndexed { i, step ->
            Row {
                Text("${i + 2}. ", style = MaterialTheme.typography.bodySmall)
                Text(step, style = MaterialTheme.typography.bodySmall, color = Thali.textSecondary)
            }
        }
    }
}

/**
 * One seat in the rotation: its name and id, how it's doing, and its "Use in rotation" switch. The whole row
 * is the switch, so TalkBack reads it once; no ripple, the switch's own press shows through [press].
 */
@Composable
private fun ModelSwitch(m: SettingsViewModel.ModelRow, saved: Boolean, onChange: (Boolean) -> Unit) {
    val press = remember { MutableInteractionSource() }
    val on = saved && m.enabled
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp)
            .toggleable(value = on, interactionSource = press, indication = null, enabled = saved, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(m.model.label, style = MaterialTheme.typography.bodyLarge)
            Text(m.model.id, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
            if (saved) Text(modelStatus(m), style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary, modifier = Modifier.padding(top = 2.dp))
        }
        Switch(
            checked = on,
            onCheckedChange = null,
            // Material drops the 48 dp box with no onCheckedChange: kept, so the row is as tall as before.
            modifier = Modifier.minimumInteractiveComponentSize(),
            enabled = saved,
            interactionSource = press,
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
            Credit("Foods you add from a USDA search", "USDA FoodData Central: Foundation, SR Legacy, FNDDS and Branded (public domain)")
            Credit(
                "Packaged foods you add from Open Food Facts",
                "© Open Food Facts contributors. Database under the Open Database License (ODbL).",
            )
        }
    }
    Label("Online search")
    UsdaKeyCard()
    Label("Fonts and icons")
    ThaliCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Credit("Bricolage Grotesque", "© The Bricolage Grotesque Project Authors · SIL Open Font License 1.1")
            Credit("Plus Jakarta Sans", "© The Plus Jakarta Sans Project Authors · SIL Open Font License 1.1")
            Credit("JetBrains Mono", "© The JetBrains Mono Project Authors · SIL Open Font License 1.1")
            Credit("DSEG", "© keshikan · SIL Open Font License 1.1")
            Credit("Material Icons", "© Google · Apache License 2.0")
        }
    }
    Hint("The licence texts ship inside the app (assets/licenses).")
}

@Composable
private fun About() {
    ThaliCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Credit("Scoopful ${versionName()}", "A diet log you can talk to, for Indian food.")
            Credit("How numbers are worked out", "Models only read what you said. Every number comes from the food list and plain arithmetic.")
            Credit("Your data", "Your log, foods and keys stay on this phone. Keys are encrypted and never backed up.")
        }
    }
}

// ---- Pieces ----

@Composable
internal fun Label(text: String) = Text(
    text,
    style = MaterialTheme.typography.titleMedium,
    modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 10.dp).semantics { heading() },
)

@Composable
internal fun Hint(text: String, top: Int = 8) = Text(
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

/** Which food the form is open on; [food] null = a new one ([recipe]: a new home recipe). */
private data class FoodForm(val food: MyFood?, val recipe: Boolean = false)

/** "320 kcal per 100 g · 1 packet = 30 g" */
private fun myFoodNote(f: MyFood): String {
    val serving = if (f.servingUnit != null && f.servingGrams != null) " · 1 ${f.servingUnit} = ${Amounts.grams(f.servingGrams)} g" else ""
    val from = when {
        f.recipe != null -> " · home recipe"
        MyFood.sourceLink(f.source) != null -> " · Open Food Facts"
        else -> ""
    }
    return "${Amounts.kcal(f.per100g.kcal)} kcal per 100 g$serving$from"
}

/** "3:40 pm": built once, not per status line. */
private val REST_UNTIL: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

/** "Taking turns · read 3 meals today", "Sitting out until 3:40 pm (busy)", "Off · key kept". */
private fun modelStatus(row: SettingsViewModel.ModelRow): String {
    val today = if (row.usesToday > 0) " · read ${row.usesToday} ${if (row.usesToday == 1) "meal" else "meals"} today" else ""
    if (!row.enabled) return "Off · key kept$today"
    val rest = row.rest ?: return "Taking turns$today"
    val at = Instant.ofEpochMilli(rest.untilMs).atZone(ZoneId.systemDefault()).toLocalTime()
    return "Sitting out until ${at.format(REST_UNTIL)} (${rest.why})$today"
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
