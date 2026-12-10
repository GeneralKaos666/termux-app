package com.termux.app.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The close-confirmation and drag-move decisions the activity asks about. */
class SessionActionsTest {

    @Test
    fun closingARunningSessionNeedsConfirmation() {
        assertTrue(SessionActions.needsCloseConfirmation(true))
    }

    @Test
    fun closingAFinishedSessionDoesNot() {
        assertFalse(SessionActions.needsCloseConfirmation(false))
    }

    @Test
    fun droppingASessionOnItselfIsNotAMove() {
        assertNull(SessionActions.moveTarget(2, 2))
    }

    @Test
    fun anUnknownSessionIsNotAMove() {
        assertNull(SessionActions.moveTarget(-1, 0))
    }

    @Test
    fun aRealMoveReturnsTheTargetIndex() {
        assertEquals(0, SessionActions.moveTarget(3, 0))
    }
}
