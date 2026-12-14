package com.chief.assistant.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.chief.assistant.ChiefApplication
import com.chief.assistant.audio.AudioFeedback
import com.chief.assistant.audio.SpeechRecognitionEngine
import com.chief.assistant.audio.WakeWordDetector
import com.chief.assistant.data.contacts.ContactEntry
import com.chief.assistant.data.contacts.ContactRepository
import com.chief.assistant.data.contacts.PhoneEntry
import com.chief.assistant.domain.command.CommandHandler
import com.chief.assistant.domain.command.CommandParser
import com.chief.assistant.domain.model.CommandResult
import com.chief.assistant.ui.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/**
 * ChiefVoiceService — persistent foreground service housing the voice pipeline.
 *
 * State machine (broadcast via ACTION_STATE):
 *   IDLE → [wake word] → WAKE → LISTEN → PROCESS → RESPOND → IDLE
 *                                                  ↘ CONFIRM → RESPOND → IDLE
 *
 * Layer integration:
 *   raw audio → WakeWordDetector (Vosk/offline)
 *   speech    → SpeechRecognitionEngine (Android STT)
 *   text      → CommandParser  (Layer 1: parse)
 *   command   → CommandHandler (Layer 2: route)
 *   result    → ActionExecutor (Layer 3: execute, via handler)
 *   response  → AudioFeedback  (TTS + vibration)
 *
 * The service broadcasts its state so the UI can animate without a direct
 * service reference. All state transitions call broadcastState().
 */
@AndroidEntryPoint
class ChiefVoiceService : Service() {

    @Inject lateinit var wakeWordDetector: WakeWordDetector
    @Inject lateinit var speechEngine: SpeechRecognitionEngine
    @Inject lateinit var audioFeedback: AudioFeedback
    @Inject lateinit var commandHandler: CommandHandler
    @Inject lateinit var contactRepository: ContactRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wakeLock: PowerManager.WakeLock? = null
    private val isProcessing = AtomicBoolean(false)  // Guard: prevents overlapping sessions

