package com.termux.app.domain.customization.indicator

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionIndicatorRulesTest {

    @Test
    fun `initial session does not emit created`() {
        assertFalse(SessionIndicatorRules.shouldEmitCreated(hadSessionsBefore = false))
    }

    @Test
    fun `later session emits created`() {
        assertTrue(SessionIndicatorRules.shouldEmitCreated(hadSessionsBefore = true))
    }

    @Test
    fun `current session finish does not emit exited`() {
        assertFalse(SessionIndicatorRules.shouldEmitExited(isCurrent = true, explicitlyClosed = false))
    }

    @Test
    fun `background natural exit emits exited`() {
        assertTrue(SessionIndicatorRules.shouldEmitExited(isCurrent = false, explicitlyClosed = false))
    }

    @Test
    fun `explicit close suppresses exited`() {
        assertFalse(SessionIndicatorRules.shouldEmitExited(isCurrent = false, explicitlyClosed = true))
    }
}
