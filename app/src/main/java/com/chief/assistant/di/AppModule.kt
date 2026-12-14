package com.chief.assistant.di

import android.content.Context
import com.chief.assistant.audio.AudioFeedback
import com.chief.assistant.audio.SpeechRecognitionEngine
import com.chief.assistant.audio.WakeWordDetector
import com.chief.assistant.data.contacts.ContactRepository
import com.chief.assistant.data.notes.NoteRepository
import com.chief.assistant.data.preferences.ChiefPreferences
import com.chief.assistant.debug.DebugViewModel
import com.chief.assistant.domain.command.ActionExecutor
import com.chief.assistant.domain.command.CommandHandler
import com.chief.assistant.focus.FocusManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton
    fun providePreferences(@ApplicationContext ctx: Context): ChiefPreferences =
        ChiefPreferences(ctx)

    @Provides @Singleton
    fun provideContactRepository(@ApplicationContext ctx: Context): ContactRepository =
        ContactRepository(ctx)

    @Provides @Singleton
    fun provideNoteRepository(@ApplicationContext ctx: Context): NoteRepository =
        NoteRepository(ctx)

    @Provides @Singleton
    fun provideFocusManager(
        @ApplicationContext ctx: Context,
        prefs: ChiefPreferences
    ): FocusManager = FocusManager(ctx, prefs)

    @Provides @Singleton
    fun provideAudioFeedback(@ApplicationContext ctx: Context): AudioFeedback =
        AudioFeedback(ctx)

    @Provides @Singleton
    fun provideSpeechEngine(@ApplicationContext ctx: Context): SpeechRecognitionEngine =
        SpeechRecognitionEngine(ctx)

    @Provides @Singleton
    fun provideActionExecutor(
        @ApplicationContext ctx: Context,
        contacts: ContactRepository,
        notes: NoteRepository,
        focus: FocusManager
    ): ActionExecutor = ActionExecutor(ctx, contacts, notes, focus)

    @Provides @Singleton
    fun provideCommandHandler(executor: ActionExecutor): CommandHandler =
        CommandHandler(executor)

    // WakeWordDetector: callbacks are overridden by ChiefVoiceService after injection
    @Provides @Singleton
    fun provideWakeWordDetector(@ApplicationContext ctx: Context): WakeWordDetector =
        WakeWordDetector(
            context            = ctx,
            onWakeWordDetected = { /* ChiefVoiceService sets this at runtime */ },
            onError            = { msg -> android.util.Log.e("WakeWord", msg) }
        )
}
