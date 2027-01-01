package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    /**
     * The screen is full and the transcript already holds rows. Shrinking must re-anchor on the
     * bottom rows, so the prompt marker survives and only the top rows move into the transcript.
     * If the re-anchor silently no-ops, JohNan's top-anchored resize keeps the top rows instead and
     * the marker is lost.
     */
    @Test
    fun shrinkKeepsTheScrollbackMarkerAboveTheAnchor() {
        val emu = overflowedEmulator()
        assertEquals("MARK $", rowText(emu, 5))
        assertEquals(7, emu.screen.activeTranscriptRows)

        emu.resize(COLUMNS, 4, 10, 20)

        assertEquals("the two dropped rows join the transcript", 9, emu.screen.activeTranscriptRows)
        assertEquals("history 10", rowText(emu, 0))
        assertEquals("the prompt marker stays visible", "MARK $", rowText(emu, 3))
        assertEquals("the cursor follows the re-anchored rows", 3, emu.cursorRow)
        assertEquals(6, emu.cursorCol)
    }

    /**
     * A short motd leaves blank rows below the prompt. The shrink must still re-anchor on the
     * content above the prompt: the blank-row probe used to cast a `TerminalRow` to a cell array,
     * throw, and fall back to the top-anchored resize, which hid the bar above the prompt once the
     * keyboard was tall enough.
     */
    @Test
    fun shrinkKeepsTheBarAboveThePromptWithTrailingBlankRows() {
        val emu = TerminalEmulator(FakeTerminalOutput(), COLUMNS, 10, 10, 20, 100, null)
        val content = (1..6).joinToString("\r\n") { "welcome $it" } + "\r\n[####----]\r\n~ $"
        val bytes = content.toByteArray()
        emu.append(bytes, bytes.size)
        assertEquals("the prompt sits above the trailing blank rows", 7, emu.cursorRow)

        emu.resize(COLUMNS, 4, 10, 20)

        assertEquals("welcome 5", rowText(emu, 0))
        assertEquals("welcome 6", rowText(emu, 1))
        assertEquals("the motd bar stays visible", "[####----]", rowText(emu, 2))
        assertEquals("the prompt stays visible", "~ $", rowText(emu, 3))
        assertEquals("the cursor follows the prompt", 3, emu.cursorRow)
    }

    /**
     * Non-blank rows below the cursor must not be dropped just because blank rows sit above them.
     * The old blank-row probe kept decrementing the shift past the bottom status row, so shrinking
     * kept the top rows and discarded the bottom row instead of moving content into the transcript.
     */
    @Test
    fun shrinkKeepsNonBlankRowsBelowTheCursor() {
        val emu = TerminalEmulator(FakeTerminalOutput(), COLUMNS, 10, 10, 20, 100, null)
        val content = "line 1\r\nline 2\r\n~ $" + "\r\n".repeat(5) + "STATUS BAR" + "\u001B[3;1H"
        val bytes = content.toByteArray()
        emu.append(bytes, bytes.size)

        emu.resize(COLUMNS, 5, 10, 20)

        assertEquals("the bottom status row stays visible", "STATUS BAR", rowText(emu, 4))
        val text = emu.screen.getTranscriptTextWithFullLinesJoined()
        assertTrue("the prompt moved into the transcript", text.contains("~ $"))
        assertTrue("the earlier lines stay in the transcript", text.contains("line 1"))
        assertTrue("the earlier lines stay in the transcript", text.contains("line 2"))
    }

    /** Growing back must reveal the transcript rows the shrink hid, marker included. */
    @Test
    fun growRevealsTheTranscriptRowsInOrder() {
        val emu = overflowedEmulator()
        emu.resize(COLUMNS, 4, 10, 20)

        emu.resize(COLUMNS, 6, 10, 20)

        assertEquals("the transcript gives the rows back", 7, emu.screen.activeTranscriptRows)
        assertEquals("history 8", rowText(emu, 0))
        assertEquals("MARK $", rowText(emu, 5))
        assertEquals("the cursor returns to the marker line", 5, emu.cursorRow)
    }

    /**
     * A transcript row created at an old column width must never be pulled into the live buffer.
     * The engine's reflow assumes every live row is exactly `cols` wide; a stale row made
     * `ScreenBuffer.resize` throw from `TerminalRow.get(oldCols)` on the next column change.
     */
    @Test
    fun staleWidthTranscriptRowIsNotReanchoredIntoTheLiveBuffer() {
        val emu = overflowedEmulator()
        emu.resize(COLUMNS, 3, 10, 20)

        val screen = emu.johNan.getScreenBuffer()
        val scrollbackField = screen.javaClass.getDeclaredField("scrollback").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val scrollback = scrollbackField.get(screen) as ArrayDeque<Any?>
        val rowClass = Class.forName("com.generalkaos666.terminal.core.TerminalRow")
        val stale = rowClass.getConstructor(Int::class.javaPrimitiveType).newInstance(10)
        scrollback.addLast(stale)

        emu.resize(COLUMNS, 6, 10, 20)
        emu.resize(COLUMNS + 1, 6, 10, 20)

        assertTrue(emu.screen.activeTranscriptRows >= 6)
    }

    private fun overflowedEmulator(): TerminalEmulator {
        val emu = TerminalEmulator(FakeTerminalOutput(), COLUMNS, 6, 10, 20, 100, null)
        val content = (1..12).joinToString("\r\n") { "history $it" } + "\r\nMARK $"
        val bytes = content.toByteArray()
        emu.append(bytes, bytes.size)
        return emu
    }

    private fun rowText(emu: TerminalEmulator, row: Int): String =
        String(emu.screen.snapshotRow(row).text).trim()

    private companion object {
        const val COLUMNS = 20
    }
}
