# ── Vosk speech recognition ─────────────────────────────────────────────────────
-keep class org.vosk.** { *; }
-dontwarn org.vosk.**

# ── Room ────────────────────────────────────────────────────────────────────────
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity    class * { *; }
-keep @androidx.room.Dao       interface * { *; }
-keep @androidx.room.Database  class * { *; }

# ── Hilt ────────────────────────────────────────────────────────────────────────
-keep class dagger.hilt.** { *; }
-dontwarn dagger.hilt.**
-keep @dagger.hilt.android.AndroidEntryPoint class *
-keep @dagger.hilt.android.HiltAndroidApp class *

# ── Kotlin coroutines ────────────────────────────────────────────────────────────
-keepnames class kotlinx.coroutines.** { *; }

# ── Keep all service/receiver/activity classes (Android framework reflection) ───
-keep class com.chief.assistant.service.**         { *; }
-keep class com.chief.assistant.focus.**           { *; }
-keep class com.chief.assistant.ui.MainActivity    { *; }
-keep class com.chief.assistant.ChiefApplication  { *; }
-keep class com.chief.assistant.onboarding.**      { *; }

# ── DataStore ────────────────────────────────────────────────────────────────────
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}

# ── Kotlin serialization / data classes ─────────────────────────────────────────
-keep class com.chief.assistant.domain.model.** { *; }
-keep class com.chief.assistant.data.**         { *; }
-keep class com.chief.assistant.focus.FocusState { *; }
