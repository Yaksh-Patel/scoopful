package com.yaksh.thali.ui.goals

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.goal.Goal
import com.yaksh.thali.goal.TargetCalculator
import com.yaksh.thali.log.Weights
import com.yaksh.thali.ui.Choice
import com.yaksh.thali.ui.theme.Thali

/**
 * One [Goal] a day. [onDone]: null = cancelled, 0 = turned off. [suggestions] fill the field in one
 * tap: (amount, where it comes from), e.g. protein at 1.2 g per kg of the last weigh-in.
 */
@Composable
fun GoalDialog(goal: Goal, current: Int, suggestions: List<Pair<Int, String>>, onDone: (Int?) -> Unit) {
    var text by remember { mutableStateOf(if (current > 0) current.toString() else "") }
    val value = text.toIntOrNull()?.takeIf { it in goal.range }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        containerColor = Thali.surfaceRaised,
        title = { Text(if (goal.limit) "${goal.label} limit" else "${goal.label} goal", Modifier.semantics { heading() }) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter(Char::isDigit).take(goal.range.last.toString().length) },
                    prefix = if (goal.limit) ({ Text("under ") }) else null,
                    suffix = { Text("${goal.unit} a day") },
                    singleLine = true,
                    isError = text.isNotEmpty() && value == null,
                    supportingText = {
                        // Invalid: the range in the error colour (the accent text, never red), not grey.
                        Text("${goal.range.first}–${goal.range.last} ${goal.unit}", color = if (text.isNotEmpty() && value == null) Thali.error else Thali.textSecondary)
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                suggestions.forEach { (amount, why) ->
                    Row(Modifier.padding(top = 4.dp)) {
                        Choice(text == amount.toString(), "$amount ${goal.unit}", why) { text = amount.toString() }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(value) }, enabled = value != null) { Text("Set") } },
        dismissButton = {
            Row {
                if (current > 0) TextButton(onClick = { onDone(0) }) { Text("Turn off", color = Thali.textSecondary) }
                TextButton(onClick = { onDone(null) }) { Text("Cancel", color = Thali.textSecondary) }
            }
        },
    )
}

/** What [GoalDialog] offers for [goal]: protein from the last weigh-in, fibre from the kcal target. */
fun goalSuggestions(goal: Goal, weightKg: Double?, targetKcal: Int): List<Pair<Int, String>> = when (goal) {
    Goal.PROTEIN -> listOfNotNull(weightKg?.let { kg ->
        TargetCalculator.protein(kg) to "${plain(TargetCalculator.PROTEIN_G_PER_KG)} g per kg at ${Weights.kg(kg)} kg"
    })
    Goal.FIBRE -> listOf(Goal.fibre(targetKcal) to "${plain(Goal.FIBRE_G_PER_1000_KCAL)} g per 1,000 kcal of your target")
    Goal.CHOLESTEROL -> listOf(Goal.CHOLESTEROL_LIMIT_MG to "the long-used daily limit")
}

/**
 * One weigh-in, for [dayLabel] ("today", "Sat 24 Oct"). Starts from [current] (that day's, or the
 * latest), so a small change is a couple of taps. [onRemove] null: nothing to remove.
 */
@Composable
fun WeightDialog(dayLabel: String, current: Double?, onSave: (Double) -> Unit, onRemove: (() -> Unit)?, onCancel: () -> Unit) {
    // Opens focused with the number selected: typing replaces it, Done saves.
    var field by remember {
        val start = current?.let(Weights::kg).orEmpty()
        mutableStateOf(TextFieldValue(start, TextRange(0, start.length)))
    }
    val text = field.text
    val value = LabelForm.number(text)?.takeIf { it in Weights.RANGE_KG }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = Thali.surfaceRaised,
        title = { Text("Weight · $dayLabel", Modifier.semantics { heading() }) },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { v -> field = v.copy(text = v.text.filter { it.isDigit() || it == '.' || it == ',' }.take(5)) },
                suffix = { Text("kg") },
                singleLine = true,
                isError = text.isNotEmpty() && value == null,
                supportingText = {
                    if (text.isNotEmpty() && value == null) Text("A weight in kg, like 72.5", color = Thali.error)
                    else Text("One a day: a second one replaces it.", color = Thali.textSecondary)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { value?.let(onSave) }),
                modifier = Modifier.focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { value?.let(onSave) }, enabled = value != null) { Text("Save") } },
        dismissButton = {
            Row {
                onRemove?.let { TextButton(onClick = it) { Text("Remove", color = Thali.textSecondary) } }
                TextButton(onClick = onCancel) { Text("Cancel", color = Thali.textSecondary) }
            }
        },
    )
}
