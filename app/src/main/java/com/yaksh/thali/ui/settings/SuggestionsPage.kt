package com.yaksh.thali.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yaksh.thali.AppGraph
import com.yaksh.thali.ui.SectionTitle
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.theme.Thali
import kotlinx.coroutines.launch

/** You → Meal suggestions (chunk 37): the card on Today on or off, and the meals hidden from it, each one tap back. */
@Composable
internal fun SuggestionsPage() {
    val context = LocalContext.current
    val settings = remember { AppGraph.get(context).settings }
    val on by settings.suggestionsOn.collectAsStateWithLifecycle()
    val hidden by settings.hiddenMeals.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    ThaliCard {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Suggest the next meal", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "A card on Today with a meal you've cooked before and haven't had for the longest, so everything " +
                        "comes round before anything repeats. It needs a couple of weeks of logged meals to start.",
                    style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary,
                )
            }
            Switch(
                checked = on,
                onCheckedChange = { want -> scope.launch { settings.setSuggestionsOn(want) } },
                colors = SwitchDefaults.colors(checkedTrackColor = Thali.accentFill, checkedThumbColor = Thali.onAccentFill, checkedBorderColor = Thali.accentFill),
            )
        }
    }

    SectionTitle("Never suggested")
    if (hidden.isEmpty()) {
        Text(
            "Nothing hidden. \"Don't suggest this\" on the card's ⋮ menu puts a meal here.",
            style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary, modifier = Modifier.padding(horizontal = 4.dp),
        )
    } else {
        ThaliCard {
            val rows = hidden.entries.sortedBy { it.value.lowercase() }
            rows.forEachIndexed { i, (key, label) ->
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    TextButton(onClick = { scope.launch { settings.setMealHidden(key, label, false) } }) { Text("Suggest again") }
                }
                if (i < rows.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Thali.surfaceEdge)
            }
        }
    }
}
