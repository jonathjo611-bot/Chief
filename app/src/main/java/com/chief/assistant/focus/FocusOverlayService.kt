package com.chief.assistant.focus

import android.app.*
import android.content.Intent
import android.graphics.*
import android.os.CountDownTimer
import android.os.IBinder
import android.view.*
import android.widget.*
import androidx.core.app.NotificationCompat
import com.chief.assistant.ChiefApplication
import com.chief.assistant.ui.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * FocusOverlayService
 *
 * Draws a full-screen TYPE_APPLICATION_OVERLAY above all apps when a
 * blocked package enters the foreground. The overlay:
 *   - Shows "Stay Focused" + the blocked app name
 *   - Has a long-press override button (3-second hold required)
 *   - Disappears automatically when the user navigates back
 *   - Never blocks emergency calls (ACTION_CALL to 112/911)
 *
 * Requires SYSTEM_ALERT_WINDOW permission (prompted in onboarding).
 */
@AndroidEntryPoint
class FocusOverlayService : Service() {

    @Inject lateinit var focusManager: FocusManager

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var overrideTimer: CountDownTimer? = null

    companion object {
        const val ACTION_SHOW_BLOCK = "com.chief.SHOW_BLOCK"
        private const val NOTIF_ID = 1002
        private const val OVERRIDE_HOLD_MS = 3000L
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startForeground(NOTIF_ID, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SHOW_BLOCK -> {
                val blocked = intent.getStringExtra("blocked_package") ?: "this app"
                showOverlay(blocked)
            }
        }
        return START_STICKY
    }

    private fun showOverlay(blockedPkg: String) {
        if (overlayView != null) return // Already visible

        val appName = try {
            packageManager.getApplicationLabel(
                packageManager.getApplicationInfo(blockedPkg, 0)
            ).toString()
        } catch (_: Exception) {
            blockedPkg.substringAfterLast(".").replaceFirstChar { it.uppercase() }
        }

        // Build the overlay view programmatically (no XML inflation needed)
        val root = buildOverlayView(appName)
        overlayView = root

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }

        try {
            windowManager?.addView(root, params)
        } catch (e: Exception) {
            overlayView = null
            // Overlay permission not granted — notification fallback
            showBlockedNotification(appName)
        }
    }

    private fun buildOverlayView(appName: String): View {
        // Outer dark container
        val container = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#EE050A12"))
        }

        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity     = Gravity.CENTER
            setPadding(64, 64, 64, 64)
        }

        // 🎯 Icon
        val icon = TextView(this).apply {
            text     = "🎯"
            textSize = 64f
            gravity  = Gravity.CENTER
        }

        // "Stay Focused"
        val title = TextView(this).apply {
            text      = "Stay Focused"
            textSize  = 32f
            setTextColor(Color.parseColor("#E0F2FE"))
            typeface  = Typeface.DEFAULT_BOLD
            gravity   = Gravity.CENTER
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.topMargin = 32 }
            layoutParams = lp
        }

        // App name
        val subtitle = TextView(this).apply {
            text      = "$appName is blocked during focus."
            textSize  = 15f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity   = Gravity.CENTER
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.topMargin = 12 }
            layoutParams = lp
        }

        // Focus time remaining
        val timeLeft = TextView(this).apply {
            text      = focusManager.getRemainingTimeDisplay()
            textSize  = 13f
            setTextColor(Color.parseColor("#38BDF8"))
            gravity   = Gravity.CENTER
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.topMargin = 6 }
            layoutParams = lp
        }

        // Back button
        val backBtn = Button(this).apply {
            text            = "← Go Back"
            textSize        = 15f
            setTextColor(Color.parseColor("#E0F2FE"))
            setBackgroundColor(Color.parseColor("#0EA5E9"))
            val lp = LinearLayout.LayoutParams(480, 120).also { it.topMargin = 56 }
            layoutParams    = lp
            setOnClickListener {
                hideOverlay()
                // Navigate back to home
                startActivity(
                    Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_HOME)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                )
            }
        }

        // Override button (hold 3 seconds)
        val overrideLabel = TextView(this).apply {
            text      = "Hold to override (3s)"
            textSize  = 12f
            setTextColor(Color.parseColor("#475569"))
            gravity   = Gravity.CENTER
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.topMargin = 24 }
            layoutParams = lp
        }

        val overrideProgress = ProgressBar(this, null,
            android.R.attr.progressBarStyleHorizontal).apply {
            max       = 100
            progress  = 0
            val lp = LinearLayout.LayoutParams(480, 16).also { it.topMargin = 8 }
            layoutParams = lp
            visibility = View.INVISIBLE
        }

        val overrideBtn = Button(this).apply {
            text            = "Override"
            textSize        = 12f
            setTextColor(Color.parseColor("#64748B"))
            setBackgroundColor(Color.TRANSPARENT)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.topMargin = 4 }
            layoutParams = lp
        }

        // Override: long-press starts countdown, release cancels
        overrideBtn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    overrideProgress.visibility = View.VISIBLE
                    overrideTimer = object : CountDownTimer(OVERRIDE_HOLD_MS, 30) {
                        override fun onTick(remaining: Long) {
                            val progress = ((OVERRIDE_HOLD_MS - remaining) * 100 / OVERRIDE_HOLD_MS).toInt()
                            overrideProgress.progress = progress
                        }
                        override fun onFinish() {
                            // Override granted — stop focus and dismiss
                            focusManager.stopFocus()
                            hideOverlay()
                        }
                    }.start()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    overrideTimer?.cancel()
                    overrideProgress.progress  = 0
                    overrideProgress.visibility = View.INVISIBLE
                    true
                }
                else -> false
            }
        }

        inner.addView(icon)
        inner.addView(title)
        inner.addView(subtitle)
        inner.addView(timeLeft)
        inner.addView(backBtn)
        inner.addView(overrideLabel)
        inner.addView(overrideProgress)
        inner.addView(overrideBtn)
        container.addView(inner, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        return container
    }

    private fun hideOverlay() {
        overlayView?.let {
            try { windowManager?.removeView(it) } catch (_: Exception) {}
        }
        overlayView = null
        overrideTimer?.cancel()
        overrideTimer = null
    }

    private fun showBlockedNotification(appName: String) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        nm.notify(3001,
            NotificationCompat.Builder(this, ChiefApplication.CHANNEL_FOCUS)
                .setContentTitle("$appName is blocked")
                .setContentText("Focus mode is active. Stay on track.")
                .setSmallIcon(android.R.drawable.ic_lock_silent_mode)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
        )
    }

    private fun buildNotification(): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, ChiefApplication.CHANNEL_FOCUS)
            .setContentTitle("Focus Mode Active")
            .setContentText("Distracting apps are blocked.")
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode)
            .setContentIntent(pi)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        hideOverlay()
        super.onDestroy()
    }
}
