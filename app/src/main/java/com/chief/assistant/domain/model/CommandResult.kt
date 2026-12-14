package com.chief.assistant.domain.model

/**
 * CommandResult — what the executor sends back to the service.
 * The service converts this to a TTS response and UI state update.
 */
sealed class CommandResult {
    data class Success(val message: String, val extra: Any? = null) : CommandResult()
    data class Failure(val error: AppError)                         : CommandResult()
    data class NeedsConfirmation(val prompt: String, val data: Any) : CommandResult()
}
