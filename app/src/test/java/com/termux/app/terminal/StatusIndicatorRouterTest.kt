package com.termux.app.terminal

import com.termux.app.domain.customization.statusindicator.StatusIndicatorEvent
import com.termux.terminal.TerminalSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Client-side event routing shared by the terminal session activity client. */
class StatusIndicatorRouterTest {

    private val emitted = mutableListOf<Pair<StatusIndicatorEvent, TerminalSession?>>()
    private val router = StatusIndicatorRouter { event, session -> emitted += event to session }

    private fun session(): TerminalSession =
        TerminalSession("/system/bin/sh", "/", null, null, null, null)

    @Test
    fun `switch emits SWITCH for the current session`() {
        val current = session()

        router.onSwitch(current)

        assertEquals(listOf(StatusIndicatorEvent.SWITCH to current), emitted)
    }

    @Test
    fun `title change emits only for a non-current session`() {
        val current = session()
        val background = session()

        router.onTitleChanged(current, current)
        assertTrue(emitted.isEmpty())

        router.onTitleChanged(background, current)
        assertEquals(listOf(StatusIndicatorEvent.TITLE_CHANGED to background), emitted)
    }

    @Test
    fun `background natural exit emits EXITED`() {
        val background = session()

        val explicitlyClosed = router.onSessionFinished(background, index = 1, isCurrent = false)

        assertFalse(explicitlyClosed)
        assertEquals(listOf(StatusIndicatorEvent.EXITED to background), emitted)
    }

    @Test
    fun `explicit close emits CLOSED and suppresses the later EXITED`() {
        val closing = session()

        router.onClosed(closing, willExitLater = true)
        assertEquals(listOf(StatusIndicatorEvent.CLOSED to closing), emitted)

        val explicitlyClosed = router.onSessionFinished(closing, index = 0, isCurrent = false)

        assertTrue(explicitlyClosed)
        assertEquals(listOf(StatusIndicatorEvent.CLOSED to closing), emitted)
    }

    @Test
    fun `initial session creation is suppressed while a later creation emits CREATED`() {
        val first = session()
        val second = session()

        router.onCreated(hadSessionsBefore = false, newSession = first)
        assertTrue(emitted.isEmpty())

        router.onCreated(hadSessionsBefore = true, newSession = second)
        assertEquals(listOf(StatusIndicatorEvent.CREATED to second), emitted)
    }

    @Test
    fun `bell emits BELL for the current session`() {
        val current = session()

        router.onBell(current)
        assertEquals(listOf(StatusIndicatorEvent.BELL to current), emitted)

        emitted.clear()
        router.onBell(null)
        assertEquals(listOf(StatusIndicatorEvent.BELL to null), emitted)
    }
}
