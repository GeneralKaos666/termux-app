package com.termux.app.terminal

import com.termux.app.TermuxService
import com.termux.shared.shell.command.ExecutionCommand
import com.termux.shared.termux.shell.TermuxShellManager
import com.termux.shared.termux.shell.command.runner.terminal.TermuxSession
import com.termux.terminal.TerminalSession
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.lang.reflect.Field

/**
 * Verifies that sessions that finish while no activity is bound are still completed through the
 * service client, so the service removes them and updates its notification.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxTerminalSessionServiceClientTest {

    private lateinit var service: TermuxService
    private val sessions get() = TermuxShellManager.getShellManager().mTermuxSessions

    @Before
    fun setUp() {
        service = Robolectric.buildService(TermuxService::class.java).create().get()
        sessions.clear()
    }

    @After
    fun tearDown() {
        sessions.clear()
    }

    private fun finishedTermuxSession(): Pair<TermuxSession, TerminalSession> {
        val terminalSession = TerminalSession("/system/bin/sh", "/", null, null, null, null)
        val constructor = TermuxSession::class.java.getDeclaredConstructor(
            TerminalSession::class.java,
            ExecutionCommand::class.java,
            TermuxSession.TermuxSessionClient::class.java,
            Boolean::class.javaPrimitiveType,
        ).apply { isAccessible = true }
        val termuxSession = constructor.newInstance(
            terminalSession,
            ExecutionCommand(),
            service,
            false,
        ) as TermuxSession
        setInt(terminalSession, "mShellPid", -1)
        setInt(terminalSession, "mShellExitStatus", 0)
        return termuxSession to terminalSession
    }

    private fun setInt(target: Any, fieldName: String, value: Int) {
        val field: Field = target.javaClass.getDeclaredField(fieldName)
        field.isAccessible = true
        field.setInt(target, value)
    }

    @Test
    fun `service client finishes and removes a session after activity unbind`() {
        val (termuxSession, terminalSession) = finishedTermuxSession()
        sessions.add(termuxSession)

        TermuxTerminalSessionServiceClient(service).onSessionFinished(terminalSession)

        assertFalse("finished session must be removed from service list", sessions.contains(termuxSession))
    }
}
