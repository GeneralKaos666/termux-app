package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pins the facade's cursor visibility propagation: a hide/show change reaches the session client
 * exactly once, and a reset reports the restored visible state without repeating unchanged state.
 */
class CursorVisibilityTest {

    private class RecordingClient : TerminalSessionClient {
        val cursorStates = mutableListOf<Boolean>()
        override fun onTerminalCursorStateChange(state: Boolean) {
            cursorStates.add(state)
        }

        override fun onTextChanged(changedSession: TerminalSession) {}
        override fun onTitleChanged(changedSession: TerminalSession) {}
        override fun onSessionFinished(finishedSession: TerminalSession) {}
        override fun onCopyTextToClipboard(session: TerminalSession, text: String) {}
        override fun onBell(session: TerminalSession) {}
        override fun onColorsChanged(session: TerminalSession) {}
        override fun logError(tag: String, message: String) {}
        override fun logWarn(tag: String, message: String) {}
        override fun logInfo(tag: String, message: String) {}
        override fun logDebug(tag: String, message: String) {}
        override fun logVerbose(tag: String, message: String) {}
        override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {}
        override fun logStackTrace(tag: String, e: Exception) {}
    }

    private fun TerminalEmulator.feed(text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        append(bytes, bytes.size)
    }

    private fun emulator(client: RecordingClient) =
        TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, 100, client)

    @Test
    fun visibilityChangesAreReportedOncePerChange() {
        val client = RecordingClient()
        val emu = emulator(client)

        emu.feed("\u001B[?25l")
        assertEquals(listOf(false), client.cursorStates)

        emu.feed("\u001B[?25l")
        assertEquals("hiding twice must not repeat the callback", listOf(false), client.cursorStates)

        emu.feed("\u001B[?25h")
        assertEquals(listOf(false, true), client.cursorStates)

        emu.feed("\u001B[?25h")
        assertEquals("showing twice must not repeat the callback", listOf(false, true), client.cursorStates)
    }

    @Test
    fun resetRestoresVisibleStateAndReportsItOnce() {
        val client = RecordingClient()
        val emu = emulator(client)
        emu.feed("\u001B[?25l")

        emu.reset()
        assertEquals(listOf(false, true), client.cursorStates)

        emu.reset()
        assertEquals("resetting an already visible cursor must not repeat the callback", listOf(false, true), client.cursorStates)
    }
}
