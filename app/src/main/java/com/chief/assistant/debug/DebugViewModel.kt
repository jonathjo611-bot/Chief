package com.chief.assistant.debug

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chief.assistant.data.notes.NoteRepository
import com.chief.assistant.data.preferences.ChiefPreferences
import com.chief.assistant.focus.FocusManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DebugEntry(
    val timestampMs: Long = System.currentTimeMillis(),
    val tag: String,
    val message: String
)

data class DebugState(
    val currentState: String  = "idle",
    val lastCommand: String   = "—",
    val lastResult: String    = "—",
    val noteCount: Int        = 0,
    val focusActive: Boolean  = false,
    val wakeCount: Int        = 0,
    val errorCount: Int       = 0,
    val log: List<DebugEntry> = emptyList()
)

@HiltViewModel
class DebugViewModel @Inject constructor(
    private val focusManager: FocusManager,
    private val noteRepository: NoteRepository,
    private val prefs: ChiefPreferences
) : ViewModel() {

    private val _state = MutableStateFlow(DebugState())
    val state: StateFlow<DebugState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            focusManager.state.collect { fs ->
                _state.update { it.copy(focusActive = fs.isActive) }
            }
        }
        viewModelScope.launch {
            noteRepository.observeAll().collect { notes ->
                _state.update { it.copy(noteCount = notes.size) }
            }
        }
    }

    fun log(tag: String, message: String) = _state.update { s ->
        val entry = DebugEntry(tag = tag, message = message)
        s.copy(log = (listOf(entry) + s.log).take(50))
    }

    fun updateState(state: String)      = _state.update { it.copy(currentState = state) }
    fun updateLastCommand(cmd: String)  = _state.update { it.copy(lastCommand = cmd) }
    fun updateLastResult(r: String)     = _state.update { it.copy(lastResult = r) }
    fun incrementWake()                 = _state.update { it.copy(wakeCount = it.wakeCount + 1) }
    fun incrementError()                = _state.update { it.copy(errorCount = it.errorCount + 1) }
    fun clearLog()                      = _state.update { it.copy(log = emptyList()) }
}
