package com.yaksh.thali.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.ui.theme.Thali

private data class Macro(val label: String, val grams: Double, val color: Color)

/**
 * Protein / carbs / fat: grams and share of energy as text, then one bar of where the energy
 * comes from. Colour never carries identity alone: every value has its name beside its swatch, and
 * the text stays in text colours. The bar is decoration for sighted skimming; the text says it all.
 */
@Composable
fun MacroStrip(total: Nutrients, modifier: Modifier = Modifier) {
    val macros = listOf(
        Macro("Protein", total.proteinG, Thali.protein),
        Macro("Carbs", total.carbG, Thali.carbs),
        Macro("Fat", total.fatG, Thali.fat),
    )
    val split = total.energySplit()
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            macros.forEachIndexed { i, m ->
                Column {
                    Text("${Amounts.grams(m.grams)} g", style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).background(m.color, RoundedCornerShape(2.dp)))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (split != null) "${m.label} · ${split[i]}%" else m.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = Thali.textSecondary,
                        )
                    }
                }
            }
        }
        if (split != null) {
            Spacer(Modifier.height(10.dp))
            // Rounded outer ends only; 2 dp of surface between segments (dataviz mark spec).
            Row(
                Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).clearAndSetSemantics { },
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                macros.forEachIndexed { i, m ->
                    if (split[i] > 0) Box(Modifier.weight(split[i].toFloat()).fillMaxHeight().background(m.color))
                }
            }
        }
    }
}
