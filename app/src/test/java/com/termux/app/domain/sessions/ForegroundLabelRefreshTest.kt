package com.termux.app.domain.sessions

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The tab subtitle must follow the command running in the shell, not the first one it saw. */
class ForegroundLabelRefreshTest {

    @Test
    fun aPidWithoutALabelIsRead() {
        assertTrue(shouldReadForegroundLabel(null, 42, null, 0L))
    }

    @Test
    fun anotherPidIsRead() {
        assertTrue(shouldReadForegroundLabel(41 to "vim", 42, 0L, 0L))
    }

    @Test
    fun aFreshLabelIsReused() {
        assertFalse(shouldReadForegroundLabel(42 to "vim", 42, 1000L, 2000L, refreshMillis = 2000L))
    }

    @Test
    fun aStaleLabelIsReadAgainEvenThoughThePidIsUnchanged() {
        assertTrue(shouldReadForegroundLabel(42 to "vim", 42, 1000L, 3000L, refreshMillis = 2000L))
    }

    @Test
    fun aMissingReadTimeForcesARead() {
        assertTrue(shouldReadForegroundLabel(42 to "vim", 42, null, 5000L))
    }

    @Test
    fun aDeadSessionIsNeverRead() {
        assertFalse(shouldReadForegroundLabel(null, 0, null, 5000L))
    }
}
