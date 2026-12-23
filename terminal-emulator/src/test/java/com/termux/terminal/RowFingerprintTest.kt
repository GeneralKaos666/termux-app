package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A row is dirty when the glyph drawn in a cell changes, even when the cell's base char stays the
 * same. The fingerprint therefore hashes the whole cluster, not just `char`.
 */
class RowFingerprintTest {

    private fun TerminalEmulator.feed(text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        append(bytes, bytes.size)
    }

    private fun emulator(columns: Int = 10) =
        TerminalEmulator(FakeTerminalOutput(), columns, 4, 10, 20, 100, null)

    /**
     * Draws row 0 once and keeps its fingerprint, the way the view does after its first frame:
     * [TerminalBuffer.clearDirtyState] keeps fingerprints only for the rows the frame read.
     */
    private fun TerminalEmulator.drawRowZero() {
        assertTrue(screen.isRowDirty(0))
        screen.clearDirtyState()
    }

    @Test
    fun aDrawAndClearCycleHashesEachDrawnRowOnce() {
        val emu = emulator()
        emu.feed("😀\r\na")
        val before = emu.screen.rowFingerprintComputations

        emu.screen.isRowDirty(0)
        emu.screen.isRowDirty(1)
        emu.screen.clearDirtyState()

        assertEquals(2, emu.screen.rowFingerprintComputations - before)
        assertFalse("a row drawn unchanged stays clean", emu.screen.isRowDirty(0))
        assertFalse("a row drawn unchanged stays clean", emu.screen.isRowDirty(1))
    }

    @Test
    fun twoDifferentEmojiInTheSameCellAreDirty() {
        val emu = emulator()
        emu.feed("😀")
        emu.drawRowZero()
        emu.feed("\r😁")
        assertTrue("a different emoji in the same cell must dirty row 0", emu.screen.isRowDirty(0))
    }

    @Test
    fun anUnchangedRowStaysClean() {
        val emu = emulator()
        emu.feed("😀")
        emu.drawRowZero()
        emu.feed("\r😀")
        assertFalse("re-drawing the same cluster must keep row 0 clean", emu.screen.isRowDirty(0))
    }

    @Test
    fun combiningMarkChangeIsDirty() {
        val emu = emulator()
        emu.feed("e")
        emu.drawRowZero()
        emu.feed("\re\u0301")
        assertTrue("an added combining mark must dirty row 0", emu.screen.isRowDirty(0))
    }
}
