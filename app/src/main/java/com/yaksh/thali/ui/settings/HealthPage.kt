package com.yaksh.thali.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yaksh.thali.AppGraph
import com.yaksh.thali.health.HealthSync
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.theme.Thali
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * You → Health Connect (chunk 34): one switch. Turning it on asks Health Connect for its two
 * permissions; refused, the switch stays off and the page says so.
 */
@Composable
internal fun HealthPage() {
    val context = LocalContext.current
    val graph = remember { AppGraph.get(context) }
    val on by graph.settings.healthConnect.collectAsStateWithLifecycle()
    val last by graph.health.last.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<String?>(null) }
    val available = remember { graph.health.available() }

    fun start() = scope.launch {
        graph.settings.setHealthConnect(true)
        graph.health.sync()
    }
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (granted.containsAll(HealthSync.PERMISSIONS)) {
            note = null
            start()
        } else {
            note = "Health Connect said no. Allow Scoopful in Health Connect's app permissions, then try again."
        }
    }
    // Permission taken away in Health Connect since: show the switch as it really is.
    LaunchedEffect(on) { if (on && !graph.health.granted()) graph.settings.setHealthConnect(false) }

    ThaliCard {
        // The whole row is the switch, so a screen reader hears the title with it.
        Row(
            Modifier.fillMaxWidth()
                .toggleable(on, enabled = available, role = Role.Switch) { want ->
                    if (!want) scope.launch { graph.settings.setHealthConnect(false) }
                    else scope.launch { if (graph.health.granted()) start() else ask.launch(HealthSync.PERMISSIONS) }
                }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Share with Health Connect", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Each meal's energy, protein, carbs, fat, fibre and cholesterol go out; weigh-ins from a scale app come in.",
                    style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary,
                )
            }
            Switch(
                checked = on,
                enabled = available,
                // No handler of its own (the row has it), so it keeps its 48 dp of room by hand.
                onCheckedChange = null,
                modifier = Modifier.minimumInteractiveComponentSize(),
                colors = SwitchDefaults.colors(checkedTrackColor = Thali.accentFill, checkedThumbColor = Thali.onAccentFill, checkedBorderColor = Thali.accentFill),
            )
        }
    }
    val status: String = when {
        !available -> "Health Connect isn't available on this phone. On Android 9 or newer, install or update it from the Play Store, then come back."
        note != null -> note!!
        !on -> "Off. Meals already shared stay in Health Connect until you remove them there."
        else -> last?.let { r ->
            val at = r.at.format(CLOCK).lowercase()
            r.error?.let { "Last try at $at didn't work: $it" }
                ?: "In step at $at: ${r.written} sent, ${r.removed} removed, ${r.weights} weigh-ins read. The last 30 days are kept in step."
        } ?: "On. The last 30 days are kept in step after every change."
    }
    Text(
        status, style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary,
        modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
    if (on) {
        TextButton(onClick = { scope.launch { graph.health.sync() } }) { Text("Sync now", color = Thali.accentText) }
    }
}

private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
