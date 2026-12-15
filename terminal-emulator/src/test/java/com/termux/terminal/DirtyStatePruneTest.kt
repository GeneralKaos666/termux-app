package com.termux.terminal

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A drawn frame keeps the fingerprints of the rows it asked about and drops the rest, so a long
 * scrollback does not make every later frame re-hash the whole transcript.
 */
class DirtyStatePruneTest {

    private fun emulator() = TerminalEmulator(FakeTerminalOutput(), 10, 4, 10, 20, 100, null)

    @Test
    fun aRowOutsideTheDrawnFrameIsDirtyNextTimeItAppears() {
        val emu = emulator()
        emu.screen.isRowDirty(0)
        emu.screen.isRowDirty(1)
        emu.screen.clearDirtyState()

        // The next frame only draws row 0; row 1 was not compared and must repaint when it returns.
        emu.screen.isRowDirty(0)
        emu.screen.clearDirtyState()

        assertTrue(emu.screen.isRowDirty(1))
    }

    @Test
    fun aRowInTheDrawnFrameStaysClean() {
        val emu = emulator()
        emu.screen.isRowDirty(0)
        emu.screen.clearDirtyState()

        emu.screen.isRowDirty(0)
        emu.screen.clearDirtyState()

        assertFalse(emu.screen.isRowDirty(0))
    }
}
