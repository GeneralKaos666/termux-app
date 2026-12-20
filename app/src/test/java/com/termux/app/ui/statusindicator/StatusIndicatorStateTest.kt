package com.termux.app.ui.statusindicator

import com.termux.app.domain.customization.statusindicator.StatusIndicatorEvent
import com.termux.app.domain.customization.statusindicator.StatusIndicatorPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatusIndicatorStateTest {

    private fun payload(name: String, event: StatusIndicatorEvent = StatusIndicatorEvent.SWITCH) = StatusIndicatorPayload(
        index = 1,
        id = 1,
        count = 1,
        name = name,
        title = null,
        cwd = null,
        event = event,
        timestampMs = 0L,
    )

    @Test
    fun `show replaces payload and bumps sequence`() {
        val state = StatusIndicatorState()
        assertNull(state.payload)
        assertEquals(0, state.sequence)

        val first = payload("first")
        state.show(first)
        assertEquals(1, state.sequence)
        assertEquals(first, state.payload)

        val second = payload("second", StatusIndicatorEvent.CLOSED)
        state.show(second)
        assertEquals(2, state.sequence)
        assertEquals(second, state.payload)
    }

    @Test
    fun `clear removes payload without resetting sequence`() {
        val state = StatusIndicatorState()
        state.show(payload("first"))
        state.show(payload("second"))

        state.clear()

        assertNull(state.payload)
        assertEquals(2, state.sequence)
    }
}
