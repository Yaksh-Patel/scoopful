package com.yaksh.thali.ui.goals

import com.yaksh.thali.ui.ThaliButton
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.goal.Activity
import com.yaksh.thali.goal.Body
import com.yaksh.thali.goal.Pace
import com.yaksh.thali.goal.Profile
import com.yaksh.thali.goal.Sex
import com.yaksh.thali.goal.TargetCalculator
import com.yaksh.thali.goal.TargetWorking
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.log.Weights
import com.yaksh.thali.ui.Choice
import com.yaksh.thali.ui.Segmented
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.theme.Thali
import java.util.Locale
import kotlin.math.abs

/**
 * Works out a daily target from the body, activity and pace, and shows every step of the sum
 * (Mifflin–St Jeor in [TargetCalculator]; nothing here comes from a model). Nothing is saved until
 * "Use": then the inputs, the target and (if it changed) today's weight are.
 */
@Composable
fun TargetCalculatorCard(
    profile: Profile,
    latestKg: Double?,
    currentTarget: Int,
    onUse: (Profile, weightKg: Double, kcal: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sex by rememberSaveable(profile) { mutableStateOf(profile.sex) }
    var age by rememberSaveable(profile) { mutableStateOf(profile.ageYears?.toString().orEmpty()) }
    var height by rememberSaveable(profile) { mutableStateOf(profile.heightCm?.let(::plain).orEmpty()) }
    var weight by rememberSaveable(latestKg) { mutableStateOf(latestKg?.let(Weights::kg).orEmpty()) }
    var activity by rememberSaveable(profile) { mutableStateOf(profile.activity) }
    var pace by rememberSaveable(profile) { mutableStateOf(profile.pace) }

    val ageN = age.toIntOrNull()
    val heightN = LabelForm.number(height)
    val weightN = LabelForm.number(weight)
    val body = if (ageN != null && heightN != null && weightN != null) Body(sex, ageN, heightN, weightN) else null
    val working = body?.let { TargetCalculator.work(it, activity, pace) }

    ThaliCard(modifier) {
        Column(Modifier.padding(16.dp)) {
            Small("Sex, for the formula")
            Segmented(Sex.entries, sex, { it.label }, { sex = it })
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(age, "Age", "yrs", Modifier.weight(1f), bad = ageN != null && ageN !in Body.AGE, decimal = false) { age = it.filter(Char::isDigit).take(3) }
                Field(height, "Height", "cm", Modifier.weight(1f), bad = heightN != null && heightN !in Body.HEIGHT_CM) { height = it.take(5) }
                Field(weight, "Weight", "kg", Modifier.weight(1f), bad = weightN != null && weightN !in Body.WEIGHT_KG, last = true) { weight = it.take(5) }
            }

            Small("Activity", top = 16)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Activity.entries.forEach { a -> Choice(a == activity, a.label, null) { activity = a } }
            }
            Text(activity.note, style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary, modifier = Modifier.padding(top = 6.dp, start = 2.dp))

            Small("Each week", top = 16)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pace.entries.forEach { p -> Choice(p == pace, p.label, null) { pace = p } }
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp), color = Thali.surfaceEdge)
            AnimatedContent(working, transitionSpec = { fadeIn() togetherWith fadeOut() }, contentKey = { it == null }, label = "working") { w ->
                if (w == null) {
                    Text(
                        "Fill in age, height and weight to see the working.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Thali.textSecondary,
                    )
                } else {
                    Working(w)
                }
            }
            if (working != null) {
                val logsWeight = latestKg == null || abs(latestKg - working.body.weightKg) >= 0.05
                Spacer(Modifier.height(14.dp))
                ThaliButton(
                    onClick = { onUse(Profile(sex, working.body.ageYears, working.body.heightCm, activity, pace), working.body.weightKg, working.suggested) },
                    enabled = working.suggested != currentTarget || logsWeight,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val kcal = Amounts.kcal(working.suggested.toDouble())
                    Text(
                        when {
                            working.suggested != currentTarget -> "Use $kcal kcal"
                            logsWeight -> "Log ${Weights.kg(working.body.weightKg)} kg · target stays $kcal"
                            else -> "Your target is $kcal kcal"
                        },
                    )
                }
                if (logsWeight && working.suggested != currentTarget) {
                    Text(
                        "Also logs ${Weights.kg(working.body.weightKg)} kg as today's weight.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Thali.textSecondary,
                        modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                    )
                }
            }
        }
    }
}

/** The sum, one line per step: what was done on the left, the running total on the right. */
@Composable
private fun Working(w: TargetWorking) = Column {
    val b = w.body
    Step("Resting burn", Amounts.kcal(w.bmr))
    Text(
        "10 × ${plain(b.weightKg)} kg + 6.25 × ${plain(b.heightCm)} cm − 5 × ${b.ageYears} " +
            (if (b.sex.constant >= 0) "+ ${plain(b.sex.constant)}" else "− ${plain(-b.sex.constant)}") +
            " (Mifflin–St Jeor)",
        style = MaterialTheme.typography.labelSmall,
        color = Thali.textSecondary,
        modifier = Modifier.padding(bottom = 8.dp),
    )
    Step("× ${plain(w.activity.factor)} ${w.activity.label.lowercase()}", Amounts.kcal(w.maintenance))
    if (w.pace != Pace.KEEP) {
        val kcal = w.pace.kcalPerDay
        Step(
            "${if (kcal < 0) "−" else "+"} ${Amounts.kcal(abs(kcal))} to ${w.pace.label.lowercase()} a week",
            Amounts.kcal(w.raw),
        )
    }
    if (w.raisedToBmr) {
        Text(
            "Raised to your resting burn: Scoopful won't suggest eating less than that. A faster pace needs more activity.",
            style = MaterialTheme.typography.labelSmall,
            color = Thali.textSecondary,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.Bottom) {
        Text("Suggested, to the nearest 10", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text("${Amounts.kcal(w.suggested.toDouble())} kcal", style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun Step(what: String, total: String) = Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).semantics(mergeDescendants = true) {}) {
    Text(what, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    Text(total, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Small(text: String, top: Int = 0) = Text(
    text,
    style = MaterialTheme.typography.labelMedium,
    color = Thali.textSecondary,
    modifier = Modifier.padding(top = top.dp, bottom = 8.dp, start = 2.dp).semantics { heading() },
)

@Composable
private fun Field(
    value: String,
    label: String,
    suffix: String,
    modifier: Modifier,
    bad: Boolean,
    decimal: Boolean = true,
    last: Boolean = false,
    onChange: (String) -> Unit,
) = OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(label) },
    suffix = { Text(suffix) },
    singleLine = true,
    isError = bad || (value.isNotBlank() && LabelForm.number(value) == null),
    // Words as well as the error colour (the accent text, which a focused field also wears).
    supportingText = when {
        value.isNotBlank() && LabelForm.number(value) == null -> ({ Text("Numbers only") })
        bad -> ({ Text("Out of range") })
        else -> null
    },
    keyboardOptions = KeyboardOptions(
        keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
        imeAction = if (last) ImeAction.Done else ImeAction.Next,
    ),
    modifier = modifier,
)

/** 170.0 → "170", 72.5 → "72.5", 1.375 → "1.375": no trailing zeros. */
internal fun plain(d: Double): String =
    if (d == Math.rint(d)) "%d".format(d.toLong()) else String.format(Locale.US, "%.3f", d).trimEnd('0').trimEnd('.')
