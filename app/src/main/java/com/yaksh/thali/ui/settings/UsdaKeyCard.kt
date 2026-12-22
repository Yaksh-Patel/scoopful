package com.yaksh.thali.ui.settings

import com.yaksh.thali.ui.ThaliButton
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yaksh.thali.AppGraph
import com.yaksh.thali.online.UsdaFoods
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.theme.Thali
import kotlinx.coroutines.launch

/**
 * You → Food data: the optional USDA key (2026-10-28). Without one, online search shares USDA's
 * DEMO_KEY (10 searches an hour); a free personal key gives 1,000. Same how-to as the model keys.
 */
@Composable
internal fun UsdaKeyCard() {
    val graph = AppGraph.get(LocalContext.current)
    val saved by graph.usdaKey.saved.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val uris = LocalUriHandler.current
    var pasted by remember { mutableStateOf("") }
    ThaliCard {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("USDA search key", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(
                if (saved) "Your own key is saved: 1,000 searches an hour."
                else "Optional. Without one, online search shares USDA's public key: 10 searches an hour.",
                style = MaterialTheme.typography.bodySmall, color = Thali.textSecondary, modifier = Modifier.padding(top = 4.dp),
            )
            if (!saved) {
                Column(
                    Modifier.fillMaxWidth().padding(top = 10.dp).background(Thali.surface, Thali.shapes.r(14.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("How to get a free key", style = MaterialTheme.typography.labelLarge)
                    Row {
                        Text("1. ", style = MaterialTheme.typography.bodySmall)
                        val site = UsdaFoods.KEY_URL.removePrefix("https://")
                        Text(
                            "Open $site ↗",
                            style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.Underline),
                            color = Thali.accentText,
                            // Spoken without the arrow, as a button, like the model keys' link.
                            modifier = Modifier
                                .clickable(onClickLabel = "Open in your browser", role = Role.Button) { runCatching { uris.openUri(UsdaFoods.KEY_URL) } }
                                .semantics { contentDescription = "Open $site" },
                        )
                    }
                    listOf(
                        "Type your first name, last name and email, and tap Sign up. No password or card.",
                        "The key shows on the page at once (and comes by email).",
                        "Copy it, come back here, paste it below and tap Save.",
                    ).forEachIndexed { i, step ->
                        Row {
                            Text("${i + 2}. ", style = MaterialTheme.typography.bodySmall)
                            Text(step, style = MaterialTheme.typography.bodySmall, color = Thali.textSecondary)
                        }
                    }
                }
                OutlinedTextField(
                    value = pasted, onValueChange = { pasted = it.trim() },
                    label = { Text("USDA API key") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Spacer(Modifier.weight(1f))
                if (saved) TextButton(onClick = { scope.launch { graph.usdaKey.remove() } }) { Text("Remove key", color = Thali.textSecondary) }
                else ThaliButton(onClick = { scope.launch { graph.usdaKey.save(pasted); pasted = "" } }, enabled = pasted.length >= 20) { Text("Save") }
            }
        }
    }
}
