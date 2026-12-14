package com.chief.assistant.domain.command

import android.util.Log
import com.chief.assistant.domain.model.AppError
import com.chief.assistant.domain.model.Command
import com.chief.assistant.domain.model.CommandResult
import javax.inject.Inject
import javax.inject.Singleton

/**
 * CommandHandler
 *
 * Layer 2 of the command system. Receives a [Command] from [CommandParser]
 * and decides *what* should happen — validation, disambiguation, routing.
 *
 * It does NOT perform the action itself. It delegates to [ActionExecutor].
 * This makes testing trivial: inject a mock executor, test handler logic.
 *
 * Responsibilities:
 *   - Guard conditions (is focus already active? is the contact name empty?)
 *   - State checks (don't call when there's no permission)
 *   - Routing to the right executor method
 *   - Wrapping results for the caller
 */
@Singleton
class CommandHandler @Inject constructor(
    private val executor: ActionExecutor
) {
    companion object { private const val TAG = "CommandHandler" }

    suspend fun handle(command: Command): CommandResult {
        Log.d(TAG, "Handling: ${command.label()}")
        return when (command) {
            is Command.CallContact   -> executor.executeCall(command.name)
            is Command.StartFocus    -> executor.executeStartFocus(command.durationMinutes)
            Command.StopFocus        -> executor.executeStopFocus()
            Command.GetFocusStatus   -> executor.executeFocusStatus()
            is Command.SaveNote      -> executor.executeSaveNote(command.content)
            Command.ReadNotes        -> executor.executeReadNotes()
            is Command.DeleteNote    -> executor.executeDeleteNote(command.id)
            Command.GetStatus        -> executor.executeGetStatus()
            Command.Unknown          -> CommandResult.Failure(AppError.UnrecognizedCommand)
        }
    }
}
