package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Output already read from the pty before a keyboard resize must be applied to the emulator at
 * the old geometry. Applying it after growing the grid lets a short-screen TUI's absolute
 * cursor moves land on earlier lines and overwrite them.
 */
class TerminalSessionResizeDrainTest {

    private class NoopClient : TerminalSessionClient {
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

    private fun rowText(emu: TerminalEmulator, row: Int): String =
        String(emu.screen.snapshotRow(row).text).trim()

    @Test
    fun pendingOutputIsAppliedBeforeGrowingTheGrid() {
        val session = TerminalSession("/bin/sh", "/", emptyArray(), emptyArray(), 100, NoopClient())
        val emulator = TerminalEmulator(session, 10, 3, 10, 20, 100, null)
        session.mEmulator = emulator
        val initial = "AAA\r\nBBB\r\nCCC".toByteArray()
        emulator.append(initial, initial.size)

        // Old-height output: two line feeds scroll AAA/BBB into the transcript, then a CUP to
        // old row 2 draws on the now-blank line. If this runs after growing to 6 rows instead,
        // the line feeds do not scroll and CUP 2 overwrites BBB.
        val queued = "\n\n\u001b[2;1HBOX".toByteArray()
        session.mProcessToTerminalIOQueue.write(queued, 0, queued.size)
        session.updateSize(10, 6, 10, 20)

        assertEquals("AAA", rowText(emulator, 0))
        assertEquals("BBB", rowText(emulator, 1))
        assertEquals("CCC", rowText(emulator, 2))
        assertEquals("BOX", rowText(emulator, 3))
    }
}
