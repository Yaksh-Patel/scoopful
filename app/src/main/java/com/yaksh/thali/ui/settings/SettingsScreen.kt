package com.yaksh.thali.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yaksh.thali.Settings
import com.yaksh.thali.ThemeChoice
import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.food.MyFood
import com.yaksh.thali.food.Portions
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.parse.ParserAvailability
import com.yaksh.thali.ui.Choice
import com.yaksh.thali.ui.ThaliIcons
import com.yaksh.thali.ui.myfoods.MyFoodForm
import com.yaksh.thali.ui.theme.Thali
import com.yaksh.thali.ui.today.TargetDialog

/** Opened from the gear on Today; back returns there. Changes apply as they're tapped. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = viewModel()) {
    val theme by vm.theme.collectAsStateWithLifecycle()
    val target by vm.targetKcal.collectAsStateWithLifecycle()
    val sizes by vm.sizes.collectAsStateWithLifecycle()
    val parser by vm.parser.collectAsStateWithLifecycle()
    val myFoods by vm.myFoods.collectAsStateWithLifecycle()
    val cloudSaved by vm.cloudSaved.collectAsStateWithLifecycle()
    var editingTarget by remember { mutableStateOf(false) }
    /** The food form: null closed, [FoodForm.food] null for a new food. */
    var foodForm by remember { mutableStateOf<FoodForm?>(null) }

    Column(
        // Insets outside the scroll, or the content scrolls up under the status bar.
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).imePadding().verticalScroll(rememberScrollState())
            .padding(start = 8.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ThaliIcons.Back, contentDescription = "Back to today") }
            Text("Settings", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp))
        }
        Column(Modifier.padding(start = 12.dp)) {
            Section("Theme")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeChoice.entries.forEach { c ->
                    Choice(selected = c == theme, label = c.label, note = null) { vm.setTheme(c) }
                }
            }

            Section("Daily target")
            Card {
                Row(
                    Modifier.fillMaxWidth().clickable { editingTarget = true }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${Amounts.kcal(target.toDouble())} kcal", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text("Change", style = MaterialTheme.typography.labelLarge, color = Thali.accentText)
                }
            }

            Section("Your containers")
            Text(
                "What “1 katori” or “a glass” means when you log it. Entries already saved keep their numbers.",
                style = MaterialTheme.typography.bodySmall,
                color = Thali.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            Card {
                Column {
                    Portions.HOUSEHOLD_CONTAINERS.forEachIndexed { i, unit ->
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Thali.surfaceEdge)
                        SizeRow(unit, sizes.getValue(unit)) { vm.setSize(unit, it) }
                    }
                }
            }

            Section("My foods")
            Text(
                "Foods you've added from a label or Open Food Facts. Changes apply to what you log next; entries already saved keep their numbers.",
                style = MaterialTheme.typography.bodySmall,
                color = Thali.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            Card {
                Column {
                    myFoods.orEmpty().forEach { f ->
                        Column(Modifier.fillMaxWidth().clickable { foodForm = FoodForm(f) }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(f.name, style = MaterialTheme.typography.bodyLarge)
                            Text(myFoodNote(f), style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                        }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Thali.surfaceEdge)
                    }
                    Text(
                        "Add a food",
                        style = MaterialTheme.typography.labelLarge,
                        color = Thali.accentText,
                        modifier = Modifier.fillMaxWidth().clickable { foodForm = FoodForm(null) }.padding(16.dp),
                    )
                }
            }

            Section("Cloud parsing")
            CloudCard(vm)

            Section("On-device model")
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Gemini Nano", style = MaterialTheme.typography.bodyLarge)
                    Text(parserStatus(parser, cloudSaved), style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary)
                }
            }

            Section("Food data")
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Credit("Indian dishes", "Indian Nutrient Databank (INDB), Anuvaad Solutions")
                    Credit("Eggs, drinks and other basics", "USDA FoodData Central, SR Legacy")
                    Credit(
                        "Packaged foods you add from Open Food Facts",
                        "© Open Food Facts contributors. Database under the Open Database License (ODbL).",
                    )
                }
            }
        }
    }

    if (editingTarget) {
        TargetDialog(target, onDone = { t -> t?.let(vm::setTarget); editingTarget = false })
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

/**
 * A free Google AI Studio key, pasted once. With it, meals are read by Gemini in the cloud
 * whenever the phone is online, and by Gemini Nano otherwise.
 */
@Composable
private fun CloudCard(vm: SettingsViewModel) {
    val saved by vm.cloudSaved.collectAsStateWithLifecycle()
    val note by vm.cloudNote.collectAsStateWithLifecycle()
    val checking by vm.checking.collectAsStateWithLifecycle()
    var pasted by remember { mutableStateOf("") }
    var confirmRemove by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    // The keyboard goes, so the result line under the field is in view.
    val submit = { if (pasted.isNotBlank()) { focus.clearFocus(); vm.saveKey(pasted); pasted = "" } }

    Text(
        "With a free Gemini API key, meals are read in the cloud whenever you're online, and on this phone " +
            "otherwise. Only what you type or say about a meal is sent, nothing else from your log. On the free " +
            "tier Google may use it to improve its products, and people at Google may read it.",
        style = MaterialTheme.typography.bodySmall,
        color = Thali.textSecondary,
        modifier = Modifier.padding(bottom = 10.dp),
    )
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            if (saved) {
                Text("Key saved", style = MaterialTheme.typography.bodyLarge)
                Text(vm.cloudModel, style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary)
            } else {
                Text("No key", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Get one at aistudio.google.com/apikey, then paste it here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Thali.textSecondary,
                )
                OutlinedTextField(
                    value = pasted,
                    onValueChange = { pasted = it.trim() },
                    label = { Text("API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
            when {
                checking -> Note("Checking with Google…")
                note != null -> Note(note!!)
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (saved) {
                    TextButton(onClick = { confirmRemove = true }) { Text("Remove", color = Thali.textSecondary) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = vm::testKey, enabled = !checking) { Text("Test") }
                } else {
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = submit,
                        enabled = pasted.isNotBlank() && !checking,
                        colors = Thali.buttonColors(),
                    ) { Text("Check and save") }
                }
            }
        }
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove the key?") },
            text = { Text("Meals will be read on this phone only. You can paste a key again any time.") },
            confirmButton = { TextButton(onClick = { confirmRemove = false; vm.removeKey() }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Note(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = Thali.textSecondary,
    modifier = Modifier.padding(top = 10.dp),
)

/** Which food the form is open on; [food] null = a new one. */
private data class FoodForm(val food: MyFood?)

/** "320 kcal per 100 g · 1 packet = 30 g" */
private fun myFoodNote(f: MyFood): String {
    val serving = if (f.servingUnit != null && f.servingGrams != null) " · 1 ${f.servingUnit} = ${Amounts.grams(f.servingGrams)} g" else ""
    val from = if (MyFood.sourceLink(f.source) != null) " · Open Food Facts" else ""
    return "${Amounts.kcal(f.per100g.kcal)} kcal per 100 g$serving$from"
}

@Composable
private fun Credit(what: String, source: String) = Column {
    Text(what, style = MaterialTheme.typography.bodyMedium)
    Text(source, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
}

@Composable
private fun SizeRow(unit: String, ml: Double, onPick: (Double) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(unit.replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(64.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            Settings.SIZE_CHOICES.getValue(unit).zip(listOf("Small", "Medium", "Large")).forEach { (choice, label) ->
                Choice(selected = choice == ml, label = label, note = "${Amounts.grams(choice)} ml") { onPick(choice) }
            }
        }
    }
}

@Composable
private fun Section(title: String) = Text(
    title,
    style = MaterialTheme.typography.labelLarge,
    color = Thali.textSecondary,
    modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
)

@Composable
private fun Card(content: @Composable () -> Unit) = Surface(
    color = Thali.surfaceRaised,
    contentColor = Thali.textPrimary,
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth(),
    content = content,
)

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
