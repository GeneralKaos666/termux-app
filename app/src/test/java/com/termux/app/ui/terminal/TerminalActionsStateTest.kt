package com.termux.app.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalActionsStateTest {

    @Test
    fun `show opens the menu with the new actions and dismiss closes it`() {
        val state = TerminalActionsState()
        val actions = listOf(
            TerminalAction("close", "Close") {},
            TerminalAction("kill", "Kill", enabled = false) {},
        )

        state.show(actions)
        assertTrue(state.expanded)
        assertEquals(actions, state.actions)

        state.dismiss()
        assertFalse(state.expanded)
    }
}
