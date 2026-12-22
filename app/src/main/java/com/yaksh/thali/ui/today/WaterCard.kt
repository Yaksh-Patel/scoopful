package com.yaksh.thali.ui.today

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yaksh.thali.log.Water
import com.yaksh.thali.ui.RoundButton
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.theme.Thali

/**
 * Water on Today (chunk 32): + adds one of the user's glasses, − takes one off (a button, not a
 * long-press: nobody found that, 2026-10-28). Drops fill one per glass up to [DROPS]; past that the
 * count says it.
 */
@Composable
fun WaterCard(ml: Double, glassMl: Double, onGlass: (up: Boolean) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val glasses = Water.glasses(ml, glassMl)
    val summary = when {
        ml <= 0 -> "Tap + for each glass"
        else -> "${glasses} ${if (glasses == 1) "glass" else "glasses"} · ${Water.litres(ml)}"
    }
    // Read aloud without the "+", the dot or the unit letters: "Water, 3 glasses, 750 millilitres".
    val spoken = when {
        ml <= 0 -> "Water, none yet"
        else -> "Water, ${glasses} ${if (glasses == 1) "glass" else "glasses"}, ${spokenVolume(Water.litres(ml))}"
    }
    ThaliCard(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = spoken; heading() }) {
                Text("Water", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                Text(summary, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 6.dp)) {
                    repeat(DROPS) { i -> Drop(filled = i < glasses) }
                }
            }
            // The − button keeps its 44 dp look in a 48 dp touch target; the gaps either side are 2 dp narrower to
            // match, so nothing moves.
            Spacer(Modifier.width(6.dp))
            RoundButton(
                Icons.Rounded.Remove, "Remove a glass of water",
                onClick = { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); onGlass(false) },
                modifier = Modifier.minimumInteractiveComponentSize(),
                size = 44.dp, background = Thali.surfaceEdge, tint = Thali.textPrimary, enabled = ml > 0,
            )
            Spacer(Modifier.width(6.dp))
            RoundButton(
                Icons.Rounded.Add, "Add a glass of water",
                onClick = { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); onGlass(true) },
                size = 48.dp, background = Thali.accentFill, tint = Thali.onAccentFill,
            )
        }
    }
}

/** "750 ml" → "750 millilitres", "1.5 l" → "1.5 litres", "1 l" → "1 litre". */
private fun spokenVolume(shown: String): String = when {
    shown.endsWith(" ml") -> shown.removeSuffix(" ml") + " millilitres"
    shown == "1 l" -> "1 litre"
    shown.endsWith(" l") -> shown.removeSuffix(" l") + " litres"
    else -> shown
}

@Composable
private fun Drop(filled: Boolean) {
    val tint by animateColorAsState(if (filled) Thali.accent else Thali.surfaceEdge, label = "drop")
    Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
}

private const val DROPS = 8
