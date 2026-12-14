# Chief Android — Setup Guide

## Prerequisites
- Android Studio Hedgehog or newer
- Android SDK 34
- Min device: Android 8.0 (API 26)

---

## 1. Download the Vosk Model

Chief uses Vosk for offline, on-device wake word detection.

```bash
# Download the small English model (~40MB) from alphacephei.com/vosk/models
# Direct link: https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip

wget https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip
unzip vosk-model-small-en-us-0.15.zip
# Rename to match expected path:
mv vosk-model-small-en-us-0.15 vosk-model-small-en
# Copy to assets:
cp -r vosk-model-small-en app/src/main/assets/
```

The model directory must be at:
```
app/src/main/assets/vosk-model-small-en/
├── am/
├── conf/
├── graph/
├── ivector/
└── README
```

## 2. Add the Vosk Android library

The code imports `org.vosk`, but the dependency is not enabled in `app/build.gradle`. Do one of:

- Uncomment / add `implementation 'com.alphacephei:vosk-android:0.3.47'` in `app/build.gradle`, or
- Place `vosk-android-0.3.47.aar` in `app/libs/` (already picked up by the `fileTree` line).

Vosk may also need the JNA library (`net.java.dev.jna:jna`) as an AAR; check the Vosk Android docs for the version matching 0.3.47.

## 2b. Add launcher icons

`AndroidManifest.xml` references `@mipmap/ic_launcher` and `@mipmap/ic_launcher_round`, which are not in the repo. In Android Studio use *File > New > Image Asset* to generate them, or the build will fail at resource linking.

## 3. Build & Run

```bash
# Open in Android Studio and sync Gradle, OR (after running `gradle wrapper` once,
# since no wrapper is included in the repo):
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

## 4. Grant Permissions (one-time)

The app will prompt for:

| Permission | Why |
|---|---|
| Microphone | Wake word detection + voice commands |
| Contacts | "Call John" — contact lookup |
| Phone | Initiate calls via system dialer |
| Notifications | Foreground service notification |
| Display over apps | Focus mode block overlay |
| Accessibility Service | Instant focus mode blocking |
| Usage Stats | Detect active app (focus mode fallback) |

**Accessibility + Usage Stats** require manual granting:
- Settings → Accessibility → Chief → Enable
- Settings → Apps → Special app access → Usage access → Chief → Allow

**Overlay permission:**
- Tap "Grant overlay permission" in the Settings tab
- Or: Settings → Apps → Chief → Display over other apps → Allow

---

## Architecture Overview

```
                    ┌────────────────────────────────────────┐
                    │         ChiefVoiceService              │
                    │         (Foreground Service)           │
                    │                                        │
                    │  ┌───────────────┐  ┌──────────────┐  │
                    │  │ WakeWord      │  │ Speech       │  │
                    │  │ Detector      │  │ Recognition  │  │
                    │  │ (Vosk/offline)│  │ (Android STT)│  │
                    │  └──────┬────────┘  └──────┬───────┘  │
                    │         │                   │          │
                    │    "Hey Chief"          transcription  │
                    │         │                   │          │
                    │         └─────────┬──────────┘         │
                    │                   ▼                    │
                    │           CommandParser                  │
                    │         (pure function)                 │
                    │                   │                    │
                    │        ┌──────────┼──────────┐         │
                    │        ▼          ▼          ▼         │
                    │   CallCommand  FocusCmd  MemoryCmd     │
                    │        │          │          │         │
                    └────────┼──────────┼──────────┼─────────┘
                             │          │          │
                    ┌────────▼───┐ ┌────▼──────┐ ┌▼────────────┐
                    │ Contact    │ │ Focus     │ │ Note        │
                    │ Resolver   │ │ Manager   │ │ Repository  │
                    │ (Contacts) │ │ (Overlay) │ │ (Room DB)   │
                    └────────────┘ └───────────┘ └─────────────┘
                             │
                    ┌────────▼──────────────┐
                    │  ChiefViewModel       │
                    │  (Broadcasts → UI)    │
                    └────────┬──────────────┘
                             │
                    ┌────────▼──────────────┐
                    │  Compose UI           │
                    │  - AssistantScreen    │
                    │  - FocusScreen        │
                    │  - NotesScreen        │
                    │  - SettingsScreen     │
                    └───────────────────────┘
```

## Data Flow

1. **Wake word loop:**
   `Microphone → Vosk → "hey chief" detected → vibrate + TTS response`

2. **Command flow:**
   `Android STT → transcript → CommandParser → Command sealed class → handler → AudioFeedback`

3. **Focus mode:**
   `Command.StartFocus → FocusManager.startFocus() → FocusOverlayService started →
   UsageStats poll every 1.5s → blocked app detected → overlay shown`

4. **Notes:**
   `Command.SaveNote → NoteRepository.saveNote() → Room SQLite →
   Command.ReadNotes → getNotesAsText() → TTS readback`

## Battery Impact

| Component | Strategy | Typical drain |
|---|---|---|
| Vosk wake listener | 16kHz mono, grammar-restricted | ~2-4% per hour |
| PARTIAL_WAKE_LOCK | Released & re-acquired in service | Minimal |
| UsageStats poll | 1.5s interval, only during focus mode | Negligible |
| TTS / SpeechRecognizer | On-demand only | Negligible |

## Privacy

- Wake word detection: fully on-device (Vosk, no network)
- Speech-to-text: Android system STT (Google by default; can be replaced with offline Vosk for full privacy)
- Notes: stored in app-private SQLite DB, never transmitted
- Contacts: read on-demand, never stored or transmitted
- No analytics, no crash reporting, no telemetry

## Running Tests

```bash
./gradlew testDebugUnitTest   # JVM unit tests, no device needed
# There are no instrumented (connectedAndroidTest) tests in this repo.
```
