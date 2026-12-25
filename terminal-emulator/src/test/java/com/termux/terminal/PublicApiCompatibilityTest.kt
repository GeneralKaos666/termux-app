package com.termux.terminal

import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Compatibility surface for callers compiled against the legacy Java TerminalEmulator. */
class PublicApiCompatibilityTest {

    private fun newEmulator(output: FakeTerminalOutput = FakeTerminalOutput()) =
        TerminalEmulator(output, 20, 4, 10, 20, 100, null)

    @Test
    fun legacyPublicFieldsAndMethodsRemainReflectivelyVisible() {
        val type = TerminalEmulator::class.java
        assertTrue(Modifier.isPublic(type.getField("mRows").modifiers))
        assertTrue(Modifier.isPublic(type.getField("mColumns").modifiers))
        assertTrue(Modifier.isPublic(type.getField("TERMINAL_CURSOR_STYLES_LIST").modifiers))
        type.getMethod("getMRows")
        type.getMethod("getMColumns")
        type.getMethod("processCodePoint", Int::class.javaPrimitiveType)
        type.getMethod("doDecSetOrReset", Boolean::class.javaPrimitiveType, Int::class.javaPrimitiveType)
        type.getMethod("clearDcsTypeVariables")
        type.getMethod("clearApcTypeVariables")
        type.getMethod("clearOscTypeVariables")
        type.getMethod("toString")
    }

    @Test
    fun cursorStyleListStaysAvailableAsAField() {
        assertEquals(listOf(0, 1, 2, 3, 4, 5), TerminalEmulator.TERMINAL_CURSOR_STYLES_LIST.toList())
    }

    @Test
    fun processCodePointWritesThroughAppend() {
        val emulator = newEmulator()
        emulator.processCodePoint('x'.code)
        assertTrue(String(emulator.screen.snapshotRow(0).text).contains('x'))
    }

    @Test
    fun doDecSetOrResetAndClearMethodsAreSafe() {
        val output = FakeTerminalOutput()
        val emulator = newEmulator(output)

        emulator.doDecSetOrReset(true, 2004)
        assertTrue(emulator.johNan.screenState.value.bracketedPasteModeEnabled)
        emulator.paste("hi")
        assertEquals("\u001B[200~hi\u001B[201~", output.written.toString())
        output.written.setLength(0)

        emulator.doDecSetOrReset(false, 2004)
        assertFalse(emulator.johNan.screenState.value.bracketedPasteModeEnabled)
        emulator.paste("hi")
        assertEquals("hi", output.written.toString())
        emulator.clearDcsTypeVariables()
        emulator.clearApcTypeVariables()
        emulator.clearOscTypeVariables()
        assertTrue(emulator.toString().contains("TerminalEmulator"))
    }

    @Test
    fun legacyDimensionFieldsAndGettersFollowResizeAndReset() {
        val emulator = newEmulator()
        assertEquals(20, emulator.mColumns)
        assertEquals(4, emulator.mRows)
        assertEquals(20, emulator.getMColumns())
        assertEquals(4, emulator.getMRows())

        emulator.resize(12, 3, 10, 20)
        assertEquals(12, emulator.mColumns)
        assertEquals(3, emulator.mRows)
        assertEquals(12, emulator.getMColumns())
        assertEquals(3, emulator.getMRows())

        emulator.reset()
        assertEquals(12, emulator.mColumns)
        assertEquals(3, emulator.mRows)
        assertEquals(12, emulator.getMColumns())
        assertEquals(3, emulator.getMRows())
    }
}
