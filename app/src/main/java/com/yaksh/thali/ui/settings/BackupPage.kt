package com.yaksh.thali.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yaksh.thali.backup.Backup
import com.yaksh.thali.backup.BackupService
import com.yaksh.thali.ui.IconBubble
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.springClick
import com.yaksh.thali.ui.theme.Thali
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * You → Backup & export (chunk 33). Backup and restore go through the system file picker, so the
 * file can sit in Drive or Downloads and no storage permission is needed. A restore says what's in
 * the file and asks before replacing anything.
 */
@Composable
internal fun BackupPage() {
    val context = LocalContext.current
    val service = remember { BackupService(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<BackupService.Checked?>(null) }

    /**
     * Runs [work] off the click and shows what came of it under the card, where it stays until the next action. A
     * backup's own sentence ([Backup.BadBackup]) says what was wrong with the file; anything else shows [failed], in
     * plain words, never the exception's text. [after] finishes a backup's sentence (what happened to this phone's log).
     */
    fun run(failed: String, after: String = "", work: suspend () -> String?) {
        busy = true
        message = null
        scope.launch {
            message = try {
                work()
            } catch (e: Backup.BadBackup) {
                listOfNotNull(e.message, after.takeIf { it.isNotEmpty() && e.message?.contains("unchanged") != true }).joinToString(" ")
            } catch (e: Exception) {
                failed
            }
            busy = false
        }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupService.MIME)) { uri ->
        uri?.let { run("Couldn't save the backup. Try again, or save it somewhere else.") { "Backed up ${entries(service.backup(it))}." } }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { run("Couldn't read that file. Nothing on this phone was changed.", after = "Nothing on this phone was changed.") { pending = service.check(it); null } }
    }

    ThaliCard {
        Action(Icons.Rounded.Save, "Back up to a file", "Everything you've logged, your foods and settings. Not your API keys.") {
            save.launch(BackupService.fileName())
        }
        HorizontalDivider(Modifier.padding(start = 70.dp, end = 16.dp), color = Thali.surfaceEdge)
        Action(Icons.Rounded.Restore, "Restore from a file", "Replaces what's on this phone. You'll see what's in it first.") {
            open.launch(arrayOf(BackupService.MIME, "application/octet-stream"))
        }
        HorizontalDivider(Modifier.padding(start = 70.dp, end = 16.dp), color = Thali.surfaceEdge)
        Action(Icons.Rounded.TableChart, "Export as CSV", "The log, weigh-ins and water, for a spreadsheet. Unknown figures are left blank.") {
            run("Couldn't make the CSV files. Try again.") { context.startActivity(service.exportIntent()); null }
        }
    }
    Row(Modifier.padding(top = 12.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (busy) CircularProgressIndicator(Modifier.padding(2.dp).semantics { contentDescription = "Working" }, color = Thali.accent, strokeWidth = 2.dp)
        // Read out as it appears: a failed backup or restore is said, not only shown.
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    }

    pending?.let { c ->
        val span = if (c.first == null) "" else " from ${c.first} to ${c.last}"
        AlertDialog(
            onDismissRequest = { pending = null },
            containerColor = Thali.surfaceRaised,
            title = { Text("Restore this backup?") },
            text = {
                Text(
                    "Made ${c.created.format(MADE_AT)}, with ${entries(c.entries)}$span.\n\n" +
                        "Everything logged on this phone, your foods and settings are replaced by it. API keys stay as they are.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    run("Couldn't finish the restore. Close and reopen Scoopful, then check your log.", after = "Your log is unchanged.") {
                        service.restore(c); "Restored ${entries(c.entries)}."
                    }
                }) { Text("Restore", color = Thali.accentText) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel", color = Thali.textSecondary) } },
        )
    }
}

@Composable
private fun Action(icon: ImageVector, title: String, note: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().springClick(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBubble(icon, size = 40.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(note, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
        }
    }
}

private fun entries(n: Int) = if (n == 1) "1 entry" else "%,d entries".format(n)

private val MADE_AT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH)
