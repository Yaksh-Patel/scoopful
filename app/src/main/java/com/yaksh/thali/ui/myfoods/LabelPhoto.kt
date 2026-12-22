package com.yaksh.thali.ui.myfoods

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.yaksh.thali.AppGraph
import com.yaksh.thali.label.LabelParser
import com.yaksh.thali.label.LabelReading
import com.yaksh.thali.ui.theme.Thali
import kotlinx.coroutines.launch
import java.io.File

/**
 * "Fill from a photo of the label" (chunk 29): the camera app or the photo picker (no permission for
 * either), read on the phone ([com.yaksh.thali.label.LabelReader], nothing sent anywhere), then
 * [onRead]. [startCamera]: open the camera straight away (a scanned packet that wasn't found).
 */
@Composable
fun LabelPhoto(onRead: (LabelReading) -> Unit, startCamera: Boolean = false, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val reader = remember { AppGraph.get(context).labelReader }
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var started by rememberSaveable { mutableStateOf(false) }

    fun read(uri: Uri, temp: File? = null) {
        reading = true
        status = null
        scope.launch {
            val r = try {
                LabelParser.parse(reader.read(uri))
            } catch (e: Exception) {
                null
            } finally {
                temp?.delete()
            }
            reading = false
            status = when {
                r == null -> "Couldn't open that photo. Try another."
                r.isEmpty -> "No nutrition table found. Try closer, flat and without glare, or type it in."
                else -> {
                    onRead(r)
                    val filled = r.values.size
                    val left = r.doubts.size
                    "Read $filled from the photo" + (if (left > 0) "; $left to check below" else "") + ". Check them against the packet."
                }
            }
        }
    }

    val photo = remember { File(context.cacheDir, "label-photos").apply { mkdirs() }.let { File(it, "label.jpg") } }
    val photoUri = remember { FileProvider.getUriForFile(context, "${context.packageName}.files", photo) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) read(photoUri, photo) else photo.delete()
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { read(it) } }
    fun takePhoto() {
        try {
            camera.launch(photoUri)
        } catch (e: ActivityNotFoundException) {
            status = "No camera app found. Choose a photo instead."
        }
    }
    LaunchedEffect(Unit) {
        if (startCamera && !started) {
            started = true
            takePhoto()
        }
    }

    Column(modifier.fillMaxWidth()) {
        Text("Fill from a photo of the label", style = MaterialTheme.typography.labelLarge, color = Thali.textSecondary, modifier = Modifier.semantics { heading() })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            OutlinedButton(onClick = ::takePhoto, enabled = !reading) {
                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  Take a photo", color = Thali.textPrimary)
            }
            OutlinedButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !reading) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  Choose one", color = Thali.textPrimary)
            }
            if (reading) CircularProgressIndicator(Modifier.size(22.dp).semantics { contentDescription = "Reading the label" }, color = Thali.accent, strokeWidth = 2.dp)
        }
        // Read out as it appears: what the photo gave, or why it gave nothing.
        status?.let {
            Text(
                it, style = MaterialTheme.typography.bodySmall, color = Thali.textSecondary,
                modifier = Modifier.padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
