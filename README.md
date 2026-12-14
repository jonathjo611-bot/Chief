# Chief — On-Device Android Voice Assistant

An Android voice assistant built with Kotlin and Jetpack Compose. Say "Hey Chief" to call a contact, start a focus session that blocks distracting apps, or save and read back quick notes.

Wake-word detection, command parsing, notes and focus mode all run on the device. The one exception is the ~2-4 second command clip, which is transcribed by Android's built-in speech recognizer (see [Privacy](#privacy)).

> **Status:** early-stage project. The code has not been verified on a physical device by the author of this README, and the repo does not build out of the box yet. See [Known issues](#known-issues).

---

## Features

| Feature | Implementation |
|---|---|
| Wake word "Hey Chief" | Vosk offline speech recognition (grammar-restricted) |
| Voice commands | Android system STT — only used for ~2-4s command clips |
| Call contacts | Fuzzy name matching against device contacts |
| Focus mode | App blocking via Accessibility Service + system overlay |
| Notes | Local Room SQLite — never transmitted |
| Command parsing, notes, focus logic | On-device |

---

## Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                      UI (Jetpack Compose)                       │
│  AssistantScreen  FocusScreen  NotesScreen  SettingsScreen      │
│  OnboardingScreen              DebugScreen                      │
└────────────────────────┬────────────────────────────────────────┘
                         │ StateFlow / Broadcasts
┌────────────────────────▼────────────────────────────────────────┐
│                    ViewModel Layer                              │
│       ChiefViewModel         OnboardingViewModel               │
│       DebugViewModel                                           │
└────────────────────────┬────────────────────────────────────────┘
                         │
┌────────────────────────▼────────────────────────────────────────┐
│                   Domain Layer (Business Logic)                 │
│                                                                 │
│   ┌──────────────┐  ┌────────────────┐  ┌──────────────────┐   │
│   │CommandParser │→ │ CommandHandler │→ │  ActionExecutor  │   │
│   │  (Layer 1)   │  │  (Layer 2)     │  │   (Layer 3)      │   │
│   │  parse text  │  │  route/guard   │  │  perform action  │   │
│   └──────────────┘  └────────────────┘  └──────────────────┘   │
│                                                                 │
│   AppError (sealed) · Command (sealed) · CommandResult         │
└────────────────────────┬────────────────────────────────────────┘
                         │
┌────────────────────────▼────────────────────────────────────────┐
│                     Data Layer                                  │
│   ContactRepository   NoteRepository   ChiefPreferences        │
│   (Contacts API)      (Room SQLite)    (DataStore)             │
└────────────────────────┬────────────────────────────────────────┘
                         │
┌────────────────────────▼────────────────────────────────────────┐
│                   System Layer                                  │
│   WakeWordDetector     SpeechRecognitionEngine   AudioFeedback  │
│   (Vosk / offline)     (Android STT)             (TTS+vibrate)  │
│   FocusManager         FocusOverlayService        A11yService   │
│   ChiefVoiceService    BootReceiver                             │
└─────────────────────────────────────────────────────────────────┘
```

## Voice Command Flow

```
Microphone
    │
    ▼ (continuous, grammar-restricted)
WakeWordDetector ──── "hey chief" detected ──────────────────────┐
                                                                  │
                                              vibrate + TTS wake response
                                                                  │
                                              SpeechRecognitionEngine
                                              (Android STT ~2-4s clip)
                                                                  │
                                                    raw text
                                                                  │
                                              ┌───────────────────▼──────────┐
                                              │  CommandParser.parse(text)   │
                                              │  (pure function, no Android) │
                                              └───────────────────┬──────────┘
                                                                  │ Command sealed class
                                              ┌───────────────────▼──────────┐
                                              │  CommandHandler.handle(cmd)  │
                                              │  (routing, guard conditions) │
                                              └───────────────────┬──────────┘
                                                                  │
                                              ┌───────────────────▼──────────┐
                                              │      ActionExecutor          │
                                              │  executeCall / startFocus /  │
                                              │  savNote / readNotes / ...   │
                                              └───────────────────┬──────────┘
                                                                  │ CommandResult
                                              ┌───────────────────▼──────────┐
                                              │       AudioFeedback          │
                                              │   TTS response + vibration   │
                                              └───────────────────┬──────────┘
                                                                  │ broadcast
                                              ┌───────────────────▼──────────┐
                                              │    UI state update           │
                                              └──────────────────────────────┘
```

---

## File Structure

```
app/src/main/java/com/chief/assistant/
│
├── ChiefApplication.kt              Hilt entry point, notification channels
│
├── audio/
│   ├── WakeWordDetector.kt          Vosk offline wake word (var callback)
│   ├── SpeechRecognitionEngine.kt   Android STT as suspend fun
│   └── AudioFeedback.kt             TTS + vibration (singleton)
│
├── domain/
│   ├── command/
│   │   ├── CommandParser.kt         Layer 1: text → Command (pure function)
│   │   ├── CommandHandler.kt        Layer 2: Command → route/guard
│   │   └── ActionExecutor.kt        Layer 3: perform action → CommandResult
│   └── model/
│       ├── AppError.kt              Sealed error hierarchy, user messages
│       ├── Command.kt               Sealed command types
│       └── CommandResult.kt         Success / Failure / NeedsConfirmation
│
├── data/
│   ├── contacts/ContactRepository.kt  Fuzzy search, call initiation
│   ├── notes/NoteRepository.kt        Room DB, notes CRUD + TTS formatting
│   └── preferences/ChiefPreferences.kt  DataStore — all configurable values
│
├── focus/
│   ├── FocusManager.kt              State, polling, auto-stop, prefs-driven
│   ├── FocusOverlayService.kt       System overlay + 3s hold-to-override
│   └── ChiefAccessibilityService.kt Instant blocking via window events
│
├── service/
│   ├── ChiefVoiceService.kt         State machine, wires all 3 layers
│   └── BootReceiver.kt              Restarts service after reboot
│
├── onboarding/
│   ├── OnboardingViewModel.kt       Permission state, step logic
│   └── OnboardingScreen.kt          Animated step-by-step UI
│
├── debug/
│   ├── DebugViewModel.kt            Rolling log, metrics
│   └── DebugScreen.kt               Internal diagnostic panel
│
├── ui/
│   ├── MainActivity.kt              Onboarding gate, Compose host
│   ├── ChiefViewModel.kt            State aggregation, broadcast receiver
│   └── ChiefApp.kt                  4 screens + error banner
│
└── di/AppModule.kt                  Hilt bindings
```

---

## Setup

Full steps are in [SETUP.md](SETUP.md). In short:

1. Download the Vosk small English model and place it at `app/src/main/assets/vosk-model-small-en/`.
2. Add the Vosk Android library (the dependency line in `app/build.gradle` is currently commented out).
3. Add launcher icons (the manifest references `@mipmap/ic_launcher`, which is not in the repo yet).
4. Open the project in Android Studio, sync Gradle, and run on a device (Android 8.0 / API 26 or newer).

The repo does not include a Gradle wrapper, so use Android Studio, or run `gradle wrapper` once to generate `./gradlew`.

---

## Running Tests

The unit tests are plain JVM tests (no device needed). Once the project builds:

```bash
./gradlew testDebugUnitTest
```

Suites in `app/src/test/java/com/chief/assistant/domain/`:

- **CommandParserTest**: the text-to-command parser across all command types, case-insensitivity and edge cases
- **AppErrorTest**: every error type produces a readable user message
- **CommandModelTest**: command model behaviour such as label truncation

I have not run these suites myself; run them locally before relying on them.

---

## Voice Commands

| Say | Action |
|---|---|
| "Hey Chief" | Activates assistant |
| "Call John" / "Ring Sarah" / "Phone Dad" | Calls matching contact |
| "Focus for 1 hour" / "Focus for 30 minutes" | Starts timed focus mode |
| "Start focus mode" / "Enable focus" | Starts indefinite focus mode |
| "Stop focus mode" / "Turn off focus" | Ends focus session |
| "How long left?" / "Focus status" | Reports remaining time |
| "Remember to buy milk" | Saves a note |
| "Note down dentist at 3pm" | Saves a note |
| "What did I note?" / "Show my notes" | Reads back last 5 notes |
| "Status" / "How are you?" | Reports Chief's current state |

---

## Privacy

| Data | Where it lives | Leaves the device? |
|---|---|---|
| Wake-word audio | Processed by Vosk on-device | No |
| Command audio (~2-4s) | Android system speech recognizer | Possibly. It is usually Google's recognizer and may use the network, depending on the device |
| Notes | Room SQLite (app-private) | No |
| Contacts | Read on demand, not cached | No |
| Focus sessions | Memory only | No |
| Preferences | DataStore (app-private) | No |
| Analytics / crash reporting | None included | n/a |

To make command transcription fully offline, replace `SpeechRecognitionEngine` with a second Vosk recognizer using a full-vocabulary model. The three-layer command pipeline keeps that change contained to one component.

---

## Battery Usage

| Component | Strategy | Impact |
|---|---|---|
| Vosk wake listener | 16kHz mono, grammar ["hey chief"] only | ~2-4% /hr |
| PARTIAL_WAKE_LOCK | Held by service, 12h max, re-acquired | Minimal |
| UsageStats poll | 1.5s interval, only during focus mode | Negligible |
| Accessibility service | Event-driven (no polling) | ~0% |
| TTS + STT | On-demand, seconds per session | Negligible |

These battery figures are design estimates, not measurements.

---

## Known issues

- **Does not build as-is.** The Vosk library is not declared as a Gradle dependency, and the launcher icon files referenced in `AndroidManifest.xml` are missing.
- **No Gradle wrapper** is included (`gradlew` / `gradle/`).
- **Vosk model not included.** It is large, so you download it yourself (see SETUP.md). Wake-word detection will not work without it.
- Focus mode needs the Accessibility Service, Usage Access and overlay permissions, all granted manually in system settings.
- Unit tests have not been run by the author of this README, and there are no instrumented (on-device) tests.

## License

No license file is included yet. Until one is added, default copyright applies and others have no explicit permission to reuse the code.
