package com.chief.assistant.domain.model

/**
 * Command — the structured output of CommandParser.
 *
 * This is the contract between the parsing layer and the execution layer.
 * Every voice utterance becomes one of these, or an error.
 * Sealed = exhaustive when() in the executor — no unhandled cases.
 */
sealed class Command {

    // ── Phone ──────────────────────────────────────────────────────────────
    data class CallContact(val name: String) : Command()

    // ── Focus ──────────────────────────────────────────────────────────────
    data class StartFocus(val durationMinutes: Int?) : Command()   // null = indefinite
    object StopFocus                                 : Command()
    object GetFocusStatus                            : Command()

    // ── Memory ─────────────────────────────────────────────────────────────
    data class SaveNote(val content: String)         : Command()
    object ReadNotes                                 : Command()
    data class DeleteNote(val id: Long)              : Command()

    // ── System ─────────────────────────────────────────────────────────────
    object GetStatus                                 : Command()   // "Chief, status?"
    object Unknown                                   : Command()

    /** Human-readable label for logging and debug screen */
    fun label(): String = when (this) {
        is CallContact   -> "Call($name)"
        is StartFocus    -> "StartFocus(${durationMinutes ?: "∞"}min)"
        StopFocus        -> "StopFocus"
        GetFocusStatus   -> "GetFocusStatus"
        is SaveNote      -> "SaveNote(${content.take(30)}…)"
        ReadNotes        -> "ReadNotes"
        is DeleteNote    -> "DeleteNote($id)"
        GetStatus        -> "GetStatus"
        Unknown          -> "Unknown"
    }
}
