package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

/** Resize must publish a fresh snapshot even while DECSET 2026 synchronized output is active. */
class ResizeSynchronizedOutputTest {
    private fun feed(emu: TerminalEmulator, text: String) {
        val bytes = text.toByteArray()
        emu.append(bytes, bytes.size)
    }

    @Test
    fun `resize during synchronized output publishes the new grid dimensions`() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 1000, null)
        feed(emu, "\u001B[?2026h")
        feed(emu, "one line")

        emu.resize(10, 3, 10, 20)

        assertEquals(10, emu.johNan.screenState.value.cols)
        assertEquals(3, emu.johNan.screenState.value.rows.size)
        assertEquals(10, emu.screen.snapshotRow(0).styles.size)
    }
}
