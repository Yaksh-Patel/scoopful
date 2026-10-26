package com.yaksh.thali.ui.myfoods

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.food.MyFood
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.ui.Choice
import com.yaksh.thali.ui.theme.Thali

/**
 * A food from its nutrition label: per 100 g or per serving, saved per 100 g. Shown inside a sheet
 * (the add sheet, a chip's search, Settings → My foods). The Atwater hint is shown, never enforced.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyFoodForm(
    initial: LabelForm,
    title: String,
    onSave: (LabelForm) -> Unit,
    onCancel: () -> Unit,
    cancelLabel: String = "Back",
    /** Editing a saved food: offers Delete, after a confirmation. */
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var form by remember { mutableStateOf(initial) }
    var confirmDelete by remember { mutableStateOf(false) }
    val link = MyFood.sourceLink(initial.source)
    val uris = LocalUriHandler.current
    val focus = remember { FocusRequester() }
    // A new food's name usually came from the search box: start on the first empty field.
    LaunchedEffect(Unit) { if (initial.kcal.isEmpty()) focus.requestFocus() }

    Column(modifier.verticalScroll(rememberScrollState()).imePadding()) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(
            if (link == null) "From the nutrition label. Numbers are saved on this phone and used every time you log it."
            else "From Open Food Facts, as its contributors typed it. Check it against the packet if you have it. " +
                "Numbers are saved on this phone and used every time you log it.",
            style = MaterialTheme.typography.bodySmall,
            color = Thali.textSecondary,
            modifier = Modifier.padding(top = 4.dp),
        )
        link?.let { url ->
            Text(
                "View on Open Food Facts",
                style = MaterialTheme.typography.labelLarge,
                color = Thali.accentText,
                // No browser is not worth a crash.
                modifier = Modifier.clickable { runCatching { uris.openUri(url) } }.padding(vertical = 8.dp),
            )
        }
        OutlinedTextField(
            value = form.name,
            onValueChange = { form = form.copy(name = it) },
            label = { Text("Name") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                .then(if (initial.name.isBlank()) Modifier.focusRequester(focus) else Modifier),
        )

        Section("The label's numbers are")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(selected = !form.perServing, label = "Per 100 g", note = null) { form = form.copy(perServing = false) }
            Choice(selected = form.perServing, label = "Per serving", note = null) { form = form.copy(perServing = true) }
        }

        Section(if (form.perServing) "Serving" else "Serving (optional)")
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumberField(form.servingGrams, "Size", "g", Modifier.width(120.dp)) { form = form.copy(servingGrams = it) }
            Text("= one", style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary, modifier = Modifier.padding(horizontal = 12.dp))
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 8.dp),
        ) {
            MyFood.SERVING_UNITS.forEach { u ->
                Choice(selected = u == form.servingUnit, label = u, note = null) { form = form.copy(servingUnit = u) }
            }
        }

        Section(if (form.perServing) "In one serving" else "In 100 g")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(form.kcal, "Energy", "kcal", Modifier.weight(1f).then(if (initial.name.isBlank()) Modifier else Modifier.focusRequester(focus))) {
                form = form.copy(kcal = it)
            }
            NumberField(form.protein, "Protein", "g", Modifier.weight(1f)) { form = form.copy(protein = it) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
            NumberField(form.carbs, "Carbs", "g", Modifier.weight(1f)) { form = form.copy(carbs = it) }
            NumberField(form.fat, "Fat", "g", Modifier.weight(1f)) { form = form.copy(fat = it) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
            NumberField(form.sugar, "Added sugar", "g", Modifier.weight(1f)) { form = form.copy(sugar = it) }
            NumberField(form.fibre, "Fibre", "g", Modifier.weight(1f)) { form = form.copy(fibre = it) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
            NumberField(form.cholesterol, "Cholesterol", "mg", Modifier.weight(1f), last = true) { form = form.copy(cholesterol = it) }
            Spacer(Modifier.weight(1f))
        }
        Text(
            "Sugar, fibre and cholesterol are optional: left empty, they show as –.",
            style = MaterialTheme.typography.labelSmall,
            color = Thali.textSecondary,
            modifier = Modifier.padding(top = 6.dp),
        )

        val per100 = form.per100g()
        if (form.perServing && per100 != null) {
            Text(
                "That's ${Amounts.kcal(per100.kcal)} kcal per 100 g.",
                style = MaterialTheme.typography.labelMedium,
                color = Thali.textSecondary,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        form.hints().forEach { h ->
            Text(h, style = MaterialTheme.typography.labelMedium, color = Thali.accentText, modifier = Modifier.padding(top = 8.dp))
        }
        val missing = form.missing()
        if (missing.isNotEmpty()) {
            Text(
                "Still needed: ${missing.joinToString(", ")}.",
                style = MaterialTheme.typography.labelMedium,
                color = Thali.textSecondary,
                modifier = Modifier.padding(top = 12.dp),
            )
        }

        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onCancel) { Text(cancelLabel, color = Thali.textSecondary) }
            onDelete?.let { TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = Thali.textSecondary) } }
            Spacer(Modifier.weight(1f))
            Button(onClick = { onSave(form) }, enabled = missing.isEmpty(), colors = Thali.buttonColors()) { Text("Save") }
        }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${form.name.trim().ifEmpty { "this food" }}?") },
            text = { Text("It won't be offered any more. What you've already logged keeps its numbers.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun NumberField(
    value: String,
    label: String,
    suffix: String,
    modifier: Modifier,
    last: Boolean = false,
    onChange: (String) -> Unit,
) = OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(label) },
    suffix = { Text(suffix) },
    singleLine = true,
    isError = value.isNotBlank() && LabelForm.number(value) == null,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = if (last) ImeAction.Done else ImeAction.Next),
    modifier = modifier,
)

@Composable
private fun Section(title: String) = Text(
    title,
    style = MaterialTheme.typography.labelLarge,
    color = Thali.textSecondary,
    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
)
