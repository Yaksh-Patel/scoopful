package com.yaksh.thali.ui.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yaksh.thali.food.Candidate
import com.yaksh.thali.food.MatchResult
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.log.Draft
import com.yaksh.thali.log.DraftItem
import com.yaksh.thali.log.DraftState
import com.yaksh.thali.parse.PortionBasis
import com.yaksh.thali.ui.theme.Thali

/** What a chip's menu can do. Every correction is chip tap + one menu tap (CLAUDE.md rule 5). */
interface DraftActions {
    /** The item sheet for a chip; [search] opens it on the food search. */
    fun open(key: Long, search: Boolean)
    fun pick(key: Long, candidate: Candidate)
    fun setAmount(key: Long, quantity: Double, unit: String)
    fun remove(key: Long)
    fun discard()
    fun save()
}

/**
 * Parsed items as chips above the input bar, before anything is logged (UI-PLAN screen 2).
 * Plain chip: stated and matched. Saffron wash: something was assumed. Saffron outline: needs an
 * answer before Save.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfirmationStrip(draft: Draft, actions: DraftActions, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Thali.surfaceRaised,
        contentColor = Thali.textPrimary,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                draft.items.forEach { DraftChip(it, actions) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${Amounts.kcal(draft.total.kcal)} kcal", style = MaterialTheme.typography.titleMedium)
                    if (!draft.canSave) {
                        Text("Tap the outlined item first", style = MaterialTheme.typography.labelMedium, color = Thali.accentText)
                    }
                }
                TextButton(onClick = actions::discard) { Text("Discard", color = Thali.textSecondary) }
                Button(onClick = actions::save, enabled = draft.canSave, colors = Thali.buttonColors()) { Text("Save") }
            }
        }
    }
}

@Composable
private fun DraftChip(item: DraftItem, actions: DraftActions) {
    var open by remember { mutableStateOf(false) }
    val state = item.state
    Box {
        Surface(
            onClick = { open = true },
            shape = RoundedCornerShape(12.dp),
            color = if (state == DraftState.OK) Thali.surfaceEdge else Thali.accentWash,
            border = if (state == DraftState.NEEDS_INPUT) BorderStroke(1.5.dp, Thali.accent) else null,
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).widthIn(max = 280.dp)) {
                Text(
                    item.food?.let { Amounts.label(item.quantity, item.unit, it.name) }
                        ?: "${Amounts.amount(item.quantity, item.unit)} ${item.parsed.name}",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    chipNote(item),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state == DraftState.OK) Thali.textSecondary else Thali.accentText,
                )
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = Thali.surfaceRaised) {
            ChipMenu(item, actions, close = { open = false })
        }
    }
}

private fun chipNote(item: DraftItem): String {
    item.question?.let { return it }
    val kcal = "${Amounts.kcal(item.estimate!!.nutrients.kcal)} kcal"
    if (item.confirmed) return kcal
    return when {
        // A partial match can be the only candidate: still a guess, so still asked.
        item.match is MatchResult.Ambiguous -> when (val others = item.candidates.size - 1) {
            0 -> "$kcal · is this the dish?"
            1 -> "$kcal · or 1 other"
            else -> "$kcal · or $others others"
        }
        item.parsed.basis == PortionBasis.ASSUMED -> "$kcal · usual amount"
        item.parsed.basis == PortionBasis.VAGUE -> "$kcal · rough amount"
        else -> kcal
    }
}

/** Amounts on top (the commonest fix), then which food, then remove. */
@Composable
private fun ChipMenu(item: DraftItem, actions: DraftActions, close: () -> Unit) {
    fun act(block: () -> Unit) { block(); close() }

    if (item.food != null && item.estimate != null) {
        MenuLabel("How many ${unitName(item.unit)}?")
        Row(Modifier.padding(horizontal = 8.dp)) {
            item.quantityChoices().forEach { q ->
                val selected = q == item.quantity
                TextButton(onClick = { act { actions.setAmount(item.key, q, item.unit) } }) {
                    Text(Amounts.quantity(q), color = if (selected) Thali.accentText else Thali.textPrimary)
                }
            }
        }
    }
    val units = item.unitChoices()
    if (item.food != null && item.estimate == null) {
        MenuLabel(if (units.isEmpty()) "No measure known for this food yet" else "Log it as")
        units.forEach { u ->
            val q = DraftItem.defaultQuantity(u)
            DropdownMenuItem(text = { Text(Amounts.measure(q, u)) },
                onClick = { act { actions.setAmount(item.key, q, u) } })
        }
    }
    if (item.candidates.isNotEmpty()) {
        MenuLabel("Which one?")
        item.candidates.take(MAX_CANDIDATES).forEach { c ->
            val current = c.code == item.food?.code
            DropdownMenuItem(
                text = { Text(Amounts.foodLabel(c.name), color = if (current) Thali.accentText else Thali.textPrimary) },
                onClick = { act { actions.pick(item.key, c) } },
            )
        }
    }
    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = Thali.surfaceEdge)
    if (item.food == null) {
        // Not found, or the preselected food failed to load: search is the way in.
        DropdownMenuItem(text = { Text("Search the food list", color = Thali.accentText) },
            onClick = { act { actions.open(item.key, search = true) } })
    } else {
        DropdownMenuItem(
            text = { Text(if (item.candidates.isEmpty()) "Not this dish?" else "Something else…") },
            onClick = { act { actions.open(item.key, search = true) } },
        )
        DropdownMenuItem(text = { Text("More…") }, onClick = { act { actions.open(item.key, search = false) } })
    }
    DropdownMenuItem(text = { Text("Remove", color = Thali.textSecondary) }, onClick = { act { actions.remove(item.key) } })
}

@Composable
private fun MenuLabel(text: String) = Text(
    text,
    style = MaterialTheme.typography.labelMedium,
    color = Thali.textSecondary,
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
)

private fun unitName(unit: String) = when (unit) {
    "piece" -> "pieces"
    "gram" -> "grams"
    "millilitre" -> "ml"
    else -> unit
}

private const val MAX_CANDIDATES = 6
