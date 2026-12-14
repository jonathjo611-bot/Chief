package com.chief.assistant

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class ChiefApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(NotificationManager::class.java)

        // Wake listener — silent, lowest priority, always visible so Android
        // knows the service is legitimate (foreground service requirement)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_WAKE, "Chief Listener", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Shows while Chief listens for your wake word"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
        )

        // Focus mode — low priority, user-visible session indicator
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_FOCUS, "Focus Mode", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows during active focus sessions"
                setSound(null, null)
            }
        )

        // Alerts — normal priority for blocked-app fallback notifications
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERT, "Chief Alerts", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Blocked app alerts when overlay permission isn't granted"
            }
        )
    }

    companion object {
        const val CHANNEL_WAKE  = "chief_wake"
        const val CHANNEL_FOCUS = "chief_focus"
        const val CHANNEL_ALERT = "chief_alert"

        // Asset folder name for the Vosk small-en model (~40 MB)
        // Must exist at: app/src/main/assets/vosk-model-small-en/
        const val VOSK_MODEL_PATH = "vosk-model-small-en"
    }
}
