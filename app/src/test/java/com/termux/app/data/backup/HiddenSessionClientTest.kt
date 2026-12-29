package com.termux.app.data.backup

import com.termux.shared.termux.terminal.TermuxTerminalSessionClientBase
import com.termux.terminal.TerminalSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HiddenSessionClientTest {

    private class RecordingClient : TermuxTerminalSessionClientBase() {
        var shellPid = 0
        var finished = 0
        var cursorStyle: Int? = 7
        var cursorState: Boolean? = null
        var pasted = false

        override fun setTerminalShellPid(session: TerminalSession, pid: Int) {
            shellPid = pid
        }

        override fun onSessionFinished(finishedSession: TerminalSession) {
            finished += 1
        }

        override fun onTerminalCursorStateChange(state: Boolean) {
            cursorState = state
        }

        override fun getTerminalCursorStyle(): Int? = cursorStyle

        override fun onPasteTextFromClipboard(session: TerminalSession?) {
            pasted = true
        }
    }

    @Test
    fun `default and finish callbacks reach the delegate`() {
        val delegate = RecordingClient()
        var finishedCalls = 0
        val client = HiddenSessionClient(delegate) { finishedCalls += 1 }
        val session = TerminalSession("/bin/sh", "/", emptyArray(), emptyArray(), 100, client)

        client.setTerminalShellPid(session, 4242)
        assertEquals(4242, delegate.shellPid)
        assertFalse(client.reportedFinished)

        client.onTerminalCursorStateChange(true)
        assertEquals(true, delegate.cursorState)
        assertEquals(7, client.terminalCursorStyle)
        client.onPasteTextFromClipboard(session)
        assertTrue(delegate.pasted)

        client.onSessionFinished(session)
        assertEquals(1, delegate.finished)
        assertEquals(1, finishedCalls)
        assertTrue(client.reportedFinished)

        client.onSessionFinished(session)
        assertEquals(2, delegate.finished)
        assertEquals(1, finishedCalls)
    }
}
