package com.yaksh.thali.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yaksh.thali.ui.KatoriDrawing
import com.yaksh.thali.ui.Pill
import com.yaksh.thali.ui.springClick
import com.yaksh.thali.ui.theme.Thali

/** Things to try, tapped into the input bar. Written as people say them, Hinglish included. */
private val SUGGESTIONS = listOf("2 roti, dal tadka", "1 bowl poha", "masala chai, kam cheeni", "aadha katori rajma chawal")

/**
 * An empty day: the heaped katori (the app icon) with steam rising, and a few sentences to try.
 * Without a parser, typing searches the food list, so it says that instead and offers nothing to try.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmptyPlate(parserReady: Boolean, onSuggestion: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        KatoriDrawing(Modifier.size(190.dp).clearAndSetSemantics { })
        Text("Your plate is empty", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
        Text(
            if (parserReady) "Say or type what you ate, the way you'd tell a friend." else "Type a food to find it in the food list.",
            style = MaterialTheme.typography.bodyMedium,
            color = Thali.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp, start = 24.dp, end = 24.dp),
        )
        if (parserReady) {
            FlowRow(
                Modifier.padding(top = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SUGGESTIONS.forEach { s ->
                    Pill(
                        s,
                        modifier = Modifier.springClick { onSuggestion(s) },
                        color = Thali.surfaceRaised,
                        textColor = Thali.textPrimary,
                        icon = Icons.Rounded.AutoAwesome,
                    )
                }
            }
        }
    }
}
