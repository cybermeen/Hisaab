package com.example.hisaab.ui.screens.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Listens through the phone's own speech service until [finish] is called, however long the pauses are.
 * The service ends a session after a short silence, so a new one is started straight away and everything heard is
 * joined together. The audio is turned into text by the phone's speech service (on most phones Google's, which sends
 * it over the internet); Hisaab itself only ever receives and keeps the text.
 */
class SpeechListener(
    private val context: Context,
    /** Everything heard so far, including the words still being recognised. */
    private val onHeard: (String) -> Unit,
    /** Called once with everything heard, after [finish] or when listening cannot continue. */
    private val onFinished: (String) -> Unit,
    private val onProblem: (String) -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var wanted = false
    /** True while the service has a session open, false in the instant between two sessions. */
    private var active = false
    private val heard = StringBuilder()

    fun start() {
        stop()
        heard.clear()
        wanted = true
        val r = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                active = false
                append(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty())
                if (wanted) listenAgain() else deliver()
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                onHeard((heard.toString() + " " + partial).trim())
            }

            override fun onError(error: Int) {
                active = false
                when {
                    // Silence or a short pause: not a failure, so carry on listening until the user taps Done.
                    error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        if (wanted) listenAgain() else deliver()
                    else -> {
                        wanted = false
                        onProblem(messageFor(error))
                        deliver()
                    }
                }
            }

            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        listen()
    }

    private fun append(text: String) {
        if (text.isBlank()) return
        if (heard.isNotEmpty()) heard.append(' ')
        heard.append(text.trim())
        onHeard(heard.toString())
    }

    private fun listen() {
        active = true
        recognizer?.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4_000L)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 4_000L),
        )
    }

    private fun listenAgain() {
        handler.postDelayed({ if (wanted) listen() }, 150)
    }

    private fun deliver() {
        val text = heard.toString().trim()
        recognizer?.destroy()
        recognizer = null
        onFinished(text)
    }

    /** Ends the session and hands over everything heard so far. */
    fun finish() {
        if (!wanted) return
        wanted = false
        handler.removeCallbacksAndMessages(null)
        // Between two sessions there is nothing to stop, so hand over directly; otherwise the service delivers its last words first.
        if (active) {
            recognizer?.stopListening()
            handler.postDelayed({ if (recognizer != null) deliver() }, 2_500)
        } else deliver()
    }

    /** Abandons the session without delivering anything (the screen is closing). */
    fun stop() {
        wanted = false
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
    }

    private fun messageFor(error: Int) = when (error) {
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
            "No internet connection. Check it, or type instead."
        ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE ->
            "The speech service does not support this language. Type instead."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone is off. Allow it in Settings, or type instead."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech service is busy. Try again in a moment."
        else -> "Could not listen (error $error). Try again, or type instead."
    }

    companion object {
        // Added in Android 12; written out so the same code runs on older phones.
        private const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        private const val ERROR_LANGUAGE_UNAVAILABLE = 13

        const val NOTHING_HEARD = "Nothing heard. Tap the microphone to try again, or type instead."

        fun available(context: Context) = SpeechRecognizer.isRecognitionAvailable(context)
    }
}
