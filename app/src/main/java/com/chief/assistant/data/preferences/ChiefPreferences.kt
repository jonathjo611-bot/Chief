package com.chief.assistant.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("chief_prefs")

/**
 * ChiefPreferences — all user-configurable settings backed by DataStore.
 *
 * Every previously hardcoded value lives here:
 *   - Blocked app list
 *   - Wake word (future: swappable)
 *   - Focus mode defaults
 *   - Onboarding completion state
 *
 * DataStore is async (no ANRs on main thread) and crash-safe.
 */
@Singleton
class ChiefPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        val KEY_ONBOARDING_DONE    = booleanPreferencesKey("onboarding_done")
        val KEY_WAKE_WORD          = stringPreferencesKey("wake_word")
        val KEY_BLOCKED_APPS       = stringSetPreferencesKey("blocked_apps")
        val KEY_DEFAULT_FOCUS_MINS = intPreferencesKey("default_focus_mins")
        val KEY_TTS_SPEED          = floatPreferencesKey("tts_speed")
        val KEY_VIBRATE_ON_WAKE    = booleanPreferencesKey("vibrate_on_wake")

        val DEFAULT_BLOCKED_APPS = setOf(
            "com.instagram.android",
            "com.google.android.youtube",
            "com.reddit.frontpage",
            "com.linkedin.android",
            "com.whatsapp",
            "com.facebook.katana",
            "com.twitter.android",
            "com.tiktok.android",
            "com.snapchat.android"
        )
    }

    private val store = context.dataStore

    val onboardingDone: Flow<Boolean> = store.data
        .catch { emit(emptyPreferences()) }
        .map { it[KEY_ONBOARDING_DONE] ?: false }

    val wakeWord: Flow<String> = store.data
        .catch { emit(emptyPreferences()) }
        .map { it[KEY_WAKE_WORD] ?: "hey chief" }

    val blockedApps: Flow<Set<String>> = store.data
        .catch { emit(emptyPreferences()) }
        .map { it[KEY_BLOCKED_APPS] ?: DEFAULT_BLOCKED_APPS }

    val defaultFocusMinutes: Flow<Int?> = store.data
        .catch { emit(emptyPreferences()) }
        .map { it[KEY_DEFAULT_FOCUS_MINS].let { v -> if (v == 0) null else v } }

    val ttsSpeed: Flow<Float> = store.data
        .catch { emit(emptyPreferences()) }
        .map { it[KEY_TTS_SPEED] ?: 0.95f }

    val vibrateOnWake: Flow<Boolean> = store.data
        .catch { emit(emptyPreferences()) }
        .map { it[KEY_VIBRATE_ON_WAKE] ?: true }

    suspend fun setOnboardingDone(done: Boolean) {
        store.edit { it[KEY_ONBOARDING_DONE] = done }
    }

    suspend fun setBlockedApps(apps: Set<String>) {
        store.edit { it[KEY_BLOCKED_APPS] = apps }
    }

    suspend fun addBlockedApp(pkg: String) {
        store.edit {
            val current = it[KEY_BLOCKED_APPS] ?: DEFAULT_BLOCKED_APPS
            it[KEY_BLOCKED_APPS] = current + pkg
        }
    }

    suspend fun removeBlockedApp(pkg: String) {
        store.edit {
            val current = it[KEY_BLOCKED_APPS] ?: DEFAULT_BLOCKED_APPS
            it[KEY_BLOCKED_APPS] = current - pkg
        }
    }

    suspend fun setDefaultFocusMinutes(mins: Int?) {
        store.edit { it[KEY_DEFAULT_FOCUS_MINS] = mins ?: 0 }
    }

    suspend fun setTtsSpeed(speed: Float) {
        store.edit { it[KEY_TTS_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setVibrateOnWake(vibrate: Boolean) {
        store.edit { it[KEY_VIBRATE_ON_WAKE] = vibrate }
    }
}
