package com.yaksh.thali.ui.today

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.yaksh.thali.parse.ParserAvailability
import com.yaksh.thali.ui.RoundButton
import com.yaksh.thali.ui.theme.Thali

/**
 * Pinned to the bottom of Today: type or say what you ate. Speech goes through the system
 * recogniser (en-IN, so Hinglish survives) and is sent straight away; the chips are the check.
 * The bar floats with a soft shadow, its edge turns saffron while typing, the mic becomes a send
 * button as soon as there's text, and a light sweeps across it while the meal is being read.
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
        else -> if (parsing) "Reading your meal…" else "What did you eat?"
    }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val edge by animateColorAsState(if (focused) Thali.accent else Thali.surfaceEdge, label = "edge")
    val shape = RoundedCornerShape(30.dp)
    val sweep = Thali.accent

    Surface(
        modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
            .shadow(if (Thali.dark) 0.dp else 10.dp, shape, ambientColor = Color(0x33000000), spotColor = Color(0x335A3A00))
            .then(if (parsing) Modifier.shimmer(sweep) else Modifier),
        shape = shape,
        color = Thali.surfaceRaised,
        border = BorderStroke(1.5.dp, edge),
    ) {
        Row(Modifier.padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = text,
                onValueChange = onText,
                modifier = Modifier.weight(1f),
                interactionSource = source,
                placeholder = { Text(hint, color = Thali.textSecondary, style = MaterialTheme.typography.bodyLarge) },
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
                Icon(Icons.Rounded.Search, contentDescription = "Search the food list", tint = Thali.textSecondary)
            }
            val mode = when {
                parsing -> 2
                text.isBlank() -> 0
                else -> 1
            }
            AnimatedContent(
                mode,
                transitionSpec = { (scaleIn(initialScale = 0.6f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.6f) + fadeOut()) },
                label = "action",
            ) { m ->
                when (m) {
                    2 -> Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(22.dp), color = Thali.accent, strokeWidth = 2.5.dp)
                    }
                    0 -> RoundButton(
                        Icons.Rounded.Mic, "Say what you ate", size = 46.dp, background = Thali.surfaceEdge, tint = Thali.textPrimary,
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                                .putExtra(RecognizerIntent.EXTRA_PROMPT, "What did you eat?")
                            try {
                                speech.launch(intent)
                            } catch (_: ActivityNotFoundException) {
                                onMessage("No speech recogniser on this phone. Type it instead.")
                            }
                        },
                    )
                    else -> RoundButton(
                        Icons.AutoMirrored.Rounded.Send, "Log it", onSubmit, size = 46.dp,
                        background = Thali.accentFill, tint = Thali.onAccentFill,
                    )
                }
            }
        }
    }
}

/** A band of light sweeping left to right over the content, on a loop: "working on it". */
@Composable
fun Modifier.shimmer(color: Color): Modifier {
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(-0.4f, 1.4f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "x")
    return drawWithContent {
        drawContent()
        val w = size.width
        val band = w * 0.35f
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, color.copy(alpha = 0.18f), Color.Transparent),
                start = Offset(w * x - band, 0f),
                end = Offset(w * x + band, size.height),
            ),
        )
    }
}