    companion object {
        const val ACTION_STATE  = "com.chief.STATE"
        const val ACTION_ERROR  = "com.chief.ERROR"
        const val EXTRA_STATE   = "state"
        const val STATE_IDLE    = "idle"
        const val STATE_WAKE    = "wake"
        const val STATE_LISTEN  = "listen"
        const val STATE_PROCESS = "process"
        const val STATE_RESPOND = "respond"
        const val STATE_CONFIRM = "confirm"
        private const val TAG     = "ChiefVoiceService"
        private const val NOTIF_ID = 1001
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIF_ID, buildNotification())
        acquireWakeLock()
        initWakeDetector()
    }

    private fun initWakeDetector() {
        scope.launch(Dispatchers.IO) {
            val ok = wakeWordDetector.initialize(ChiefApplication.VOSK_MODEL_PATH)
            if (ok) {
                // Wire the callback to this service — done post-inject
                wakeWordDetector.startListening()
                Log.d(TAG, "Wake word detector active")
            } else {
                Log.e(TAG, "Vosk model failed to load")
                broadcastError("vosk_model_failed")
            }
        }
    }

    // Called by WakeWordDetector callback — already on Main via launch(Dispatchers.Main)
    fun onWakeWordDetected() {
        if (isProcessing.get()) {
            Log.d(TAG, "Wake word ignored — already processing")
            return
        }
        Log.d(TAG, "Wake word detected!")
        broadcastState(STATE_WAKE)
        audioFeedback.vibrateWake()
        scope.launch {
            if (!isProcessing.compareAndSet(false, true)) return@launch  // double-check after launch
            try {
                audioFeedback.speak(AudioFeedback.WAKE_RESPONSES.random())
                captureAndProcess()
            } finally {
                isProcessing.set(false)
                broadcastState(STATE_IDLE)
            }
        }
    }

    private suspend fun captureAndProcess() {
        broadcastState(STATE_LISTEN)
        val text = try {
            withContext(Dispatchers.Main) { speechEngine.listenForCommand() }
        } catch (e: Exception) {
            Log.e(TAG, "STT failed: ${e.message}")
            broadcastError("speech_failed")
            audioFeedback.speak("Speech recognition failed. Try again.")
            return
        }

        if (text.isBlank()) {
            audioFeedback.speak("I didn't catch that.")
            return
        }

        Log.d(TAG, "Heard: \"$text\"")
        sendBroadcast(Intent("com.chief.DEBUG_CMD").putExtra("raw_text", text))
        broadcastState(STATE_PROCESS)

        val command = CommandParser.parse(text)
        Log.d(TAG, "Parsed: ${command.label()}")
        sendBroadcast(Intent("com.chief.DEBUG_CMD").putExtra("command", command.label()))

        broadcastState(STATE_RESPOND)
        when (val result = commandHandler.handle(command)) {
            is CommandResult.Success -> {
                audioFeedback.speak(result.message)
                audioFeedback.vibrateConfirm()
            }
            is CommandResult.Failure -> {
                val msg = result.error.toUserMessage()
                audioFeedback.speak(msg)
                broadcastError(result.error.javaClass.simpleName)
                Log.w(TAG, "Command failed: ${result.error}")
            }
            is CommandResult.NeedsConfirmation -> {
                resolveConfirmation(result)
            }
        }
    }

    private suspend fun resolveConfirmation(pending: CommandResult.NeedsConfirmation) {
        broadcastState(STATE_CONFIRM)
        audioFeedback.speak(pending.prompt)
        val reply = try {
            withContext(Dispatchers.Main) { speechEngine.listenForCommand() }
        } catch (_: Exception) { "" }

        if (reply.isBlank() || reply.lowercase().let { it.contains("no") || it.contains("cancel") }) {
            audioFeedback.speak("Okay, cancelled.")
            return
        }

        broadcastState(STATE_RESPOND)
        when (val data = pending.data) {
            is List<*> -> {
                val contacts = data.filterIsInstance<ContactEntry>()
                if (contacts.isEmpty()) {
                    audioFeedback.speak("Something went wrong. Try again.")
                    return
                }
                val picked = contacts.find { c ->
                    reply.lowercase().contains(c.displayName.lowercase().split(" ").first())
                } ?: contacts.first()
                audioFeedback.speak("Calling ${picked.displayName}.")
                contactRepository.initiateCall(this, picked.phones.first().number)
            }
            is ContactEntry -> {
                val lower = reply.lowercase()
                val phone: PhoneEntry? = data.phones.find { p ->
                    lower.contains(p.label.lowercase())
                } ?: if (lower.contains("yes") || lower.contains("first")) data.phones.first() else null

                if (phone != null) {
                    audioFeedback.speak("Calling ${data.displayName} on ${phone.label}.")
                    contactRepository.initiateCall(this, phone.number)
                } else {
                    audioFeedback.speak("Okay, cancelling.")
                }
            }
            else -> audioFeedback.speak("Something went wrong. Try again.")
        }
    }

    private fun broadcastState(state: String) =
        sendBroadcast(Intent(ACTION_STATE).putExtra(EXTRA_STATE, state))

    private fun broadcastError(code: String) =
        sendBroadcast(Intent(ACTION_ERROR).putExtra("error_code", code))

    private fun acquireWakeLock() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        // PARTIAL_WAKE_LOCK: keeps CPU running when screen off so wake word works
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Chief::WakeListener")
            .apply { acquire(12 * 60 * 60 * 1000L) } // 12 h max, service re-acquires
    }

    private fun buildNotification(): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, ChiefApplication.CHANNEL_WAKE)
            .setContentTitle("Chief")
            .setContentText("Listening for \"Hey Chief\"")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pi)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onDestroy() {
        scope.cancel()
        wakeWordDetector.release()
        audioFeedback.release()
        wakeLock?.release()
        super.onDestroy()
    }
}
