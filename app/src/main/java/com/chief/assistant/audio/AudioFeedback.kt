package com.chief.assistant.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * AudioFeedback — centralizes all audio/haptic output.
 *
 * Three output channels:
 *   1. TTS   — voice responses ("I'm here", command confirmations)
 *   2. SoundPool — short chimes (wake tone, done tone) from raw resources
 *   3. Vibrator  — haptic feedback patterns
 */
@Singleton
class AudioFeedback @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var soundPool: SoundPool? = null
    private val vibrator: Vibrator by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager)
                .defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    companion object {
        private const val TAG = "AudioFeedback"
        val WAKE_RESPONSES = listOf("I'm here", "Go ahead", "Listening", "What's up?", "Chief here")
    }

    init {
        initTts()
        initSoundPool()
    }

    private fun initTts() {
        tts = TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.language = Locale.US
                tts?.setSpeechRate(0.95f)   // Slightly slower = clearer
                tts?.setPitch(0.9f)          // Slightly lower = less robotic
                Log.d(TAG, "TTS ready")
            } else {
                Log.e(TAG, "TTS init failed: $status")
            }
        }
    }

    private fun initSoundPool() {
        soundPool = SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
    }

    /** Speak text using TTS, suspending until complete */
    suspend fun speak(text: String, utteranceId: String = "chief_${System.currentTimeMillis()}") {
        if (!ttsReady) { Log.w(TAG, "TTS not ready, skipping: $text"); return }
        suspendCancellableCoroutine<Unit> { cont ->
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    if (id == utteranceId && cont.isActive) cont.resume(Unit)
                }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == utteranceId && cont.isActive) cont.resume(Unit)
                }
            })
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }
    }

    /** Speak without waiting for completion */
    fun speakAsync(text: String) {
        if (!ttsReady) return
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "async_${System.currentTimeMillis()}")
    }

    fun speakWakeResponse() {
        speakAsync(WAKE_RESPONSES.random())
    }

    /** Short double-pulse — wake confirmation */
    fun vibrateWake() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(
                longArrayOf(0, 60, 80, 60), -1
            ))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(longArrayOf(0, 60, 80, 60), -1)
        }
    }

    /** Single short pulse — action confirmed */
    fun vibrateConfirm() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(50)
        }
    }

    fun stopSpeaking() { tts?.stop() }

    fun release() {
        tts?.stop()
        tts?.shutdown()
        soundPool?.release()
    }
}
