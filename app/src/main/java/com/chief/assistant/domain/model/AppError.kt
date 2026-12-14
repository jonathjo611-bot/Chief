package com.chief.assistant.domain.model

/**
 * AppError — sealed hierarchy of every user-facing error.
 *
 * All failures in the system are mapped to one of these before
 * reaching the UI. This prevents leaking internal exceptions
 * and ensures every failure has a clear, actionable message.
 */
sealed class AppError {

    // ── Permission errors ──────────────────────────────────────────────────
    object MicrophonePermissionDenied : AppError()
    object ContactsPermissionDenied   : AppError()
    object PhonePermissionDenied      : AppError()
    object OverlayPermissionDenied    : AppError()
    object AccessibilityNotEnabled    : AppError()
    object UsageStatsNotGranted       : AppError()

    // ── Audio / speech errors ──────────────────────────────────────────────
    object VoskModelNotFound          : AppError()
    object VoskModelLoadFailed        : AppError()
    data class SpeechRecognitionFailed(val reason: String) : AppError()
    object SpeechTimeout              : AppError()
    object NoSpeechDetected           : AppError()

    // ── Command errors ─────────────────────────────────────────────────────
    object UnrecognizedCommand        : AppError()
    data class ContactNotFound(val name: String) : AppError()
    object NoContactsPermission       : AppError()

    // ── Focus mode errors ──────────────────────────────────────────────────
    object FocusAlreadyActive         : AppError()
    object FocusNotActive             : AppError()

    // ── System errors ──────────────────────────────────────────────────────
    data class ServiceCrashed(val reason: String) : AppError()
    object DatabaseError              : AppError()
    object NetworkUnavailable         : AppError()

    /** Returns a short, human-readable message suitable for TTS and UI display */
    fun toUserMessage(): String = when (this) {
        MicrophonePermissionDenied  -> "Microphone permission is required. Please allow it in settings."
        ContactsPermissionDenied    -> "Contacts permission is needed to make calls."
        PhonePermissionDenied       -> "Phone permission is needed to initiate calls."
        OverlayPermissionDenied     -> "Overlay permission is required for Focus Mode."
        AccessibilityNotEnabled     -> "Enable Chief in Accessibility settings for Focus Mode."
        UsageStatsNotGranted        -> "Allow usage access in settings for Focus Mode to work."
        VoskModelNotFound           -> "Voice model not found. Please follow the setup instructions."
        VoskModelLoadFailed         -> "Failed to load the voice model. Try reinstalling."
        is SpeechRecognitionFailed  -> "Speech recognition failed: $reason"
        SpeechTimeout               -> "I didn't hear anything."
        NoSpeechDetected            -> "I didn't catch that — try again."
        UnrecognizedCommand         -> "I'm not sure how to help with that yet."
        is ContactNotFound          -> "I couldn't find $name in your contacts."
        NoContactsPermission        -> "I need contacts permission to make calls."
        FocusAlreadyActive          -> "Focus mode is already active."
        FocusNotActive              -> "Focus mode isn't on right now."
        is ServiceCrashed           -> "Something went wrong: $reason"
        DatabaseError               -> "Couldn't save that. Storage error."
        NetworkUnavailable          -> "No network connection."
    }
}
