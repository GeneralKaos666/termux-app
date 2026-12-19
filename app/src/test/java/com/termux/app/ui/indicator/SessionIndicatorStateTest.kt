package com.termux.app.ui.indicator

import com.termux.app.domain.customization.indicator.IndicatorEvent
import com.termux.app.domain.customization.indicator.IndicatorPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionIndicatorStateTest {

    private fun payload(name: String, event: IndicatorEvent = IndicatorEvent.SWITCH) = IndicatorPayload(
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
        val state = SessionIndicatorState()
        assertNull(state.payload)
        assertEquals(0, state.sequence)

        val first = payload("first")
        state.show(first)
        assertEquals(1, state.sequence)
        assertEquals(first, state.payload)

        val second = payload("second", IndicatorEvent.CLOSED)
        state.show(second)
        assertEquals(2, state.sequence)
        assertEquals(second, state.payload)
    }

    @Test
    fun `clear removes payload without resetting sequence`() {
        val state = SessionIndicatorState()
        state.show(payload("first"))
        state.show(payload("second"))

        state.clear()

        assertNull(state.payload)
        assertEquals(2, state.sequence)
    }
}
