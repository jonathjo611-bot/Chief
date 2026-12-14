package com.chief.assistant.onboarding

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chief.assistant.data.preferences.ChiefPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingStep(
    val id: String,
    val title: String,
    val description: String,
    val why: String,
    val buttonLabel: String,
    val isGranted: Boolean = false,
    val isOptional: Boolean = false
)

data class OnboardingUiState(
    val steps: List<OnboardingStep> = emptyList(),
    val currentIndex: Int = 0,
    val isComplete: Boolean = false
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: ChiefPreferences
) : ViewModel() {

    private val _state = MutableStateFlow(OnboardingUiState())
    val state = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        val steps = buildSteps()
        val currentIndex = steps.indexOfFirst { !it.isGranted }.let { if (it < 0) steps.size else it }
        _state.update { it.copy(steps = steps, currentIndex = currentIndex) }
        if (currentIndex >= steps.size) markComplete()
    }

    private fun buildSteps() = listOf(
        OnboardingStep(
            id          = "microphone",
            title       = "Microphone Access",
            description = "Chief needs to hear you to work.",
            why         = "Used exclusively for wake word and voice commands. Audio is never stored or sent anywhere.",
            buttonLabel = "Allow Microphone",
            isGranted   = hasPermission(Manifest.permission.RECORD_AUDIO)
        ),
        OnboardingStep(
            id          = "contacts",
            title       = "Contacts Access",
            description = "Needed to make calls by name.",
            why         = "Chief reads contact names to match your \"Call John\" commands. Nothing is uploaded.",
            buttonLabel = "Allow Contacts",
            isGranted   = hasPermission(Manifest.permission.READ_CONTACTS)
        ),
        OnboardingStep(
            id          = "phone",
            title       = "Phone Calls",
            description = "Required to place calls directly.",
            why         = "Chief uses the system dialer — the call itself is handled by Android, not Chief.",
            buttonLabel = "Allow Phone",
            isGranted   = hasPermission(Manifest.permission.CALL_PHONE)
        ),
        OnboardingStep(
            id          = "overlay",
            title       = "Display Over Other Apps",
            description = "Shows the Focus Mode block screen.",
            why         = "Without this, Chief can't show the \"Stay focused\" overlay when you open a blocked app.",
            buttonLabel = "Grant Overlay Permission",
            isGranted   = Settings.canDrawOverlays(context)
        ),
        OnboardingStep(
            id          = "accessibility",
            title       = "Accessibility Service",
            description = "Detects which app is in the foreground instantly.",
            why         = "The fastest way to block apps. Without it, Chief uses a polling fallback which is slightly slower.",
            buttonLabel = "Enable in Settings",
            isGranted   = isAccessibilityEnabled(),
            isOptional  = true
        ),
        OnboardingStep(
            id          = "usage_stats",
            title       = "Usage Access",
            description = "Fallback for detecting active apps.",
            why         = "Used only if Accessibility Service is disabled. Chief checks which app is open to enforce Focus Mode.",
            buttonLabel = "Grant Usage Access",
            isGranted   = hasUsageStatsPermission(),
            isOptional  = true
        )
    )

    fun getIntentForStep(step: OnboardingStep): Intent = when (step.id) {
        "microphone", "contacts", "phone" ->
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        "overlay" ->
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}"))
        "accessibility" ->
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        "usage_stats" ->
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        else ->
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    }

    fun markComplete() {
        viewModelScope.launch {
            prefs.setOnboardingDone(true)
            _state.update { it.copy(isComplete = true) }
        }
    }

    fun skipOptional() {
        val steps = _state.value.steps
        val nextRequired = steps.drop(_state.value.currentIndex + 1)
            .indexOfFirst { !it.isGranted && !it.isOptional }
        val next = if (nextRequired < 0) steps.size
                   else _state.value.currentIndex + 1 + nextRequired
        _state.update { it.copy(currentIndex = next) }
        if (next >= steps.size) markComplete()
    }

    private fun hasPermission(p: String) =
        ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    private fun isAccessibilityEnabled(): Boolean {
        return try {
            Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_ENABLED
            ) == 1
        } catch (_: Exception) { false }
    }

    private fun hasUsageStatsPermission(): Boolean {
        return try {
            val um = context.getSystemService(Context.USAGE_STATS_SERVICE)
                as android.app.usage.UsageStatsManager
            um.queryUsageStats(
                android.app.usage.UsageStatsManager.INTERVAL_DAILY,
                System.currentTimeMillis() - 10_000,
                System.currentTimeMillis()
            )?.isNotEmpty() == true
        } catch (_: Exception) { false }
    }
}
