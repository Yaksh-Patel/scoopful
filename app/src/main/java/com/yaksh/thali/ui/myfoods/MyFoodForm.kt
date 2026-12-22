package com.yaksh.thali.ui.myfoods

import com.yaksh.thali.ui.ThaliButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.food.MyFood
import com.yaksh.thali.label.LabelField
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
    /** A scanned packet that wasn't found: open the camera on its label straight away (chunk 29). */
    startCamera: Boolean = false,
) {
    var form by remember { mutableStateOf(initial) }
    /** What a label photo read but the checks didn't trust, by field: empty fields with a hint under them. */
    var hints by remember { mutableStateOf<Map<LabelField, String>>(emptyMap()) }
    var notes by remember { mutableStateOf<List<String>>(emptyList()) }
    fun edited(f: LabelField) { if (f in hints) hints = hints - f }
    var confirmDelete by remember { mutableStateOf(false) }
    val link = MyFood.sourceLink(initial.source)
    val uris = LocalUriHandler.current
    val focus = remember { FocusRequester() }
    // A new food's name usually came from the search box: start on the first empty field.
    LaunchedEffect(Unit) { if (initial.kcal.isEmpty() && !startCamera) focus.requestFocus() }

    Column(modifier.verticalScroll(rememberScrollState()).imePadding()) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        Text(
            if (link == null) "From the nutrition label. Numbers are saved on this phone and used every time you log it."
            else if (initial.source.startsWith(MyFood.SOURCE_USDA)) "From USDA FoodData Central (US data). Check it against the packet if you have one. " +
                "Numbers are saved on this phone and used every time you log it."
            else "From Open Food Facts, as its contributors typed it. Check it against the packet if you have it. " +
                "Numbers are saved on this phone and used every time you log it.",
            style = MaterialTheme.typography.bodySmall,
            color = Thali.textSecondary,
            modifier = Modifier.padding(top = 4.dp),
        )
        link?.let { url ->
            Text(
                if (initial.source.startsWith(MyFood.SOURCE_USDA)) "View on USDA FoodData Central" else "View on Open Food Facts",
                style = MaterialTheme.typography.labelLarge,
                color = Thali.accentText,
                // No browser is not worth a crash.
                modifier = Modifier.clickable(onClickLabel = "Open in your browser", role = Role.Button) { runCatching { uris.openUri(url) } }
                    .padding(vertical = 8.dp),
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

        LabelPhoto(
            onRead = { r ->
                form = r.toForm(form.name, form.source).copy(servingUnit = form.servingUnit)
                hints = r.doubts
                notes = r.notes
            },
            startCamera = startCamera,
            modifier = Modifier.padding(top = 14.dp),
        )
        notes.forEach { Text(it, style = MaterialTheme.typography.labelMedium, color = Thali.accentText, modifier = Modifier.padding(top = 4.dp)) }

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
            NumberField(form.kcal, "Energy", "kcal", Modifier.weight(1f).then(if (initial.name.isBlank()) Modifier else Modifier.focusRequester(focus)), hint = hints[LabelField.KCAL]) {
                form = form.copy(kcal = it); edited(LabelField.KCAL)
            }
            NumberField(form.protein, "Protein", "g", Modifier.weight(1f), hint = hints[LabelField.PROTEIN]) { form = form.copy(protein = it); edited(LabelField.PROTEIN) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
            NumberField(form.carbs, "Carbs", "g", Modifier.weight(1f), hint = hints[LabelField.CARBS]) { form = form.copy(carbs = it); edited(LabelField.CARBS) }
            NumberField(form.fat, "Fat", "g", Modifier.weight(1f), hint = hints[LabelField.FAT]) { form = form.copy(fat = it); edited(LabelField.FAT) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
            NumberField(form.sugar, "Added sugar", "g", Modifier.weight(1f), hint = hints[LabelField.ADDED_SUGAR]) { form = form.copy(sugar = it); edited(LabelField.ADDED_SUGAR) }
            NumberField(form.fibre, "Fibre", "g", Modifier.weight(1f), hint = hints[LabelField.FIBRE]) { form = form.copy(fibre = it); edited(LabelField.FIBRE) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
            NumberField(form.cholesterol, "Cholesterol", "mg", Modifier.weight(1f), last = true, hint = hints[LabelField.CHOLESTEROL]) {
                form = form.copy(cholesterol = it); edited(LabelField.CHOLESTEROL)
            }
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
            ThaliButton(onClick = { onSave(form) }, enabled = missing.isEmpty()) { Text("Save") }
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
    /** From a label photo: what the photo seemed to say here, not trusted ("" = this row didn't read). */
    hint: String? = null,
    onChange: (String) -> Unit,
) = OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(label) },
    suffix = { Text(suffix) },
    singleLine = true,
    isError = value.isNotBlank() && LabelForm.number(value) == null,
    // Not a number: say so (the error colour is the accent text, which a focused field also wears); else the photo's hint.
    supportingText = if (value.isNotBlank() && LabelForm.number(value) == null) ({ Text("Numbers only, like 12.5") })
        else hint?.let { h -> { Text(if (h.isBlank()) "Couldn't read this row" else "Photo: \u201c$h\u201d, check it", color = Thali.accentText) } },
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = if (last) ImeAction.Done else ImeAction.Next),
    modifier = modifier,
)

@Composable
private fun Section(title: String) = Text(
    title,
    style = MaterialTheme.typography.labelLarge,
    color = Thali.textSecondary,
    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() },
)
