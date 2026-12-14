package com.chief.assistant.domain

import com.chief.assistant.domain.model.Command
import org.junit.Assert.*
import org.junit.Test

/** Tests Command.label() for all variants — used in logging and debug screen */
class CommandModelTest {

    @Test fun `CallContact label contains name`() {
        assertTrue(Command.CallContact("John").label().contains("John"))
    }

    @Test fun `StartFocus with duration label shows minutes`() {
        assertTrue(Command.StartFocus(60).label().contains("60"))
    }

    @Test fun `StartFocus indefinite label shows infinity symbol`() {
        assertTrue(Command.StartFocus(null).label().contains("∞"))
    }

    @Test fun `StopFocus label is non-blank`() {
        assertTrue(Command.StopFocus.label().isNotBlank())
    }

    @Test fun `SaveNote label truncates long content`() {
        val longNote = "a".repeat(200)
        val label = Command.SaveNote(longNote).label()
        assertTrue("Label should be reasonable length", label.length < 80)
    }

    @Test fun `ReadNotes label is non-blank`() {
        assertTrue(Command.ReadNotes.label().isNotBlank())
    }

    @Test fun `GetFocusStatus label is non-blank`() {
        assertTrue(Command.GetFocusStatus.label().isNotBlank())
    }

    @Test fun `GetStatus label is non-blank`() {
        assertTrue(Command.GetStatus.label().isNotBlank())
    }

    @Test fun `Unknown label is non-blank`() {
        assertTrue(Command.Unknown.label().isNotBlank())
    }

    @Test fun `all commands produce non-blank labels`() {
        val all = listOf(
            Command.CallContact("Test"),
            Command.StartFocus(30),
            Command.StartFocus(null),
            Command.StopFocus,
            Command.GetFocusStatus,
            Command.SaveNote("test note"),
            Command.ReadNotes,
            Command.DeleteNote(1L),
            Command.GetStatus,
            Command.Unknown
        )
        all.forEach { cmd ->
            assertTrue("Blank label for $cmd", cmd.label().isNotBlank())
        }
    }
}
