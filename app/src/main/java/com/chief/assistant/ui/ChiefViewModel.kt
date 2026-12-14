package com.chief.assistant.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chief.assistant.data.notes.NoteEntity
import com.chief.assistant.data.notes.NoteRepository
import com.chief.assistant.data.preferences.ChiefPreferences
import com.chief.assistant.debug.DebugViewModel
import com.chief.assistant.domain.model.AppError
import com.chief.assistant.focus.FocusManager
import com.chief.assistant.focus.FocusState
import com.chief.assistant.service.ChiefVoiceService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AssistantState { IDLE, WAKE, LISTENING, PROCESSING, RESPONDING, CONFIRM }

data class UiState(
    val assistantState: AssistantState = AssistantState.IDLE,
    val statusMessage: String = "Say \"Hey Chief\" to start",
    val lastError: AppError? = null,
    val showErrorBanner: Boolean = false
)

@HiltViewModel
class ChiefViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val focusManager: FocusManager,
    private val noteRepository: NoteRepository,
    val prefs: ChiefPreferences,
    val debugViewModel: DebugViewModel
) : ViewModel() {

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    val focusState: StateFlow<FocusState> = focusManager.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FocusState())

    val notes: StateFlow<List<NoteEntity>> = noteRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val blockedApps: StateFlow<Set<String>> = prefs.blockedApps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000),
            ChiefPreferences.DEFAULT_BLOCKED_APPS)

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            val svcState = intent.getStringExtra(ChiefVoiceService.EXTRA_STATE) ?: return
            val (newState, msg) = when (svcState) {
                ChiefVoiceService.STATE_IDLE    -> AssistantState.IDLE     to "Say \"Hey Chief\" to start"
                ChiefVoiceService.STATE_WAKE    -> AssistantState.WAKE     to "Chief activated"
                ChiefVoiceService.STATE_LISTEN  -> AssistantState.LISTENING to "Listening…"
                ChiefVoiceService.STATE_PROCESS -> AssistantState.PROCESSING to "Processing…"
                ChiefVoiceService.STATE_RESPOND -> AssistantState.RESPONDING to "Responding…"
                ChiefVoiceService.STATE_CONFIRM -> AssistantState.CONFIRM  to "Waiting for your reply…"
                else -> return
            }
            _uiState.update { it.copy(assistantState = newState, statusMessage = msg) }
            debugViewModel.updateState(svcState)
        }
    }

    private val errorReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            val errorCode = intent.getStringExtra("error_code") ?: return
            val error = AppError.UnrecognizedCommand // map error codes in prod
            _uiState.update { it.copy(lastError = error, showErrorBanner = true) }
            debugViewModel.incrementError()
            debugViewModel.log("ERROR", errorCode)
            Log.e("ChiefViewModel", "Received error: $errorCode")
        }
    }

    init {
        context.registerReceiver(
            stateReceiver, IntentFilter(ChiefVoiceService.ACTION_STATE),
            Context.RECEIVER_NOT_EXPORTED
        )
        context.registerReceiver(
            errorReceiver, IntentFilter(ChiefVoiceService.ACTION_ERROR),
            Context.RECEIVER_NOT_EXPORTED
        )
    }

    fun startService() {
        context.startForegroundService(Intent(context, ChiefVoiceService::class.java))
    }

    fun dismissError() = _uiState.update { it.copy(showErrorBanner = false, lastError = null) }

    fun stopFocusMode() = focusManager.stopFocus()

    fun deleteNote(note: NoteEntity) = viewModelScope.launch { noteRepository.deleteNote(note.id) }

    fun addBlockedApp(pkg: String) = viewModelScope.launch { prefs.addBlockedApp(pkg) }
    fun removeBlockedApp(pkg: String) = viewModelScope.launch { prefs.removeBlockedApp(pkg) }

    override fun onCleared() {
        super.onCleared()
        try { context.unregisterReceiver(stateReceiver) } catch (_: Exception) {}
        try { context.unregisterReceiver(errorReceiver) } catch (_: Exception) {}
    }
}
