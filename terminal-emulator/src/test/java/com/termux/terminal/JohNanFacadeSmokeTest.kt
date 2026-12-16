package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

class JohNanFacadeSmokeTest {
    @Test
    fun constructAndAppend() {
        val session = FakeTerminalOutput()
        val emu = TerminalEmulator(session, 80, 24, 10, 20, 1000, null)
        emu.append("hello".toByteArray(), 5)
        assertEquals(0, emu.cursorRow)
        assertEquals(80, emu.mColumns)
        assertEquals(24, emu.mRows)
    }

    @Test
    fun resizeUpdatesDimensions() {
        val session = FakeTerminalOutput()
        val emu = TerminalEmulator(session, 80, 24, 10, 20, 1000, null)
        emu.resize(100, 30, 12, 24)
        assertEquals(100, emu.mColumns)
        assertEquals(30, emu.mRows)
    }

    @Test
    fun engineReceivesTheTerminalImageAllowance() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 80, 24, 10, 20, 1000, null)
        assertEquals(TerminalImageLimits.maxBytes.toInt(), emu.johNan.config.maxImageMemoryBytes)
    }
}
