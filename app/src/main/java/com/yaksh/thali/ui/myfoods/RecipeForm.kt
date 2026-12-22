package com.yaksh.thali.ui.myfoods

import com.yaksh.thali.ui.ThaliButton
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yaksh.thali.food.Candidate
import com.yaksh.thali.food.Food
import com.yaksh.thali.food.LabelForm
import com.yaksh.thali.food.MyFood
import com.yaksh.thali.food.Nutrition
import com.yaksh.thali.food.Portions
import com.yaksh.thali.food.Recipe
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.log.DraftItem
import com.yaksh.thali.ui.Choice
import com.yaksh.thali.ui.RoundButton
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.springClick
import com.yaksh.thali.ui.theme.Thali
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A home recipe (chunk 35): ingredients from the food list with their amounts, how many servings it
 * makes, and optionally what the cooked dish weighs. Saved as one of the user's foods, per 100 g and
 * per serving, with every number from the food data ([Recipe.make]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecipeForm(
    editing: MyFood?,
    sizes: Map<String, Double>,
    search: suspend (String) -> List<Candidate>,
    foods: suspend (Collection<String>) -> Map<String, Food>,
    onSave: (name: String, recipe: Recipe, servingUnit: String) -> Unit,
    onCancel: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val start = editing?.recipe
    var name by remember { mutableStateOf(editing?.name.orEmpty()) }
    var servings by remember { mutableStateOf(start?.servings?.let(LabelForm::plain) ?: "4") }
    var cooked by remember { mutableStateOf(start?.cookedGrams?.let(LabelForm::plain).orEmpty()) }
    var unit by remember { mutableStateOf(editing?.servingUnit ?: "plate") }
    val parts = remember { mutableStateListOf<Recipe.Part>().apply { start?.parts?.let(::addAll) } }
    val loaded = remember { mutableStateMapOf<String, Food>() }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Candidate>>(emptyList()) }
    /** The query [results] are for, so "nothing found" waits for the search rather than flashing while typing. */
    var searched by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { if (parts.isNotEmpty()) loaded.putAll(foods(parts.map { it.code })) }
    LaunchedEffect(query) {
        if (query.isBlank()) { results = emptyList(); searched = ""; return@LaunchedEffect }
        delay(200)
        results = search(query).filterNot { it.code == editing?.code }.take(6)
        searched = query
    }

    val recipe = Recipe(parts.toList(), LabelForm.number(servings) ?: 0.0, LabelForm.number(cooked)?.takeIf { it > 0 })
    val made = recipe.make(loaded, sizes)
    val missing = buildList {
        if (name.isBlank()) add("a name")
        if (parts.isEmpty()) add("an ingredient")
        if ((LabelForm.number(servings) ?: 0.0) <= 0) add("how many servings")
        if (parts.any { it.code !in loaded }) add("an ingredient that's no longer in the list removed")
    }

    Column(Modifier.verticalScroll(rememberScrollState()).imePadding()) {
        Text(if (editing == null) "A home recipe" else "Edit recipe", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        Text(
            "What goes into the pot, from the food list. Saved as one of your foods, so “1 katori of it” logs a share of the whole.",
            style = MaterialTheme.typography.bodySmall, color = Thali.textSecondary, modifier = Modifier.padding(top = 4.dp),
        )
        OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))

        Section("Ingredients")
        if (parts.isNotEmpty()) {
            ThaliCard {
                parts.forEachIndexed { i, p ->
                    Ingredient(p, loaded[p.code], sizes, onChange = { parts[i] = it }, onRemove = { parts.removeAt(i) })
                    if (i < parts.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = Thali.surfaceEdge)
                }
            }
        }
        OutlinedTextField(
            query, { query = it },
            label = { Text(if (parts.isEmpty()) "Add an ingredient: onion, toor dal, ghee…" else "Add another") },
            singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        )
        results.forEach { c ->
            Text(
                c.name, style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth().springClick {
                    scope.launch {
                        val food = foods(listOf(c.code))[c.code] ?: return@launch
                        loaded[c.code] = food
                        val u = firstUnit(food, sizes)
                        parts.add(Recipe.Part(c.code, Amounts.foodLabel(food.name), DraftItem.defaultQuantity(u), u))
                        query = ""
                    }
                }.padding(vertical = 12.dp, horizontal = 4.dp),
            )
        }
        if (query.isNotBlank() && searched == query && results.isEmpty()) {
            Text(
                "Nothing in the food list matches “${query.trim()}”. Try a shorter word, or another name for it.",
                style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary, modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
            )
        }

        Section("Makes")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(servings, { servings = it }, label = { Text("Servings") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            OutlinedTextField(cooked, { cooked = it }, label = { Text("Cooked weight") }, suffix = { Text("g") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
        }
        Text(
            "Optional: weigh the cooked dish (without the pot). Water taken up or boiled off changes what a katori holds.",
            style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary, modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            "One serving is a", style = MaterialTheme.typography.labelLarge, color = Thali.textSecondary,
            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp).semantics { heading() },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MyFood.SERVING_UNITS.forEach { u -> Choice(u == unit, u, null) { unit = u } }
        }

        made?.let { m ->
            val n = m.per100g * (m.servingGrams / 100)
            ThaliCard(Modifier.padding(top = 14.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("1 $unit = ${Amounts.grams(m.servingGrams)} g · ${Amounts.kcal(n.kcal)} kcal", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "protein ${Amounts.grams(n.proteinG)} g · carbs ${Amounts.grams(n.carbG)} g · fat ${Amounts.grams(n.fatG)} g\n" +
                            "fibre ${Amounts.fibre(n.fibreG)} · cholesterol ${Amounts.cholesterol(n.cholesterolMg)}",
                        style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary, modifier = Modifier.padding(top = 4.dp),
                    )
                    Text(
                        "The whole dish: ${Amounts.grams(m.totalGrams)} g, ${Amounts.kcal(m.whole.kcal)} kcal" +
                            if (m.totalGrams != m.rawGrams) " (raw ingredients ${Amounts.grams(m.rawGrams)} g)" else "",
                        style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
        if (missing.isNotEmpty()) {
            Text("Still needed: ${missing.joinToString(", ")}.", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary, modifier = Modifier.padding(top = 12.dp))
        }

        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onCancel) { Text("Cancel", color = Thali.textSecondary) }
            onDelete?.let { TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = Thali.textSecondary) } }
            Spacer(Modifier.weight(1f))
            ThaliButton(onClick = { onSave(name, recipe, unit) }, enabled = missing.isEmpty() && made != null) { Text("Save") }
        }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${name.trim().ifEmpty { "this recipe" }}?") },
            text = { Text("It won't be offered any more. What you've already logged keeps its numbers.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/** One ingredient: name, −/+ amount, its units, and what it comes to. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ingredient(p: Recipe.Part, food: Food?, sizes: Map<String, Double>, onChange: (Recipe.Part) -> Unit, onRemove: () -> Unit) {
    val est = food?.let { Nutrition.estimate(it, p.quantity, p.unit, sizes = sizes) }
    Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    est?.let { e ->
                        val grams = if (p.unit == "gram") "" else " · ${Amounts.grams(e.grams)} g"
                        "${Amounts.measure(p.quantity, p.unit)}$grams · ${Amounts.kcal(e.nutrients.kcal)} kcal"
                    }
                        ?: if (food == null) "No longer in the food list: remove it" else "Pick a measure",
                    style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary,
                )
            }
            RoundButton(Icons.Rounded.Remove, "Less ${p.name}", { onChange(p.copy(quantity = DraftItem.stepped(p.quantity, p.unit, up = false))) }, size = 36.dp, background = Thali.surfaceEdge)
            Spacer(Modifier.width(6.dp))
            RoundButton(Icons.Rounded.Add, "More ${p.name}", { onChange(p.copy(quantity = DraftItem.stepped(p.quantity, p.unit, up = true))) }, size = 36.dp, background = Thali.surfaceEdge)
            Spacer(Modifier.width(2.dp))
            RoundButton(Icons.Rounded.Close, "Remove ${p.name}", onRemove, size = 36.dp, tint = Thali.textSecondary, background = Thali.surfaceRaised)
        }
        food?.let { f ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                Portions.unitsFor(f, sizes).forEach { u ->
                    Choice(u == p.unit, if (u == "gram") "grams" else u, null) { onChange(p.copy(quantity = DraftItem.defaultQuantity(u), unit = u)) }
                }
            }
        }
    }
}

/** Grams unless the food has its own item ("onion", "egg"): recipes are mostly weighed or counted. */
private fun firstUnit(food: Food, sizes: Map<String, Double>): String {
    val units = Portions.unitsFor(food, sizes)
    return Portions.canonicalUnit(food.servingUnit)?.takeIf { it in units && it !in Portions.HOUSEHOLD_CONTAINERS } ?: "gram"
}

@Composable
private fun Section(title: String) = Text(
    title, style = MaterialTheme.typography.labelLarge, color = Thali.textSecondary,
    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() },
)
