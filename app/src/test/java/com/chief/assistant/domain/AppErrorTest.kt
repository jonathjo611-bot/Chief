package com.chief.assistant.domain

import com.chief.assistant.domain.model.AppError
import org.junit.Assert.*
import org.junit.Test

/** Verifies AppError messages are non-empty and user-friendly */
class AppErrorTest {

    @Test fun `all errors produce non-blank messages`() {
        val errors = listOf(
            AppError.MicrophonePermissionDenied,
            AppError.ContactsPermissionDenied,
            AppError.PhonePermissionDenied,
            AppError.OverlayPermissionDenied,
            AppError.AccessibilityNotEnabled,
            AppError.UsageStatsNotGranted,
            AppError.VoskModelNotFound,
            AppError.VoskModelLoadFailed,
            AppError.SpeechRecognitionFailed("network error"),
            AppError.SpeechTimeout,
            AppError.NoSpeechDetected,
            AppError.UnrecognizedCommand,
            AppError.ContactNotFound("John"),
            AppError.NoContactsPermission,
            AppError.FocusAlreadyActive,
            AppError.FocusNotActive,
            AppError.ServiceCrashed("NPE"),
            AppError.DatabaseError,
            AppError.NetworkUnavailable
        )
        errors.forEach { error ->
            val msg = error.toUserMessage()
            assertTrue("Empty message for $error", msg.isNotBlank())
            assertTrue("Message too short for $error", msg.length > 5)
        }
    }

    @Test fun `ContactNotFound includes name`() {
        val msg = AppError.ContactNotFound("Alice").toUserMessage()
        assertTrue("Expected name in message", msg.contains("Alice"))
    }

    @Test fun `SpeechRecognitionFailed includes reason`() {
        val msg = AppError.SpeechRecognitionFailed("timeout").toUserMessage()
        assertTrue("Expected reason in message", msg.contains("timeout"))
    }

    @Test fun `ServiceCrashed includes reason`() {
        val msg = AppError.ServiceCrashed("OOM").toUserMessage()
        assertTrue("Expected reason in message", msg.contains("OOM"))
    }

    @Test fun `messages do not contain raw class names`() {
        val errors = listOf(
            AppError.UnrecognizedCommand,
            AppError.DatabaseError,
            AppError.FocusAlreadyActive
        )
        errors.forEach { error ->
            val msg = error.toUserMessage()
            assertFalse("Raw class name in message: $msg",
                msg.contains("class") || msg.contains("Exception") || msg.contains("Error("))
        }
    }
}
