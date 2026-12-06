package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

/** Row-only resize must keep the cursor on its prompt line and never duplicate content. */
class ResizeAnchoringTest {
    private fun countPrompts(rows: Int, shortRows: Int) {
        val emu = TerminalEmulator(FakeTerminalOutput(), 80, rows, 10, 20, 100, null)
        val content = (1..15).joinToString("\r\n") { "welcome $it" } + "\r\n~ $"
        val bytes = content.toByteArray()
        emu.append(bytes, bytes.size)

        // IME animation resizes one row at a time in both directions.
        for (r in rows - 1 downTo shortRows) emu.resize(80, r, 10, 20)
        for (r in shortRows + 1..rows) emu.resize(80, r, 10, 20)

        val text = emu.screen.getTranscriptTextWithFullLinesJoined()
        assertEquals("rows=$rows short=$shortRows", 1, Regex("~ \\$").findAll(text).count())
        assertEquals("cursor stays on the prompt line (rows=$rows short=$shortRows)", minOf(15, rows - 1), emu.cursorRow)
        assertEquals("cursor stays after the prompt", 3, emu.cursorCol)
    }

    @Test
    fun shrinkAndGrowKeepsOnePrompt() {
        countPrompts(10, 5)
        countPrompts(24, 8)
        countPrompts(24, 10)
        countPrompts(30, 12)
    }
}
