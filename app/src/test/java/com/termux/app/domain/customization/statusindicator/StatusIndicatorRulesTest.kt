package com.termux.app.domain.customization.statusindicator

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusIndicatorRulesTest {

    private fun canPost(
        event: StatusIndicatorEvent = StatusIndicatorEvent.SWITCH,
        settings: StatusIndicatorSettings = StatusIndicatorSettings(),
        legacyDisabled: Boolean = false,
        hasSession: Boolean = true,
        activityVisible: Boolean = true,
        splashVisible: Boolean = false,
        firstRunOverlayVisible: Boolean = false,
    ): Boolean = StatusIndicatorRules.shouldPostStatusIndicator(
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
        assertFalse(StatusIndicatorRules.shouldEmitCreated(hadSessionsBefore = false))
    }

    @Test
    fun `later session emits created`() {
        assertTrue(StatusIndicatorRules.shouldEmitCreated(hadSessionsBefore = true))
    }

    @Test
    fun `current session finish does not emit exited`() {
        assertFalse(StatusIndicatorRules.shouldEmitExited(isCurrent = true, explicitlyClosed = false))
    }

    @Test
    fun `background natural exit emits exited`() {
        assertTrue(StatusIndicatorRules.shouldEmitExited(isCurrent = false, explicitlyClosed = false))
    }

    @Test
    fun `explicit close suppresses exited`() {
        assertFalse(StatusIndicatorRules.shouldEmitExited(isCurrent = false, explicitlyClosed = true))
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
        assertFalse(canPost(settings = StatusIndicatorSettings(enabled = false)))
    }
}
