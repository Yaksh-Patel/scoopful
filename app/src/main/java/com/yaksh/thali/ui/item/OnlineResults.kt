package com.yaksh.thali.ui.item

import com.yaksh.thali.ui.ThaliButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.online.BarcodeLookup
import com.yaksh.thali.online.FoodOrigin
import com.yaksh.thali.online.OnlineFood
import com.yaksh.thali.online.OnlineSearch
import com.yaksh.thali.ui.theme.Thali

/**
 * Online results for what was typed: USDA's general foods and dishes, then Open Food Facts' packets.
 * Picking one opens the add-a-food form filled with its numbers, for the user to check and save;
 * nothing is logged from here directly.
 */
@Composable
internal fun OnlineResults(
    query: String,
    /** Null while searching. */
    result: OnlineSearch?,
    onPick: (OnlineFood) -> Unit,
    onRetry: () -> Unit,
    /** "Add it yourself": the add-a-food form with [query] as its name, when nothing usable came back. */
    onAdd: () -> Unit,
    onBack: () -> Unit,
) {
    Text("Online", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
    Text(
        "Foods matching “$query”, per 100 g. Pick one to check its numbers before it's saved.",
        style = MaterialTheme.typography.bodySmall,
        color = Thali.textSecondary,
        modifier = Modifier.padding(top = 4.dp),
    )
    when (result) {
        null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Thali.accent, modifier = Modifier.semantics { contentDescription = "Searching online" })
        }
        // Offline, rate-limited or a failed request: the message says which and what to do; both ways on are here.
        is OnlineSearch.Failed -> {
            Message(result.message)
            Row {
                TextButton(onClick = onRetry) { Text("Try again", color = Thali.accentText) }
                TextButton(onClick = onAdd) { Text("Add it yourself", color = Thali.accentText) }
            }
        }
        is OnlineSearch.Found -> {
            result.unavailable.forEach { Text(it, style = MaterialTheme.typography.labelMedium, color = Thali.accentText, modifier = Modifier.padding(top = 8.dp)) }
            if (result.foods.isEmpty()) {
                Message("Nothing with nutrition numbers for “$query”. Try the brand and product name, or add it from the label.")
                TextButton(onClick = onAdd) { Text("Add it yourself", color = Thali.accentText) }
            } else LazyColumn(Modifier.heightIn(max = 400.dp).padding(top = 8.dp)) {
                FoodOrigin.entries.sortedBy { it != FoodOrigin.USDA }.forEach { origin ->
                    val group = result.foods.filter { it.origin == origin }
                    if (group.isNotEmpty()) {
                        item(key = "head-$origin") {
                            Text(
                                if (origin == FoodOrigin.USDA) "General foods · USDA" else "Packets · Open Food Facts",
                                style = MaterialTheme.typography.labelLarge, color = Thali.textSecondary,
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp).semantics { heading() },
                            )
                        }
                        items(group, key = { "${it.origin}-${it.code}" }) { f -> Product(f) { onPick(f) } }
                    }
                }
            }
            if (result.skipped > 0) {
                Text(
                    "${result.skipped} more left out: no name or no nutrition numbers.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Thali.textSecondary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("Back", color = Thali.textSecondary) }
        Spacer(Modifier.weight(1f))
        Text("USDA (public domain) · © Open Food Facts, ODbL", style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
    }
}

/**
 * A scanned barcode while it's looked up, or when there's nothing to fill the form with. A saved
 * food or a product with numbers never shows here: the sheet moves straight on.
 */
@Composable
internal fun BarcodeResult(
    code: String,
    /** Null while looking up. */
    result: BarcodeLookup?,
    /** "Add it from the label", with the product's name when Open Food Facts has one; [photo]: start with the camera. */
    onAdd: (name: String?, photo: Boolean) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Text("Barcode $code", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
    when (result) {
        is BarcodeLookup.NotFound, is BarcodeLookup.NoNumbers -> {
            val name = (result as? BarcodeLookup.NoNumbers)?.name
            Message(
                (if (result is BarcodeLookup.NotFound) "Neither Open Food Facts nor USDA has this packet yet."
                else "Open Food Facts has ${name ?: "this packet"}, but without nutrition numbers.") +
                    " Photograph its nutrition table and check the numbers: scanning it again will find it.",
            )
            ThaliButton(onClick = { onAdd(name, true) }) { Text("Photograph the label") }
            TextButton(onClick = { onAdd(name, false) }) { Text("Type it in instead", color = Thali.accentText) }
        }
        is BarcodeLookup.Failed -> {
            Message(result.message)
            TextButton(onClick = onRetry) { Text("Try again", color = Thali.accentText) }
        }
        else -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Thali.accent, modifier = Modifier.semantics { contentDescription = "Looking up the barcode" })
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("Back", color = Thali.textSecondary) }
        Spacer(Modifier.weight(1f))
        Text("USDA FoodData Central (public domain) · © Open Food Facts, ODbL", style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
    }
}

@Composable
private fun Product(f: OnlineFood, pick: () -> Unit) {
    // One description for the row ("Amul butter, 100 g, 720 kcal per 100 grams, carbs missing"), read once.
    val spoken = listOfNotNull(f.displayName, f.quantity, "${Amounts.kcal(f.kcal)} kcal per 100 grams", note(f)?.lowercase()).joinToString(", ")
    Row(
        Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                onClick(label = "check its numbers") { pick(); true }
            }
            .clickable(onClick = pick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(f.displayName, style = MaterialTheme.typography.bodyLarge)
            f.quantity?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary) }
            note(f)?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Thali.accentText) }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("${Amounts.kcal(f.kcal)} kcal", style = MaterialTheme.typography.bodyLarge)
            Text("per 100 g", style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary)
        }
    }
}

/** "Carbs missing", or "Numbers don't add up" when energy disagrees with the macros. */
private fun note(f: OnlineFood): String? {
    val missing = listOf("protein" to f.proteinG, "carbs" to f.carbG, "fat" to f.fatG).filter { it.second == null }.map { it.first }
    return when {
        missing.isNotEmpty() -> missing.joinToString(" and ").replaceFirstChar(Char::uppercase) + " missing"
        !f.addsUp -> "Numbers don't add up"
        else -> null
    }
}

@Composable
private fun Message(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = Thali.textSecondary,
    modifier = Modifier.padding(vertical = 16.dp),
)
