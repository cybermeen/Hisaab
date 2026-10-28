package com.example.hisaab.ui.screens.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * One listening session with the phone's own speech service. Hisaab never receives or stores audio; it only gets text back.
 * Offline recognition is requested, so no network is needed when the phone has the offline language pack. Hisaab itself
 * holds no internet permission either way.
 */
class SpeechListener(
    private val context: Context,
    private val onPartial: (String) -> Unit,
    private val onResult: (String) -> Unit,
    /** The message to show, and whether the cause is that the phone could not listen offline. */
    private val onProblem: (String, Boolean) -> Unit,
    private val onStopped: () -> Unit,
    /** Loudness while listening, roughly -2 (silence) to 10 dB, for the level indicator (S12). */
    private val onLevel: (Float) -> Unit = {},
) {
    private var recognizer: SpeechRecognizer? = null

    /** [offlineOnly] asks the phone not to use the network; false is used only when the user chooses online speech for one attempt. */
    fun start(offlineOnly: Boolean = true) {
        stop()
        val r = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isBlank()) onProblem(NOTHING_HEARD, false) else onResult(text)
                onStopped()
            }

            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onPartial)
            }

            override fun onError(error: Int) {
                val offlineProblem = error in setOf(
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER,
                    ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE,
                )
                onProblem(
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> NOTHING_HEARD
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER,
                        ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE ->
                            "Your phone could not listen offline because its offline speech pack is missing. You can install it in voice settings, use online speech just this once, or type instead."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone access is off. Allow it in Settings, or type your expenses below."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "The speech service is busy. Wait a moment and tap the microphone again."
                        else -> "Something went wrong while listening (error $error). Try again, or type your expenses below."
                    },
                    offlineProblem,
                )
                onStopped()
            }

            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) = onLevel(rmsdB)
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        r.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, offlineOnly)
                // Let the user pause between expenses without the session ending.
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2_500L),
        )
    }

    /** Stops listening and still delivers what was heard so far. */
    fun finish() {
        recognizer?.stopListening()
    }

    fun stop() {
        recognizer?.destroy()
        recognizer = null
    }

    companion object {
        // Added in Android 12; written out so the same code runs on older phones.
        private const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        private const val ERROR_LANGUAGE_UNAVAILABLE = 13

        const val NOTHING_HEARD = "I didn't catch anything. Tap the microphone and try again, or type your expenses below."

        fun available(context: Context) = SpeechRecognizer.isRecognitionAvailable(context)
    }
}
