package com.yaksh.thali.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yaksh.thali.food.Condition
import com.yaksh.thali.food.Mark
import com.yaksh.thali.food.Watch
import com.yaksh.thali.food.WatchDay
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.log.Amounts.plural
import com.yaksh.thali.log.LogEntry
import com.yaksh.thali.ui.theme.Thali

/**
 * A day's watch (chunk 45): the conditions ticked in About you and each logged food's tags. Only made when something is
 * ticked, so a day with nothing ticked draws exactly as before.
 */
data class DayWatch(val conditions: Set<Condition>, val tags: Map<String, Set<String>>) {
    fun marks(e: LogEntry): List<Mark> = Watch.shown(Watch.marks(e, tags[e.foodCode].orEmpty()), conditions)
}

/**
 * Small tags saying why a food is worth watching: "High sugar", "Salty". In the accent's own wash and ink, the colours
 * the app uses for a nudge, never red: it's a note, not a scolding.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WatchTags(marks: List<Mark>, modifier: Modifier = Modifier) {
    if (marks.isEmpty()) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        marks.forEach { m ->
            Text(
                m.label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Thali.accentText,
                maxLines = 1,
                modifier = Modifier.background(Thali.accentWash, Thali.shapes.pill).padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
    }
}

/**
 * What the ticked conditions add to the day, under the hero: free sugar for diabetes, salty items for high BP,
 * saturated fat for high cholesterol. Plain figures in ink, as fibre and cholesterol are; a sum leaves out items with no
 * figure and says how many.
 */
@Composable
fun WatchFigures(day: WatchDay, conditions: Set<Condition>, modifier: Modifier = Modifier) {
    val cells = buildList {
        if (Condition.DIABETES in conditions) add(Triple("Free sugar", Amounts.fibre(day.freeSugarG), null))
        if (Condition.HIGH_BP in conditions) add(Triple("Salty items", "${day.saltyItems}", null))
        if (Condition.HIGH_CHOLESTEROL in conditions) add(
            Triple(
                "Sat fat", Amounts.fibre(day.satFatG),
                if (day.satFatG != null && day.satFatUnknown > 0) "${plural(day.satFatUnknown, "item")} unknown" else null,
            ),
        )
    }
    if (cells.isEmpty()) return
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        cells.forEach { (label, value, note) ->
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull("$label ${spokenUnits(value)}", note).joinToString(", ")
            }) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                Text(value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 2.dp))
                note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary, modifier = Modifier.padding(top = 2.dp)) }
            }
        }
        // One or two cells keep their width, like the fibre row's.
        repeat(3 - cells.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
    }
}
