package com.chief.assistant.focus

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * ChiefAccessibilityService
 *
 * Detects window-change events and blocks disallowed apps immediately
 * when they come into the foreground — no polling delay.
 *
 * This is the preferred Focus Mode enforcement mechanism.
 * UsageStats polling in FocusManager is the fallback when this isn't enabled.
 *
 * Privacy: only TYPE_WINDOW_STATE_CHANGED is subscribed.
 * canRetrieveWindowContent = false — we never read screen content.
 */
@AndroidEntryPoint
class ChiefAccessibilityService : AccessibilityService() {

    @Inject lateinit var focusManager: FocusManager

    companion object { private const val TAG = "A11yService" }

    override fun onServiceConnected() {
        serviceInfo = AccessibilityServiceInfo().apply {
            eventTypes           = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            feedbackType         = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags                = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            notificationTimeout  = 100
        }
        Log.d(TAG, "Accessibility service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        val fs = focusManager.state.value
        if (!fs.isActive || pkg !in fs.blockedPackages) return

        Log.d(TAG, "Blocked app via a11y: $pkg — navigating home")

        // Immediately go home — faster than the overlay appearing
        performGlobalAction(GLOBAL_ACTION_HOME)

        // Show overlay on top of home screen
        startService(
            Intent(this, FocusOverlayService::class.java).apply {
                action = FocusOverlayService.ACTION_SHOW_BLOCK
                putExtra("blocked_package", pkg)
            }
        )
    }

    override fun onInterrupt() { Log.d(TAG, "Accessibility service interrupted") }
}
