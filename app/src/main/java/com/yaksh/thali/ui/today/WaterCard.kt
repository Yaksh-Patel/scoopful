package com.yaksh.thali.ui.today

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yaksh.thali.log.Water
import com.yaksh.thali.ui.RoundButton
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.theme.Thali

/**
 * Water on Today (chunk 32): the + adds one of the user's glasses, a long-press anywhere on the
 * card takes one off. Drops fill one per glass up to [DROPS]; past that the count says it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WaterCard(ml: Double, glassMl: Double, onGlass: (up: Boolean) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val glasses = Water.glasses(ml, glassMl)
    val summary = when {
        ml <= 0 -> "Tap + for each glass"
        else -> "${glasses} ${if (glasses == 1) "glass" else "glasses"} · ${Water.litres(ml)}"
    }
    ThaliCard(modifier) {
        Row(
            Modifier.fillMaxWidth()
                .combinedClickable(onClick = {}, onLongClick = {
                    if (ml > 0) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onGlass(false)
                    }
                })
                .semantics(mergeDescendants = true) {
                    contentDescription = "Water, $summary"
                    customActions = listOf(CustomAccessibilityAction("Remove a glass") { onGlass(false); true })
                }
                .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Water", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                Text(summary, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 6.dp)) {
                    repeat(DROPS) { i -> Drop(filled = i < glasses) }
                }
            }
            Spacer(Modifier.width(12.dp))
            RoundButton(
                Icons.Rounded.Add, "Add a glass of water",
                onClick = { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); onGlass(true) },
                size = 48.dp, background = Thali.accentFill, tint = Thali.onAccentFill,
            )
        }
    }
}

@Composable
private fun Drop(filled: Boolean) {
    val tint by animateColorAsState(if (filled) Thali.accent else Thali.surfaceEdge, label = "drop")
    Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
}

private const val DROPS = 8
