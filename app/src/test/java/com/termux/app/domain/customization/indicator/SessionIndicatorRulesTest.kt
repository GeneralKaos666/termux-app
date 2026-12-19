package com.termux.app.domain.customization.indicator

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionIndicatorRulesTest {

    private fun canPost(
        event: IndicatorEvent = IndicatorEvent.SWITCH,
        settings: IndicatorSettings = IndicatorSettings(),
        legacyDisabled: Boolean = false,
        hasSession: Boolean = true,
        activityVisible: Boolean = true,
        splashVisible: Boolean = false,
        firstRunOverlayVisible: Boolean = false,
    ): Boolean = SessionIndicatorRules.shouldPostIndicator(
        event = event,
        settings = settings,
        legacyDisabled = legacyDisabled,
        hasSession = hasSession,
        activityVisible = activityVisible,
        splashVisible = splashVisible,
        firstRunOverlayVisible = firstRunOverlayVisible,
    )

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

    @Test
    fun `visible enabled session events post`() {
        assertTrue(canPost())
    }

    @Test
    fun `legacy master off blocks posting`() {
        assertFalse(canPost(legacyDisabled = true))
    }

    @Test
    fun `hidden activity drops events`() {
        assertFalse(canPost(activityVisible = false))
    }

    @Test
    fun `splash visible drops events`() {
        assertFalse(canPost(splashVisible = true))
    }

    @Test
    fun `first-run overlay visible drops events`() {
        assertFalse(canPost(firstRunOverlayVisible = true))
    }

    @Test
    fun `missing session and disabled settings drop events`() {
        assertFalse(canPost(hasSession = false))
        assertFalse(canPost(settings = IndicatorSettings(enabled = false)))
    }
}
