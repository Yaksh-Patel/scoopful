package com.yaksh.thali.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Speech in the input bar (chunk 24): Android's [SpeechRecognizer], so the words show in the bar
 * as they're heard, over a live waveform, instead of the system's dialog covering the app. en-IN,
 * so Hinglish survives. Main thread only (the recogniser's rule).
 *
 * The system dialog ([dialogIntent]) stays as the fallback: no recogniser on the phone, the
 * microphone permission refused, or a failure that says the service itself is the problem.
 */
class SpeechInput(private val context: Context) {

    sealed interface Outcome {
        /** What was said, final. Never blank. */
        data class Heard(val text: String) : Outcome
        /** Listened and caught nothing. */
        data object Nothing : Outcome
        /** The user cancelled (or the app went to the background). */
        data object Cancelled : Outcome
        /** Speech needs the network right now and there isn't one. */
        data object Offline : Outcome
        /** This recogniser can't do it: hand over to the system dialog. */
        data object UseDialog : Outcome
    }

    var listening by mutableStateOf(false)
        private set

    /** The words so far (partial results), while listening. */
    var heard by mutableStateOf("")
        private set

    /** The latest loudness, 0..1. */
    var level by mutableFloatStateOf(0f)
        private set

    /** The last [BARS] loudness readings, 0..1, oldest first: the waveform. */
    val levels = mutableStateListOf<Float>().apply { repeat(BARS) { add(0f) } }

    private var recognizer: SpeechRecognizer? = null
    private var onDone: ((Outcome) -> Unit)? = null

    /** False: no recognition service on this phone, so [start] would fail. Use the dialog. */
    val available: Boolean get() = SpeechRecognizer.isRecognitionAvailable(context)

    /** Starts listening; [done] is called once, on the main thread. Needs RECORD_AUDIO. */
    fun start(done: (Outcome) -> Unit) {
        cancel()
        val r = recognizer ?: runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        if (r == null) {
            done(Outcome.UseDialog)
            return
        }
        recognizer = r
        onDone = done
        heard = ""
        level = 0f
        for (i in levels.indices) levels[i] = 0f
        listening = true
        r.setRecognitionListener(listener)
        r.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName),
        )
    }

    /** Stop listening and use what's been said (the result follows shortly). */
    fun stop() {
        if (listening) recognizer?.stopListening()
    }

    /** Stop and throw away what's been said. */
    fun cancel() {
        if (!listening) return
        recognizer?.cancel()
        finish(Outcome.Cancelled)
    }

    /** Frees the recogniser. Call when the screen goes. */
    fun release() {
        onDone = null
        listening = false
        recognizer?.destroy()
        recognizer = null
    }

    private fun finish(outcome: Outcome) {
        val done = onDone ?: return
        onDone = null
        listening = false
        level = 0f
        done(outcome)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onRmsChanged(rmsdB: Float) {
            // Roughly -2 dB (silence) to 10 dB (speaking up), whatever the recogniser.
            val v = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            level = v
            levels.removeAt(0)
            levels.add(v)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            first(partialResults)?.let { heard = it }
        }

        override fun onResults(results: Bundle?) {
            // A final result can come back empty after a stop; what was shown is what was said.
            val text = first(results) ?: heard.takeIf { it.isNotBlank() }
            finish(if (text != null) Outcome.Heard(text) else Outcome.Nothing)
        }

        override fun onError(error: Int) {
            val partial = heard.takeIf { it.isNotBlank() }
            finish(
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        partial?.let { Outcome.Heard(it) } ?: Outcome.Nothing
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
                        partial?.let { Outcome.Heard(it) } ?: Outcome.Offline
                    // Permissions, a busy or disconnected service, a language it doesn't have, a client
                    // error: the dialog goes through Google's app, which has its own of each.
                    else -> Outcome.UseDialog
                },
            )
        }
    }

    private fun first(b: Bundle?): String? =
        b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    companion object {
        const val BARS = 28
        private const val LANGUAGE = "en-IN"

        /** The system's speech dialog: the fallback, and what speech was before chunk 24. */
        fun dialogIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "What did you eat?")
    }
}
