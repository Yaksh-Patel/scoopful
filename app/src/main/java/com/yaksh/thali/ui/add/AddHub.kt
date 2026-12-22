package com.yaksh.thali.ui.add

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yaksh.thali.food.MyFood
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.log.Meal
import com.yaksh.thali.log.MealCopy
import com.yaksh.thali.log.RecentFood
import com.yaksh.thali.log.Repeats
import com.yaksh.thali.ui.LocalReduceMotion
import com.yaksh.thali.ui.Motion
import com.yaksh.thali.ui.Pill
import com.yaksh.thali.ui.RoundButton
import com.yaksh.thali.ui.ThaliIcons
import com.yaksh.thali.ui.springClick
import com.yaksh.thali.ui.theme.Thali
import kotlinx.coroutines.delay
import java.time.LocalDate

/** Everything the hub can do; each closes it. Food lands on today's strip, to check and save as usual. */
class HubActions(
    val type: (String) -> Unit,
    val say: () -> Unit,
    val scan: () -> Unit,
    val photo: () -> Unit,
    val search: () -> Unit,
    val copy: () -> Unit,
    val pickDay: () -> Unit,
    val usual: (RecentFood) -> Unit,
    val mine: (MyFood) -> Unit,
)

/**
 * One place to add anything (chunk 27), from the + beside the tab bar on every tab: type it, say
 * it, scan a barcode, a photo (chunk 30), search the food list, copy a meal, a usual food or one of
 * the user's own foods. Today's type bar stays for the zero-tap path; this holds the rest.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddHub(
    meal: Meal,
    today: LocalDate,
    copy: MealCopy?,
    usuals: List<RecentFood>,
    mine: List<MyFood>,
    actions: HubActions,
    onClose: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Thali.surfaceRaised,
        contentColor = Thali.textPrimary,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
            Text("Add to ${Repeats.mealName(meal)}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            TypeField(actions.type)

            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Way(0, Icons.Rounded.Mic, "Say it", null, Modifier.weight(1f), onClick = actions.say)
                Way(1, ThaliIcons.Barcode, "Scan", "barcode", Modifier.weight(1f), onClick = actions.scan)
                Way(2, Icons.Rounded.PhotoCamera, "Photo", "of the plate", Modifier.weight(1f), onClick = actions.photo)
                Way(3, Icons.Rounded.Search, "Search", "food list", Modifier.weight(1f), onClick = actions.search)
            }

            Label("Copy a meal")
            // Pills draw 28 dp tall in a 48 dp target, so the rows need no gap of their own.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (copy != null) {
                    val from = if (copy.from == today.minusDays(1)) "yesterday" else copy.from.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
                    val n = copy.entries.size
                    Pill("Same as $from's ${Repeats.mealName(copy.meal)} · $n ${if (n == 1) "item" else "items"}", Modifier.minimumInteractiveComponentSize().springClick(onClick = actions.copy), icon = Icons.Rounded.History)
                }
                Pill("Pick a day…", Modifier.minimumInteractiveComponentSize().springClick(onClick = actions.pickDay), icon = Icons.Rounded.CalendarMonth)
            }

            if (usuals.isNotEmpty()) {
                Label("Your usual ${Repeats.mealName(meal)}")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    usuals.forEach { r ->
                        Pill(
                            Amounts.label(r.quantity, r.unit, r.name),
                            Modifier.minimumInteractiveComponentSize().springClick { actions.usual(r) }.border(1.dp, Thali.surfaceEdge, Thali.shapes.pill),
                            color = Thali.surface,
                            textColor = Thali.textPrimary,
                            icon = Icons.Rounded.Add,
                        )
                    }
                }
            }

            if (mine.isNotEmpty()) {
                Label("My foods")
                mine.forEachIndexed { i, f ->
                    if (i > 0) HorizontalDivider(color = Thali.surfaceEdge)
                    val kcal = Amounts.kcal(f.per100g.kcal)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            // "Poha, 130 kcal per 100 grams", not "slash".
                            .clearAndSetSemantics {
                                contentDescription = "${f.name}, $kcal kcal per 100 grams"
                                role = Role.Button
                                onClick { actions.mine(f); true }
                            }
                            .springClick { actions.mine(f) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(f.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text("$kcal kcal / 100 g", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                    }
                }
            }
        }
    }
}

/** "Type what you ate…": sent like Today's bar. */
@Composable
private fun TypeField(onSend: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val send = { if (text.isNotBlank()) onSend(text.trim()) }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        placeholder = { Text("Type what you ate…") },
        singleLine = true,
        shape = Thali.shapes.pill,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { send() }),
        trailingIcon = {
            // A 40 dp bubble in a 48 dp target (the 4 dp end padding it had is now the target's slack).
            RoundButton(
                Icons.AutoMirrored.Rounded.Send, "Add it", send, size = 40.dp,
                background = if (text.isNotBlank()) Thali.accentFill else Thali.surfaceEdge,
                tint = if (text.isNotBlank()) Thali.onAccentFill else Thali.textSecondary,
                enabled = text.isNotBlank(), modifier = Modifier.minimumInteractiveComponentSize(),
            )
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Thali.accent, unfocusedBorderColor = Thali.textSecondary,
            focusedContainerColor = Thali.surface, unfocusedContainerColor = Thali.surface,
        ),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    )
}

/** One way in: a tile with an icon bubble that rises into place a beat after the one before. */
@Composable
private fun Way(index: Int, icon: ImageVector, label: String, note: String?, modifier: Modifier, onClick: (() -> Unit)?) {
    val still = LocalReduceMotion.current
    val rise = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!still) {
            delay(40L * index)
            rise.animateTo(1f, Motion.bouncy())
        }
    }
    val enabled = onClick != null
    Column(
        modifier
            .graphicsLayer { alpha = rise.value.coerceIn(0f, 1f); translationY = (1f - rise.value) * 24.dp.toPx() }
            .background(Thali.surface, Thali.shapes.r(18.dp))
            // One node either way: "Scan, barcode", and still read as one when it can't be used.
            .then(if (enabled) Modifier.springClick(role = Role.Button, onClick = onClick!!) else Modifier.semantics(mergeDescendants = true) { disabled() })
            .padding(vertical = 12.dp)
            .alpha(if (enabled) 1f else 0.5f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(42.dp).background(Thali.accentWash, Thali.shapes.bubble), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Thali.accentText, modifier = Modifier.size(22.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp), textAlign = TextAlign.Center)
        Text(note ?: " ", style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Label(text: String) = Text(
    text,
    style = MaterialTheme.typography.labelLarge,
    color = Thali.textSecondary,
    modifier = Modifier.padding(top = 20.dp, bottom = 8.dp).semantics { heading() },
)
