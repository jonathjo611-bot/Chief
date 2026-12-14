package com.chief.assistant.domain.command

import android.content.Context
import android.util.Log
import com.chief.assistant.data.contacts.ContactRepository
import com.chief.assistant.data.notes.NoteRepository
import com.chief.assistant.domain.model.AppError
import com.chief.assistant.domain.model.CommandResult
import com.chief.assistant.focus.FocusManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ActionExecutor
 *
 * Layer 3 of the command system. Contains the actual implementation
 * of each action. Each method returns a [CommandResult] so the caller
 * can respond with the right TTS message.
 *
 * This is the only layer that touches repositories and system APIs.
 * Keeping side effects here makes CommandParser and CommandHandler
 * independently testable.
 */
@Singleton
class ActionExecutor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val contactRepository: ContactRepository,
    private val noteRepository: NoteRepository,
    private val focusManager: FocusManager
) {
    companion object { private const val TAG = "ActionExecutor" }

    // ── Call ───────────────────────────────────────────────────────────────
    suspend fun executeCall(name: String): CommandResult = withContext(Dispatchers.IO) {
        Log.d(TAG, "executeCall: $name")
        val contacts = contactRepository.findByName(name)
        when {
            contacts.isEmpty() ->
                CommandResult.Failure(AppError.ContactNotFound(name))
            contacts.size == 1 && contacts[0].phones.size == 1 -> {
                val c = contacts[0]
                contactRepository.initiateCall(context, c.phones[0].number)
                CommandResult.Success("Calling ${c.displayName}.")
            }
            contacts.size == 1 -> {
                // One contact, multiple numbers → need confirmation
                val c    = contacts[0]
                val opts = c.phones.joinToString(" or ") { it.label }
                CommandResult.NeedsConfirmation(
                    prompt = "Do you want to call ${c.displayName} on $opts?",
                    data   = c
                )
            }
            else -> {
                // Multiple contacts → ask which one
                val names = contacts.take(3).joinToString(", ") { it.displayName }
                CommandResult.NeedsConfirmation(
                    prompt = "Found a few contacts: $names. Which one?",
                    data   = contacts
                )
            }
        }
    }

    // ── Focus ──────────────────────────────────────────────────────────────
    suspend fun executeStartFocus(durationMinutes: Int?): CommandResult {
        Log.d(TAG, "executeStartFocus: ${durationMinutes}min")
        if (focusManager.state.value.isActive) {
            return CommandResult.Failure(AppError.FocusAlreadyActive)
        }
        focusManager.startFocus(durationMinutes)
        val msg = if (durationMinutes != null) {
            val h = durationMinutes / 60
            val m = durationMinutes % 60
            val dur = when {
                h > 0 && m > 0 -> "${h}h ${m}m"
                h > 0          -> "${h} hour${if (h > 1) "s" else ""}"
                else           -> "${m} minute${if (m > 1) "s" else ""}"
            }
            "Focus mode on for $dur. Distracting apps are blocked."
        } else {
            "Focus mode on. Distracting apps are blocked."
        }
        return CommandResult.Success(msg)
    }

    fun executeStopFocus(): CommandResult {
        Log.d(TAG, "executeStopFocus")
        if (!focusManager.state.value.isActive) {
            return CommandResult.Failure(AppError.FocusNotActive)
        }
        focusManager.stopFocus()
        return CommandResult.Success("Focus mode off. Welcome back.")
    }

    fun executeFocusStatus(): CommandResult {
        val s = focusManager.state.value
        val msg = if (s.isActive) focusManager.getRemainingTimeDisplay()
                  else "Focus mode is off."
        return CommandResult.Success(msg)
    }

    // ── Notes ──────────────────────────────────────────────────────────────
    suspend fun executeSaveNote(content: String): CommandResult = withContext(Dispatchers.IO) {
        Log.d(TAG, "executeSaveNote: ${content.take(40)}")
        return@withContext try {
            noteRepository.saveNote(content)
            CommandResult.Success("Got it. I've noted that.")
        } catch (e: Exception) {
            Log.e(TAG, "Save note failed", e)
            CommandResult.Failure(AppError.DatabaseError)
        }
    }

    suspend fun executeReadNotes(): CommandResult = withContext(Dispatchers.IO) {
        Log.d(TAG, "executeReadNotes")
        return@withContext try {
            CommandResult.Success(noteRepository.getNotesAsText(5))
        } catch (e: Exception) {
            CommandResult.Failure(AppError.DatabaseError)
        }
    }

    suspend fun executeDeleteNote(id: Long): CommandResult = withContext(Dispatchers.IO) {
        noteRepository.deleteNote(id)
        CommandResult.Success("Note deleted.")
    }

    // ── Status ─────────────────────────────────────────────────────────────
    fun executeGetStatus(): CommandResult {
        val focus = if (focusManager.state.value.isActive) "Focus is on. " else ""
        return CommandResult.Success("${focus}Chief is running. What do you need?")
    }
}
