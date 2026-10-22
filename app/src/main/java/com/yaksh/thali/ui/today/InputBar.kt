package com.yaksh.thali.ui.today

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.yaksh.thali.parse.ParserAvailability
import com.yaksh.thali.ui.ThaliIcons
import com.yaksh.thali.ui.theme.Thali

/**
 * Pinned to the bottom of Today: type or say what you ate. Speech goes through the system
 * recogniser (en-IN, so Hinglish survives) and is sent straight away; the chips are the check.
 */
@Composable
fun InputBar(
    text: String,
    parsing: Boolean,
    parser: ParserAvailability?,
    onText: (String) -> Unit,
    onSubmit: () -> Unit,
    onMessage: (String) -> Unit,
    /** Search the food list instead: the traditional path, and the one that works without the parser. */
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let {
            onText(it)
            onSubmit()
        }
    }
    val hint = when (parser) {
        // Sending still works in both: it searches the food list (TodayViewModel.submit).
        ParserAvailability.Downloading, ParserAvailability.Downloadable -> "Model getting ready · type to search"
        is ParserAvailability.Unavailable -> "Type a food to search"
        else -> if (parsing) "Reading…" else "What did you eat?"
    }

    Surface(modifier.fillMaxWidth().padding(12.dp), shape = RoundedCornerShape(28.dp), color = Thali.surfaceRaised) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = text,
                onValueChange = onText,
                modifier = Modifier.weight(1f),
                placeholder = { Text(hint, color = Thali.textSecondary) },
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSubmit() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = Thali.accent,
                ),
                textStyle = MaterialTheme.typography.bodyLarge,
            )
            IconButton(onClick = onSearch) {
                Icon(ThaliIcons.Search, contentDescription = "Search the food list", tint = Thali.textSecondary)
            }
            when {
                parsing -> CircularProgressIndicator(Modifier.padding(14.dp).size(20.dp), color = Thali.accent, strokeWidth = 2.dp)
                text.isBlank() -> IconButton(onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                        .putExtra(RecognizerIntent.EXTRA_PROMPT, "What did you eat?")
                    try {
                        speech.launch(intent)
                    } catch (_: ActivityNotFoundException) {
                        onMessage("No speech recogniser on this phone. Type it instead.")
                    }
                }) { Icon(ThaliIcons.Mic, contentDescription = "Say what you ate", tint = Thali.textSecondary) }
                else -> IconButton(onClick = onSubmit) {
                    Icon(ThaliIcons.Send, contentDescription = "Log it", tint = Thali.accent)
                }
            }
        }
    }
}
