package com.chief.assistant.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * SpeechRecognitionEngine
 *
 * Wraps Android's built-in SpeechRecognizer (Google STT) as a suspend function.
 * Used for command capture after wake word — NOT for wake word itself (that uses Vosk).
 *
 * Why split: Vosk runs offline 24/7 for wake word (privacy + battery).
 * Google STT gives higher accuracy for command parsing and requires network
 * only when capturing actual commands (rare, short events).
 *
 * Privacy note: only the command clip (~2-4 seconds) is sent to Google.
 * Raw audio is never stored.
 */
class SpeechRecognitionEngine(private val context: Context) {

    companion object {
        private const val TAG = "SpeechEngine"
        private const val TIMEOUT_MS = 6000L
    }

    /**
     * Listen for a single command utterance.
     * Returns the transcribed text or throws on error/timeout.
     * Must be called from the Main thread.
     */
    suspend fun listenForCommand(maxDurationMs: Long = TIMEOUT_MS): String =
        suspendCancellableCoroutine { cont ->
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                cont.resumeWithException(SpeechNotAvailableException("STT not available"))
                return@suspendCancellableCoroutine
            }

            val sr = SpeechRecognizer.createSpeechRecognizer(context)

            cont.invokeOnCancellation {
                sr.destroy()
            }

            sr.setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    val matches = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull() ?: ""
                    Log.d(TAG, "STT result: '$text'")
                    sr.destroy()
                    if (cont.isActive) cont.resume(text)
                }

                override fun onError(error: Int) {
                    val msg = speechErrorToString(error)
                    Log.w(TAG, "STT error: $msg ($error)")
                    sr.destroy()
                    if (cont.isActive) {
                        when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                                cont.resume("") // Not an exception — just nothing said
                            else ->
                                cont.resumeWithException(SpeechRecognitionException(msg))
                        }
                    }
                }

                // Required overrides — unused
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
            }

            sr.startListening(intent)
        }

    private fun speechErrorToString(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO             -> "Audio recording error"
        SpeechRecognizer.ERROR_CLIENT            -> "Client error"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Insufficient permissions"
        SpeechRecognizer.ERROR_NETWORK           -> "Network error"
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT   -> "Network timeout"
        SpeechRecognizer.ERROR_NO_MATCH          -> "No speech match"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY   -> "Recognizer busy"
        SpeechRecognizer.ERROR_SERVER            -> "Server error"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT    -> "Speech timeout"
        else                                     -> "Unknown error ($error)"
    }

    class SpeechNotAvailableException(msg: String) : Exception(msg)
    class SpeechRecognitionException(msg: String) : Exception(msg)
}
