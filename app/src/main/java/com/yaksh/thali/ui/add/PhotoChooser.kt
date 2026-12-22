package com.yaksh.thali.ui.add

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.core.content.FileProvider
import com.yaksh.thali.ui.theme.Thali
import java.io.File

/**
 * The add hub's "Photo" (chunk 30): the camera app or the photo picker, no permissions for either.
 * The first time it says what's sent and where ([consented] false), so the choice is the user's.
 * [onPhoto] gets the picture and, for the camera's, the file to delete once it's read.
 */
@Composable
fun PhotoChooser(
    consented: Boolean,
    onConsent: () -> Unit,
    onPhoto: (android.net.Uri, File?) -> Unit,
    onMessage: (String) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val file = remember { File(context.cacheDir, "label-photos").apply { mkdirs() }.let { File(it, "meal.jpg") } }
    val uri = remember { FileProvider.getUriForFile(context, "${context.packageName}.files", file) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        onClose()
        if (ok) onPhoto(uri, file) else file.delete()
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked ->
        onClose()
        picked?.let { onPhoto(it, null) }
    }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Thali.surfaceRaised,
        title = { Text("Log from a photo", modifier = Modifier.semantics { heading() }) },
        text = {
            Column {
                Text(
                    "Gemini names the dishes and guesses the amounts; you check each one. The numbers come from the food list.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (!consented) Text(
                    "\nThe photo, made small, is sent to Google with your Gemini key, and nothing else. Scoopful keeps no copy. " +
                        "On Gemini's free tier, Google may use what's sent to improve its products.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Thali.textSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConsent()
                try {
                    camera.launch(uri)
                } catch (e: ActivityNotFoundException) {
                    onClose(); onMessage("No camera app found. Choose a photo instead.")
                }
            }) { Text("Take a photo", color = Thali.accentText) }
        },
        dismissButton = {
            TextButton(onClick = {
                onConsent()
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text("Choose one", color = Thali.accentText) }
        },
    )
}
