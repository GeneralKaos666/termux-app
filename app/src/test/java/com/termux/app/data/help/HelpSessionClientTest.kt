package com.termux.app.data.help

import com.termux.terminal.TerminalSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class HelpSessionClientTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `records shell pid and completes once the session finishes`() {
        val client = HelpSessionClient()
        val session = TerminalSession(
            "/bin/sh",
            temp.root.path,
            emptyArray(),
            emptyArray(),
            100,
            client,
        )

        client.setTerminalShellPid(session, 4242)
        assertEquals(4242, client.shellPid)
        assertFalse(client.finished.isCompleted)

        client.onSessionFinished(session)
        assertTrue(client.finished.isCompleted)
        assertEquals(session.exitStatus, client.exitStatus)

        // A duplicate callback must not throw or change the completed signal.
        client.onSessionFinished(session)
        assertTrue(client.finished.isCompleted)
    }
}
