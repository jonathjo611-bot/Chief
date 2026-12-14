package com.chief.assistant.domain.command

import com.chief.assistant.domain.model.Command

/**
 * CommandParser
 *
 * Layer 1 of the command system. Converts raw transcribed speech into
 * a structured [Command] sealed class. Pure function — no side effects,
 * no Android dependencies, fully unit-testable.
 *
 * Design: regex patterns ranked by specificity. More specific patterns
 * are tried first to prevent partial matches from swallowing intent.
 *
 * Usage:
 *   val command = CommandParser.parse("Call John for 5 minutes")
 *   // → Command.CallContact("John")
 */
object CommandParser {

    // ── Focus: timed (must come before generic start) ──────────────────────
    private val FOCUS_TIMED = Regex(
        """(?:focus|concentrate)(?:\s+mode)?\s+for\s+(\d+)\s+(hour|hr|hrs|minute|min|mins)s?""",
        RegexOption.IGNORE_CASE
    )
    // ── Focus: generic start ───────────────────────────────────────────────
    private val FOCUS_START = Regex(
        """(?:start|enable|begin|turn on|activate|i need to focus)\s+(?:focus(?:\s+mode)?|concentration)""",
        RegexOption.IGNORE_CASE
    )
    private val FOCUS_KEYWORD = Regex("""^focus(?:\s+mode)?$""", RegexOption.IGNORE_CASE)

    // ── Focus: stop ────────────────────────────────────────────────────────
    private val FOCUS_STOP = Regex(
        """(?:stop|end|disable|turn off|exit|cancel|quit)\s+(?:focus(?:\s+mode)?|concentration)""",
        RegexOption.IGNORE_CASE
    )
    // ── Focus: status ──────────────────────────────────────────────────────
    private val FOCUS_STATUS = Regex(
        """(?:how\s+long|time\s+(?:left|remaining)|focus\s+status|am\s+i\s+in\s+focus)""",
        RegexOption.IGNORE_CASE
    )

    // ── Call ───────────────────────────────────────────────────────────────
    private val CALL_PATTERNS = listOf(
        Regex("""(?:call|phone|ring|dial|get)\s+(.+)""", RegexOption.IGNORE_CASE),
        Regex("""(?:give|get)\s+(.+?)\s+(?:a\s+call|a\s+ring|on\s+the\s+phone)""", RegexOption.IGNORE_CASE),
        Regex("""(?:make\s+a\s+call\s+to)\s+(.+)""", RegexOption.IGNORE_CASE),
    )

    // ── Notes ──────────────────────────────────────────────────────────────
    private val NOTE_SAVE = listOf(
        Regex("""(?:remember|note(?:\s+down)?|save|write\s+down|don'?t\s+forget)\s+(?:that\s+|this\s+|to\s+)?(.+)""", RegexOption.IGNORE_CASE),
        Regex("""(?:add\s+(?:a\s+)?note|make\s+(?:a\s+)?note)\s+(?:that\s+)?(.+)""", RegexOption.IGNORE_CASE),
    )
    private val NOTE_READ = Regex(
        """(?:(?:what|show|read|list|tell me)\s+(?:did i|my|me my)\s+(?:say|notes?|remember(?:ed)?|note(?:d)?)|recall|what'?s\s+on\s+my\s+(?:list|notes?))""",
        RegexOption.IGNORE_CASE
    )

    // ── Status ─────────────────────────────────────────────────────────────
    private val STATUS = Regex("""(?:status|how are you|chief status|what'?s\s+up)""", RegexOption.IGNORE_CASE)

    fun parse(rawText: String): Command {
        val text = rawText.trim()
        if (text.isEmpty()) return Command.Unknown

        // Priority order: most specific → least specific

        // 1. Timed focus (before generic focus)
        FOCUS_TIMED.find(text)?.let { m ->
            val amount = m.groupValues[1].toIntOrNull() ?: 1
            val unit   = m.groupValues[2].lowercase()
            val mins   = if (unit.startsWith("h")) amount * 60 else amount
            return Command.StartFocus(mins)
        }

        // 2. Focus stop (before focus start — "stop focus" must not match "start focus")
        if (FOCUS_STOP.containsMatchIn(text)) return Command.StopFocus

        // 3. Focus status
        if (FOCUS_STATUS.containsMatchIn(text)) return Command.GetFocusStatus

        // 4. Focus start
        if (FOCUS_START.containsMatchIn(text) || FOCUS_KEYWORD.matches(text)) {
            return Command.StartFocus(null)
        }

        // 5. Call
        for (pattern in CALL_PATTERNS) {
            pattern.find(text)?.let { m ->
                val name = m.groupValues[1].trim()
                    .removePrefix("to ").removePrefix("up ").trim()
                if (name.isNotEmpty()) return Command.CallContact(name)
            }
        }

        // 6. Note save
        for (pattern in NOTE_SAVE) {
            pattern.find(text)?.let { m ->
                val content = m.groupValues[1].trim()
                if (content.isNotEmpty()) return Command.SaveNote(content)
            }
        }

        // 7. Note read
        if (NOTE_READ.containsMatchIn(text)) return Command.ReadNotes

        // 8. Status
        if (STATUS.containsMatchIn(text)) return Command.GetStatus

        return Command.Unknown
    }
}
