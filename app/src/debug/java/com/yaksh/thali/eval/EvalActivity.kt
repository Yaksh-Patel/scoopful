package com.yaksh.thali.eval

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.yaksh.thali.parse.NanoVariants
import java.io.File

/** Debug-only screen ("Scoopful Eval", no launcher icon: start it with adb, see the debug manifest) that runs the golden set on device. */
class EvalActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A run takes several minutes; the screen locking would pause it.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { MaterialTheme { Surface { EvalScreen(runner) } } }
    }

    private val runner: EvalRunner by viewModels()

    // Nano refuses calls from the background, so the run pauses whenever this screen isn't in front.
    override fun onStart() {
        super.onStart()
        runner.setForeground(true)
    }

    override fun onStop() {
        runner.setForeground(false)
        super.onStop()
    }
}

@Composable
private fun EvalScreen(runner: EvalRunner) {
    val s by runner.state.collectAsState()
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Scoopful — eval", style = MaterialTheme.typography.titleLarge)
        Text("Model ${s.model ?: "—"}", style = MaterialTheme.typography.bodySmall)

        Text("Variant (dev and full runs)", style = MaterialTheme.typography.labelLarge)
        NanoVariants.ALL.forEach { v ->
            Row(
                Modifier.fillMaxWidth().selectable(selected = s.variantId == v.id, enabled = !s.running) { runner.select(v.id) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = s.variantId == v.id, onClick = null, enabled = !s.running)
                Column(Modifier.padding(start = 8.dp)) {
                    Text(v.id)
                    Text(v.summary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Button(onClick = { runner.run(EvalRunner.Mode.DEV) }, enabled = !s.running, modifier = Modifier.fillMaxWidth()) {
            Text("Dev run — 39 rows, ~10 min")
        }
        Button(onClick = { runner.run(EvalRunner.Mode.FULL) }, enabled = !s.running, modifier = Modifier.fillMaxWidth()) {
            Text("Full run — 237 rows, ~45 min")
        }
        Button(onClick = { runner.run(EvalRunner.Mode.BENCH) }, enabled = !s.running, modifier = Modifier.fillMaxWidth()) {
            Text("Latency bench — all variants, ~20 min")
        }

        Text(s.status)
        if (s.total > 0) {
            LinearProgressIndicator(
                progress = { s.done.toFloat() / s.total },
                modifier = Modifier.fillMaxWidth(),
            )
            Text("${s.done} / ${s.total} · errors ${s.errors} · last ${s.lastLatencyMs ?: "—"} ms")
        }
        s.lastInput?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        Button(
            onClick = { s.file?.let { share(context, it) } },
            enabled = !s.running && s.file != null,
        ) { Text("Share results") }
        s.file?.let { Text("Saved: ${it.name}", style = MaterialTheme.typography.bodySmall) }
        Text(
            "Keep this screen open. The run rests between calls so the phone stays cool — " +
                "back-to-back inference overheats it and doubles latency. Leaving the screen " +
                "pauses the run; coming back resumes it.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private fun share(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.evalfiles", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, file.name)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Share eval results"))
}
