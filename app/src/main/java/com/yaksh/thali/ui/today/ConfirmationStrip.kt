package com.yaksh.thali.ui.today

import com.yaksh.thali.ui.lift
import com.yaksh.thali.ui.ThaliButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.yaksh.thali.ui.CountUp
import com.yaksh.thali.ui.IconBubble
import com.yaksh.thali.ui.LocalReduceMotion
import com.yaksh.thali.ui.Motion
import com.yaksh.thali.ui.pressScale
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import com.yaksh.thali.food.Condition
import com.yaksh.thali.food.Mark
import com.yaksh.thali.food.Watch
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
 * Plain chip with a tick: stated and matched. Saffron wash with a sparkle: something was assumed.
 * Saffron outline with a question mark: needs an answer before Save. The icon says it as well as
 * the colour. Chips arrive one after another; while a sentence is being read, shimmering
 * placeholders hold its place.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfirmationStrip(
    draft: Draft,
    parsing: Boolean,
    readBy: String?,
    actions: DraftActions,
    modifier: Modifier = Modifier,
    saveLabel: String = "Save to log",
    /** Health conditions ticked in About you (chunk 45): each chip shows what they'd watch, before saving. */
    conditions: Set<Condition> = emptySet(),
) {
    val shape = Thali.shapes.r(28.dp)
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp).lift(16.dp, shape, 0x40, inDark = true),
        color = Thali.surfaceRaised,
        contentColor = Thali.textPrimary,
        shape = shape,
        border = if (Thali.dark) BorderStroke(1.dp, Thali.surfaceEdge) else null,
    ) {
        Column(Modifier.padding(18.dp).animateContentSize(Motion.soft()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBubble(Icons.Rounded.AutoAwesome, size = 34.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(
                        when {
                            draft.isEmpty -> "Reading your meal…"
                            draft.items.size == 1 -> "Got it: 1 item"
                            else -> "Got it: ${draft.items.size} items"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        // A heading, and spoken as it changes: "Reading your meal…", then "Got it: 2 items".
                        modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
                    )
                    val note = if (parsing && !draft.isEmpty) "Reading the rest…" else readBy?.let { "Read by $it" }
                    note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary) }
                }
                if (!draft.isEmpty) {
                    // Read as the final total ("420 kcal"), not the counting figure.
                    val total = "${Amounts.kcal(draft.total.kcal)} kcal"
                    Row(Modifier.clearAndSetSemantics { contentDescription = total }, verticalAlignment = Alignment.CenterVertically) {
                        CountUp(draft.total.kcal, MaterialTheme.typography.headlineSmall) { Amounts.kcal(it) }
                        Text(" kcal", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                draft.items.forEachIndexed { i, item -> key(item.key) { Arriving(i) { DraftChip(item, actions, conditions) } } }
                if (parsing) repeat(if (draft.isEmpty) 3 else 1) { Placeholder(widths[it]) }
            }
            if (!draft.isEmpty) {
                if (!draft.canSave) {
                    Text("Tap the outlined item first", style = MaterialTheme.typography.labelMedium, color = Thali.accentText)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = actions::discard) { Text("Discard", color = Thali.textSecondary) }
                    Spacer(Modifier.weight(1f))
                    ThaliButton(
                        onClick = actions::save,
                        enabled = draft.canSave,
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  $saveLabel", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

private val widths = listOf(110.dp, 150.dp, 90.dp)

/** Fades and springs up into place, [index] steps after the strip appears; already there with animations removed. */
@Composable
private fun Arriving(index: Int, content: @Composable () -> Unit) {
    val still = LocalReduceMotion.current
    val state = remember { MutableTransitionState(still) }
    LaunchedEffect(Unit) {
        delay(index * 60L)
        state.targetState = true
    }
    AnimatedVisibility(state, enter = fadeIn() + scaleIn(Motion.bouncy(), initialScale = 0.8f) + slideInVertically { it / 2 }) { content() }
}

@Composable
private fun Placeholder(width: Dp) {
    Box(
        Modifier.width(width).height(46.dp).clip(Thali.shapes.r(14.dp)).background(Thali.surfaceEdge).shimmer(Thali.accent),
    )
}

@Composable
private fun DraftChip(item: DraftItem, actions: DraftActions, conditions: Set<Condition>) {
    var open by remember { mutableStateOf(false) }
    val state = item.state
    val source = remember { MutableInteractionSource() }
    Box {
        Surface(
            onClick = { open = true },
            interactionSource = source,
            // The outline says "answer this first" to the eye; this says it aloud.
            modifier = Modifier.pressScale(source).semantics {
                if (state == DraftState.NEEDS_INPUT) stateDescription = "Needs an answer"
            },
            shape = Thali.shapes.r(14.dp),
            color = if (state == DraftState.OK) Thali.surfaceEdge else Thali.accentWash,
            border = if (state == DraftState.NEEDS_INPUT) BorderStroke(1.5.dp, Thali.accent) else null,
        ) {
            Row(Modifier.padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    when {
                        state == DraftState.NEEDS_INPUT -> Icons.AutoMirrored.Rounded.HelpOutline
                        state == DraftState.OK -> Icons.Rounded.Check
                        else -> Icons.Rounded.AutoAwesome
                    },
                    contentDescription = null,
                    tint = if (state == DraftState.OK) Thali.textSecondary else Thali.accentText,
                    modifier = Modifier.size(16.dp),
                )
                Column(Modifier.padding(start = 8.dp).widthIn(max = 260.dp)) {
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
                    WatchTags(chipMarks(item, conditions), Modifier.padding(top = 4.dp))
                }
            }
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = Thali.surfaceRaised,
            shape = Thali.shapes.r(20.dp),
        ) {
            ChipMenu(item, actions, close = { open = false })
        }
    }
}

/**
 * What the ticked conditions would watch in this item, judged as it would be saved: its numbers per 100 g after any
 * sugar change ("kam cheeni") and its food's tags. Nothing until the food and amount are known.
 */
private fun chipMarks(item: DraftItem, conditions: Set<Condition>): List<Mark> {
    if (conditions.isEmpty()) return emptyList()
    val food = item.food ?: return emptyList()
    val e = item.estimate?.takeIf { it.grams > 0 } ?: return emptyList()
    return Watch.shown(Watch.marks(e.nutrients * (100 / e.grams), food.tags, item.unit), conditions)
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
                TextButton(onClick = { act { actions.setAmount(item.key, q, item.unit) } }, modifier = Modifier.semantics { this.selected = selected }) {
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
                modifier = Modifier.semantics { selected = current },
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
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).semantics { heading() },
)

private fun unitName(unit: String) = when (unit) {
    "piece" -> "pieces"
    "gram" -> "grams"
    "millilitre" -> "ml"
    else -> unit
}

private const val MAX_CANDIDATES = 6
