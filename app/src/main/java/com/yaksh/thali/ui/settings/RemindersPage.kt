package com.yaksh.thali.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yaksh.thali.log.Meal
import com.yaksh.thali.log.Repeats
import com.yaksh.thali.remind.Reminder
import com.yaksh.thali.remind.ReminderReceiver
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.theme.Thali
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * You → Reminders (chunk 32): a switch and a time per meal. A reminder only comes when that meal
 * has nothing logged by then. The first switch turned on asks for notifications (Android 13+);
 * refused, the switch stays off and the page says where to allow them.
 */
@Composable
internal fun RemindersPage(vm: SettingsViewModel) {
    val context = LocalContext.current
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    var refused by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf<Meal?>(null) }
    var editing by remember { mutableStateOf<Meal?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val meal = asking
        asking = null
        refused = !granted
        if (granted && meal != null) vm.setReminder(meal, reminders.getValue(meal).copy(on = true))
    }
    fun turn(meal: Meal, on: Boolean) {
        if (on && !ReminderReceiver.canNotify(context) && Build.VERSION.SDK_INT >= 33) {
            asking = meal
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.setReminder(meal, reminders.getValue(meal).copy(on = on))
        }
    }

    ThaliCard {
        Meal.entries.forEachIndexed { i, meal ->
            val r = reminders.getValue(meal)
            val name = Repeats.mealName(meal).replaceFirstChar { it.uppercase() }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.bodyLarge)
                    TextButton(
                        onClick = { editing = meal }, contentPadding = PaddingValues(0.dp),
                        // Said without the dot: "Change the time, now 8:30 am".
                        modifier = Modifier.semantics { contentDescription = "Change the time, now ${clock(r.time)}" },
                    ) {
                        Text("at ${clock(r.time)} · change", style = MaterialTheme.typography.labelLarge, color = Thali.accentText)
                    }
                }
                Switch(
                    checked = r.on,
                    onCheckedChange = { turn(meal, it) },
                    // Its own stop beside the time button, so it says which meal.
                    modifier = Modifier.semantics { contentDescription = "$name reminder" },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = Thali.accentFill,
                        checkedThumbColor = Thali.onAccentFill,
                        checkedBorderColor = Thali.accentFill,
                    ),
                )
            }
            if (i < Meal.entries.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Thali.surfaceEdge)
        }
    }
    Text(
        if (refused) "Notifications are off for Scoopful. Allow them in the phone's Settings → Apps → Scoopful → Notifications."
        else "Only when that meal has nothing logged yet. Tapping one opens Today ready to type; it can say it too.",
        style = MaterialTheme.typography.bodyMedium,
        color = if (refused) Thali.accentText else Thali.textSecondary,
        modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )

    editing?.let { meal ->
        TimeDialog(reminders.getValue(meal).time, onDone = { t ->
            t?.let { vm.setReminder(meal, reminders.getValue(meal).copy(time = it)) }
            editing = null
        })
    }
}

/** "Lunch, dinner" or "Off", for the You list. */
internal fun remindersSummary(reminders: Map<Meal, Reminder>): String {
    val on = Meal.entries.filter { reminders.getValue(it).on }
    return if (on.isEmpty()) "Off" else on.joinToString(", ") { Repeats.mealName(it) }.replaceFirstChar { it.uppercase() }
}

private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

private fun clock(t: LocalTime) = t.format(CLOCK).lowercase()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(time: LocalTime, onDone: (LocalTime?) -> Unit) {
    val state = rememberTimePickerState(time.hour, time.minute, is24Hour = false)
    AlertDialog(
        onDismissRequest = { onDone(null) },
        containerColor = Thali.surfaceRaised,
        title = { Text("Remind at") },
        text = {
            TimePicker(
                state,
                colors = TimePickerDefaults.colors(
                    selectorColor = Thali.accentText,
                    timeSelectorSelectedContainerColor = Thali.accentWash,
                    timeSelectorSelectedContentColor = Thali.accentText,
                    periodSelectorSelectedContainerColor = Thali.accentWash,
                    periodSelectorSelectedContentColor = Thali.accentText,
                ),
            )
        },
        confirmButton = { TextButton(onClick = { onDone(LocalTime.of(state.hour, state.minute)) }) { Text("Set", color = Thali.accentText) } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel", color = Thali.textSecondary) } },
    )
}
