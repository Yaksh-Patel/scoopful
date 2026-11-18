package com.yaksh.thali.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yaksh.thali.AppGraph
import com.yaksh.thali.food.Condition
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.theme.Thali
import kotlinx.coroutines.launch

/**
 * You → About you (chunk 45): health conditions to keep an eye on. A tick marks the foods worth watching when they're
 * logged and adds that condition's figures to Today; nothing else. The app sets no limits and reads nothing medical
 * into anything: the line at the bottom says so.
 */
@Composable
internal fun AboutYouPage() {
    val context = LocalContext.current
    val settings = remember { AppGraph.get(context).settings }
    val ticked by settings.conditions.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    Text(
        "Tick any you live with. Scoopful then marks the foods worth watching as you log them, and adds the figures " +
            "that matter to your day.",
        style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary,
        modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 14.dp),
    )
    ThaliCard {
        Column {
            Condition.entries.forEachIndexed { i, c ->
                val on = c in ticked
                Row(
                    Modifier.fillMaxWidth()
                        .toggleable(on, role = Role.Checkbox) { scope.launch { settings.setCondition(c, it) } }
                        .padding(start = 8.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Checkbox(
                        checked = on, onCheckedChange = null,
                        colors = CheckboxDefaults.colors(
                            checkedColor = Thali.accentFill, checkmarkColor = Thali.onAccentFill, uncheckedColor = Thali.textSecondary,
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    Column(Modifier.weight(1f).padding(start = 4.dp, top = 2.dp)) {
                        Text(c.label, style = MaterialTheme.typography.bodyLarge)
                        Text(c.turnsOn, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                    }
                }
                if (i < Condition.entries.lastIndex) HorizontalDivider(Modifier.padding(start = 56.dp, end = 16.dp), color = Thali.surfaceEdge)
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    Text(
        "Marks come from fixed amounts per 100 g (UK front-of-pack levels) and a list of salty and fried foods, never from a " +
            "guess. Not medical advice: check what's right for you with your doctor.",
        style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

/** You's summary line for About you: the ticked conditions, short. */
internal fun conditionsSummary(ticked: Set<Condition>): String =
    if (ticked.isEmpty()) "Health conditions: none ticked"
    else Condition.entries.filter { it in ticked }.joinToString(" · ") {
        when (it) {
            Condition.DIABETES -> "Diabetes"
            Condition.HIGH_BP -> "High BP"
            Condition.HIGH_CHOLESTEROL -> "High cholesterol"
        }
    }
