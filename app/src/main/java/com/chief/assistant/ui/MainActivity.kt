package com.chief.assistant.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.chief.assistant.data.preferences.ChiefPreferences
import com.chief.assistant.onboarding.OnboardingScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: ChiefViewModel by viewModels()

    @Inject
    lateinit var prefs: ChiefPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val uiState      by viewModel.uiState.collectAsState()
            val focusState   by viewModel.focusState.collectAsState()
            val notes        by viewModel.notes.collectAsState()
            val blockedApps  by viewModel.blockedApps.collectAsState()
            val onboardingDone by prefs.onboardingDone.collectAsState(initial = false)

            if (!onboardingDone) {
                OnboardingScreen(
                    onComplete = {
                        viewModel.startService()
                    }
                )
            } else {
                ChiefApp(
                    uiState      = uiState,
                    focusState   = focusState,
                    notes        = notes,
                    blockedApps  = blockedApps,
                    onStopFocus  = viewModel::stopFocusMode,
                    onDeleteNote = viewModel::deleteNote,
                    onAddBlockedApp    = viewModel::addBlockedApp,
                    onRemoveBlockedApp = viewModel::removeBlockedApp,
                    onDismissError     = viewModel::dismissError,
                    debugViewModel     = viewModel.debugViewModel
                )
            }
        }

        // Start service if onboarding already done
        viewModel.startService()
    }
}
