package com.chief.assistant.domain

import com.chief.assistant.domain.command.CommandParser
import com.chief.assistant.domain.model.Command
import org.junit.Assert.*
import org.junit.Test

class CommandParserTest {

    // ── Call ──────────────────────────────────────────────────────────────
    @Test fun `call John`()          { assertEquals(Command.CallContact("John"), parse("Call John")) }
    @Test fun `phone Sarah`()        { assertEquals(Command.CallContact("Sarah"), parse("Phone Sarah")) }
    @Test fun `ring John Smith`()    { assertEquals(Command.CallContact("John Smith"), parse("Ring John Smith")) }
    @Test fun `give John a call`()   { assertTrue(parse("Give John a call") is Command.CallContact) }
    @Test fun `make a call to Mom`() { assertEquals(Command.CallContact("Mom"), parse("Make a call to Mom")) }
    @Test fun `dial 999`()           { assertEquals(Command.CallContact("999"), parse("Dial 999")) }

    // ── Focus: timed ──────────────────────────────────────────────────────
    @Test fun `focus for 1 hour`()     { assertEquals(Command.StartFocus(60),  parse("Focus for 1 hour")) }
    @Test fun `focus for 2 hours`()    { assertEquals(Command.StartFocus(120), parse("Focus for 2 hours")) }
    @Test fun `focus for 30 minutes`() { assertEquals(Command.StartFocus(30),  parse("Focus for 30 minutes")) }
    @Test fun `focus for 45 mins`()    { assertEquals(Command.StartFocus(45),  parse("Focus for 45 mins")) }
    @Test fun `concentrate for 1 hr`() { assertEquals(Command.StartFocus(60),  parse("Concentrate for 1 hr")) }

    // ── Focus: generic start ──────────────────────────────────────────────
    @Test fun `start focus mode`()  { assertEquals(Command.StartFocus(null), parse("Start focus mode")) }
    @Test fun `enable focus`()      { assertEquals(Command.StartFocus(null), parse("Enable focus")) }
    @Test fun `turn on focus mode`(){ assertEquals(Command.StartFocus(null), parse("Turn on focus mode")) }
    @Test fun `just focus`()        { assertEquals(Command.StartFocus(null), parse("focus")) }
    @Test fun `i need to focus`()   { assertEquals(Command.StartFocus(null), parse("I need to focus")) }

    // ── Focus: stop ───────────────────────────────────────────────────────
    @Test fun `stop focus mode`()   { assertEquals(Command.StopFocus, parse("Stop focus mode")) }
    @Test fun `turn off focus`()    { assertEquals(Command.StopFocus, parse("Turn off focus")) }
    @Test fun `disable focus mode`(){ assertEquals(Command.StopFocus, parse("Disable focus mode")) }
    @Test fun `exit focus`()        { assertEquals(Command.StopFocus, parse("Exit focus")) }
    @Test fun `end focus mode`()    { assertEquals(Command.StopFocus, parse("End focus mode")) }

    // ── Focus: status ─────────────────────────────────────────────────────
    @Test fun `how long left`()  { assertEquals(Command.GetFocusStatus, parse("How long left")) }
    @Test fun `time remaining`() { assertEquals(Command.GetFocusStatus, parse("Time remaining")) }
    @Test fun `focus status`()   { assertEquals(Command.GetFocusStatus, parse("Focus status")) }
    @Test fun `am i in focus`()  { assertEquals(Command.GetFocusStatus, parse("Am I in focus")) }

    // ── Notes: save ───────────────────────────────────────────────────────
    @Test fun `remember to buy milk`() { assertEquals(Command.SaveNote("to buy milk"), parse("Remember to buy milk")) }
    @Test fun `note down dentist`()    { assertEquals(Command.SaveNote("dentist appointment"), parse("Note down dentist appointment")) }
    @Test fun `don't forget pay rent`(){ assertTrue(parse("Don't forget pay rent") is Command.SaveNote) }
    @Test fun `write down meeting`()   { assertTrue(parse("Write down meeting at 3pm") is Command.SaveNote) }
    @Test fun `add a note`()           { assertTrue(parse("Add a note that I have a meeting") is Command.SaveNote) }

    // ── Notes: read ───────────────────────────────────────────────────────
    @Test fun `what did i say`() { assertEquals(Command.ReadNotes, parse("What did I say")) }
    @Test fun `show my notes`()  { assertEquals(Command.ReadNotes, parse("Show my notes")) }
    @Test fun `read notes`()     { assertEquals(Command.ReadNotes, parse("Read notes")) }
    @Test fun `list my notes`()  { assertEquals(Command.ReadNotes, parse("List my notes")) }
    @Test fun `recall notes`()   { assertEquals(Command.ReadNotes, parse("Recall my notes")) }

    // ── Status ────────────────────────────────────────────────────────────
    @Test fun `status`()      { assertEquals(Command.GetStatus, parse("Status")) }
    @Test fun `how are you`() { assertEquals(Command.GetStatus, parse("How are you")) }

    // ── Unknown ───────────────────────────────────────────────────────────
    @Test fun `empty`()      { assertEquals(Command.Unknown, parse("")) }
    @Test fun `blank`()      { assertEquals(Command.Unknown, parse("   ")) }
    @Test fun `gibberish`()  { assertEquals(Command.Unknown, parse("xyzzy qwerty")) }
    @Test fun `weather`()    { assertEquals(Command.Unknown, parse("What's the weather")) }
    @Test fun `play music`() { assertEquals(Command.Unknown, parse("Play some music")) }

    // ── Priority: stop wins over start ────────────────────────────────────
    @Test fun `stop focus does not match start`() {
        val r = parse("Stop focus mode")
        assertTrue(r is Command.StopFocus)
        assertFalse(r is Command.StartFocus)
    }

    // ── Case insensitivity ────────────────────────────────────────────────
    @Test fun `CALL JOHN uppercase`()        { assertTrue(parse("CALL JOHN") is Command.CallContact) }
    @Test fun `Focus For 1 Hour mixed`()     { assertEquals(Command.StartFocus(60), parse("Focus For 1 Hour")) }
    @Test fun `STOP FOCUS uppercase`()       { assertEquals(Command.StopFocus, parse("STOP FOCUS MODE")) }

    private fun parse(text: String) = CommandParser.parse(text)
}
