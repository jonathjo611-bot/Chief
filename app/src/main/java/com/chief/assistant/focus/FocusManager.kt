package com.chief.assistant.focus

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.util.Log
import com.chief.assistant.data.preferences.ChiefPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

data class FocusState(
    val isActive: Boolean = false,
    val startTimeMs: Long = 0L,
    val durationMinutes: Int? = null,
    val blockedPackages: Set<String> = emptySet()
)

@Singleton
class FocusManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: ChiefPreferences
) {
    private val _state = MutableStateFlow(FocusState())
    val state: StateFlow<FocusState> = _state.asStateFlow()

    private var monitorJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    companion object {
        private const val TAG = "FocusManager"
        private const val POLL_MS = 1500L
    }

    suspend fun startFocus(durationMinutes: Int? = null) {
        // Always read blocked apps from preferences — never hardcoded
        val blocked = prefs.blockedApps.first()
        val newState = FocusState(
            isActive       = true,
            startTimeMs    = System.currentTimeMillis(),
            durationMinutes = durationMinutes,
            blockedPackages = blocked
        )
        _state.value = newState
        Log.d(TAG, "Focus started: ${durationMinutes}min, ${blocked.size} apps blocked")

        context.startForegroundService(
            Intent(context, FocusOverlayService::class.java).apply {
                putExtra("duration_minutes", durationMinutes ?: -1)
            }
        )
        startMonitor(blocked, durationMinutes)
    }

    fun stopFocus() {
        _state.value = FocusState(isActive = false)
        monitorJob?.cancel()
        monitorJob = null
        context.stopService(Intent(context, FocusOverlayService::class.java))
        Log.d(TAG, "Focus stopped")
    }

    fun getRemainingTimeDisplay(): String {
        val s = _state.value
        if (!s.isActive) return "Focus mode is off."
        val dur = s.durationMinutes ?: return "Focus is active with no time limit."
        val elapsedMins = (System.currentTimeMillis() - s.startTimeMs) / 60_000
        val remaining   = dur - elapsedMins
        return when {
            remaining <= 0 -> "Time is up."
            remaining < 60 -> "${remaining} minute${if (remaining != 1L) "s" else ""} remaining."
            else -> {
                val h = remaining / 60; val m = remaining % 60
                if (m > 0) "${h}h ${m}m remaining." else "${h} hour${if (h != 1L) "s" else ""} remaining."
            }
        }
    }

    private fun startMonitor(blocked: Set<String>, durationMinutes: Int?) {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            val endMs = durationMinutes?.let { System.currentTimeMillis() + it * 60_000L }
            while (isActive) {
                if (endMs != null && System.currentTimeMillis() >= endMs) {
                    Log.d(TAG, "Duration elapsed — auto-stopping focus")
                    withContext(Dispatchers.Main) { stopFocus() }
                    break
                }
                val fg = getForegroundPackage()
                if (fg != null && fg in blocked) {
                    Log.d(TAG, "Blocked app in foreground: $fg")
                    context.startService(
                        Intent(context, FocusOverlayService::class.java).apply {
                            action = FocusOverlayService.ACTION_SHOW_BLOCK
                            putExtra("blocked_package", fg)
                        }
                    )
                }
                delay(POLL_MS)
            }
        }
    }

    private fun getForegroundPackage(): String? = try {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 10_000L, now)
            ?.maxByOrNull { it.lastTimeUsed }?.packageName
    } catch (e: Exception) {
        Log.w(TAG, "UsageStats unavailable: ${e.message}")
        null
    }
}
