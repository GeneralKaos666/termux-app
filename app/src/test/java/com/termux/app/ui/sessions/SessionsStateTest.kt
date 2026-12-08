package com.termux.app.ui.sessions

import com.termux.app.domain.sessions.SessionItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionsStateTest {

    private fun item(id: Int, unseen: Boolean = false) =
        SessionItem(id, "s$id", true, 0, false, unseenOutput = unseen)

    @Test
    fun `every session is listed as built`() {
        val state = SessionsState()
        state.sessions = listOf(SessionItem(1, "a", true, 0, true))
        assertEquals(listOf(1), state.sessions.map { it.id })
    }

    @Test
    fun `selecting a session clears its unseen flag`() {
        val state = SessionsState()
        state.sessions = listOf(item(3, unseen = true))
        state.markSelected(3)
        assertFalse(state.sessions.single().unseenOutput)
    }

    @Test
    fun `marking unseen sets the flag on its item only`() {
        val state = SessionsState()
        state.sessions = listOf(item(7), item(8))
        state.markUnseen(7)
        state.markUnseen(7)
        assertTrue(state.sessions.first { it.id == 7 }.unseenOutput)
        assertFalse(state.sessions.first { it.id == 8 }.unseenOutput)
    }

    @Test
    fun `selecting an unrelated id keeps the mark`() {
        val state = SessionsState()
        state.sessions = listOf(item(3, unseen = true), item(4))
        state.markSelected(4)
        assertTrue(state.sessions.first { it.id == 3 }.unseenOutput)
        assertFalse(state.sessions.first { it.id == 4 }.unseenOutput)
    }

    @Test
    fun `marking an absent session changes nothing`() {
        val state = SessionsState()
        state.sessions = listOf(item(1))
        state.markUnseen(2)
        assertEquals(listOf(item(1)), state.sessions)
    }
}
