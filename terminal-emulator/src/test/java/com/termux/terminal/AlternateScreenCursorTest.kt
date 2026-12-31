package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression tests for the primary cursor across `?1049h` / `?1049l`. */
class AlternateScreenCursorTest {

    private fun TerminalEmulator.feed(text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        append(bytes, bytes.size)
    }

    private fun TerminalEmulator.row(row: Int): String {
        val snapshot = screen.snapshotRow(row)
        return String(snapshot.text, 0, snapshot.spaceUsed)
    }

    @Test
    fun altScreenSaveRestoreDoesNotClobberPrimaryExitCursor() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 40, 10, 10, 20, 100, null)
        emu.feed("line0\r\nline1\r\nline2\r\nline3")

        // Same sequence shape libopentui emits: DECSC before ?1049h, DECSC inside the alt screen,
        // then DECRC there, and finally ?1049l. The inner save must not replace the primary exit.
        emu.feed("\u001B[s\u001B[?1049h\u001B[s\u001B[2H\u001B[u")
        assertTrue(emu.isAlternateBufferActive)
        emu.feed("ALT SCREEN")
        emu.feed("\u001B[?1049l")

        assertFalse(emu.isAlternateBufferActive)
        assertEquals(3, emu.cursorRow)
        assertEquals(5, emu.cursorCol)

        emu.feed(" prompt$ ")
        assertTrue(emu.row(0).contains("line0"))
        assertTrue("output after exit must follow the old prompt", emu.row(3).contains("line3 prompt$"))
    }

    @Test
    fun primarySavedCursorSurvivesAltScreenCycle() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 40, 10, 10, 20, 100, null)
        emu.feed("\u001B[2;3H\u001B[s\u001B[5;6H")

        emu.feed("\u001B[?1049h\u001B[s\u001B[2;2H")
        emu.feed("\u001B[?1049l")
        assertEquals(4, emu.cursorRow)
        assertEquals(5, emu.cursorCol)

        // DECRC on the primary screen still returns to the primary save from before the alt cycle.
        emu.feed("\u001B[u")
        assertEquals(1, emu.cursorRow)
        assertEquals(2, emu.cursorCol)
    }

    @Test
    fun altScreenCursorSaveRestoreStillWorksInsideAltBuffer() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 40, 10, 10, 20, 100, null)
        emu.feed("primary")
        emu.feed("\u001B[?1049h\u001B[s\u001B[4;7H\u001B[u")
        assertEquals(0, emu.cursorRow)
        assertEquals(0, emu.cursorCol)
        emu.feed("\u001B[?1049l")
        assertEquals(0, emu.cursorRow)
        assertEquals(7, emu.cursorCol)
    }
}
