package com.yaksh.thali.ui.today

import com.yaksh.thali.ui.lift
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.yaksh.thali.speech.SpeechInput
import com.yaksh.thali.ui.LocalReduceMotion
import com.yaksh.thali.parse.ParserAvailability
import com.yaksh.thali.ui.RoundButton
import com.yaksh.thali.ui.theme.Thali

/**
 * Pinned to the bottom of Today: type or say what you ate. Speech is heard in the bar itself
 * ([SpeechInput], en-IN so Hinglish survives): the words appear as they're said over a waveform of
 * your voice, and the meal is sent when you stop; the chips are the check. The system's speech
 * dialog is the fallback. The bar floats with a soft shadow, its edge turns saffron while typing
 * or listening, the mic becomes a send button as soon as there's text, and a light sweeps across
 * it while the meal is being read.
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
    /** The add hub's "Say it": listen now, as if the mic were tapped, and say so with [onListenStarted]. */
    listenNow: Boolean = false,
    onListenStarted: () -> Unit = {},
    /** The widget's "Type": focus the field with the keyboard up, and say so with [onTypeStarted]. */
    typeNow: Boolean = false,
    onTypeStarted: () -> Unit = {},
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val speech = remember(context) { SpeechInput(context) }
    DisposableEffect(speech) { onDispose { speech.release() } }
    // The microphone isn't kept open behind another app.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { speech.cancel() }

    fun heard(said: String) {
        onText(said)
        onSubmit()
    }
    val dialog = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(::heard)
    }
    fun openDialog() {
        try {
            dialog.launch(SpeechInput.dialogIntent())
        } catch (_: ActivityNotFoundException) {
            onMessage("No speech recogniser on this phone. Type it instead.")
        }
    }
    fun listen() {
        haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
        speech.start { outcome ->
            when (outcome) {
                is SpeechInput.Outcome.Heard -> heard(outcome.text)
                SpeechInput.Outcome.Nothing -> onMessage("Didn't catch that. Try again, or type it.")
                SpeechInput.Outcome.Offline -> onMessage("Speech needs a connection right now. Type it instead.")
                SpeechInput.Outcome.UseDialog -> openDialog()
                SpeechInput.Outcome.Cancelled -> Unit
            }
        }
    }
    // Asked on the first tap of the mic. Refused: the system dialog, which has its own permission.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) listen() else openDialog()
    }
    val onMic = {
        when {
            !speech.available -> openDialog()
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> listen()
            else -> permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    LaunchedEffect(listenNow) {
        if (listenNow) {
            onListenStarted()
            onMic()
        }
    }

    val hint = when (parser) {
        // Sending still works in both: it searches the food list (TodayViewModel.submit).
        ParserAvailability.Downloading, ParserAvailability.Downloadable -> "Model getting ready · type to search"
        is ParserAvailability.Unavailable -> "Type a food to search"
        else -> if (parsing) "Reading your meal…" else "What did you eat?"
    }
    val source = remember { MutableInteractionSource() }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(typeNow) {
        if (typeNow) {
            onTypeStarted()
            focus.requestFocus()
            keyboard?.show()
        }
    }
    val focused by source.collectIsFocusedAsState()
    val edge by animateColorAsState(if (focused || speech.listening) Thali.accent else Thali.surfaceEdge, label = "edge")
    val shape = Thali.shapes.r(30.dp)
    val sweep = Thali.accent

    Surface(
        modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
            .lift(10.dp, shape, 0x33)
            .then(if (parsing) Modifier.shimmer(sweep) else Modifier),
        shape = shape,
        color = Thali.surfaceRaised,
        border = BorderStroke(1.5.dp, edge),
    ) {
        AnimatedContent(
            speech.listening,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) using SizeTransform(clip = false) },
            label = "listening",
        ) { listening ->
            if (listening) {
                Listening(speech)
            } else {
                Row(Modifier.padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextField(
                        value = text,
                        onValueChange = onText,
                        modifier = Modifier.weight(1f).focusRequester(focus),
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
                            // 48 dp, as the buttons' touch targets are, so the bar doesn't change width between them.
                            2 -> Box(
                                Modifier.size(48.dp).semantics(mergeDescendants = true) { contentDescription = "Reading your meal" },
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(Modifier.size(22.dp), color = Thali.accent, strokeWidth = 2.5.dp)
                            }
                            0 -> RoundButton(
                                Icons.Rounded.Mic, "Say what you ate", onMic, Modifier.minimumInteractiveComponentSize(), size = 46.dp,
                                background = Thali.surfaceEdge, tint = Thali.textPrimary,
                            )
                            else -> RoundButton(
                                Icons.AutoMirrored.Rounded.Send, "Log it", onSubmit, Modifier.minimumInteractiveComponentSize(), size = 46.dp,
                                background = Thali.accentFill, tint = Thali.onAccentFill,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The bar while listening: what's been heard so far (the latest words, if it runs long) over a
 * waveform of your voice, Cancel, and Stop, whose halo swells as you speak. Stop sends what was
 * heard; so does a pause, when the recogniser decides you've finished.
 */
@Composable
private fun Listening(speech: SpeechInput) {
    Row(Modifier.padding(start = 20.dp, end = 6.dp).heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            val said = speech.heard
            Text(
                said.ifBlank { "Listening…" },
                style = MaterialTheme.typography.bodyLarge,
                color = if (said.isBlank()) Thali.textSecondary else Thali.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
            )
            Waveform(speech.levels, Thali.accent, Modifier.padding(top = 6.dp).fillMaxWidth().height(20.dp))
        }
        IconButton(onClick = speech::cancel) {
            Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = Thali.textSecondary)
        }
        val halo by animateFloatAsState(speech.level, spring(stiffness = Spring.StiffnessMedium), label = "halo")
        val fill = Thali.accentFill
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(46.dp).graphicsLayer { val s = 1f + halo * 0.22f; scaleX = s; scaleY = s }
                    .background(fill.copy(alpha = 0.28f), CircleShape),
            )
            RoundButton(
                Icons.Rounded.Stop, "Stop and log it", speech::stop, Modifier.minimumInteractiveComponentSize(),
                size = 46.dp, background = fill, tint = Thali.onAccentFill,
            )
        }
    }
}

/**
 * The voice as bars, newest on the right, older ones fainter: it moves only when you make a sound,
 * so it's a reading, not decoration. Drawn from [levels] in the draw phase, so a new reading
 * redraws without recomposing.
 */
@Composable
private fun Waveform(levels: List<Float>, color: Color, modifier: Modifier) {
    Canvas(modifier.clearAndSetSemantics { }) {
        val n = levels.size
        val gap = 3.dp.toPx()
        val w = ((size.width - gap * (n - 1)) / n).coerceAtLeast(1f)
        val floor = minOf(w, size.height)
        val mid = size.height / 2
        levels.forEachIndexed { i, v ->
            val h = floor + (size.height - floor) * v
            drawRoundRect(
                color.copy(alpha = 0.3f + 0.7f * (i + 1) / n),
                topLeft = Offset(i * (w + gap), mid - h / 2),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 2),
            )
        }
    }
}

/**
 * A band of light sweeping left to right over the content, on a loop: "working on it". With
 * animations removed (system setting), a still wash instead.
 */
@Composable
fun Modifier.shimmer(color: Color): Modifier {
    if (LocalReduceMotion.current) return drawWithContent { drawContent(); drawRect(color.copy(alpha = 0.08f)) }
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
