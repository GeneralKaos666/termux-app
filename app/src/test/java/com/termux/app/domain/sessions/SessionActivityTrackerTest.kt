package com.termux.app.domain.sessions

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionActivityTrackerTest {

    @Test
    fun `output marks a session active only inside the window`() {
        var now = 1_000L
        val tracker = SessionActivityTracker(windowMillis = 2_000L, clock = { now })

        assertTrue(tracker.recordOutput(3))
        assertTrue(tracker.isActive(3))
        now = 3_000L
        assertTrue(tracker.isActive(3))
        now = 3_001L
        assertFalse(tracker.isActive(3))
    }

    @Test
    fun `repeated output inside the window is not a new activation`() {
        var now = 1_000L
        val tracker = SessionActivityTracker(windowMillis = 2_000L, clock = { now })

        assertTrue(tracker.recordOutput(3))
        now = 2_500L
        assertFalse(tracker.recordOutput(3))
        now = 4_500L
        assertTrue(tracker.isActive(3))
    }

    @Test
    fun `activation is tracked independently per session`() {
        var now = 1_000L
        val tracker = SessionActivityTracker(windowMillis = 2_000L, clock = { now })

        tracker.recordOutput(3)
        now = 2_000L
        tracker.recordOutput(9)
        now = 3_001L

        assertFalse(tracker.isActive(3))
        assertTrue(tracker.isActive(9))
    }

    @Test
    fun `removing a session forgets its activity`() {
        val tracker = SessionActivityTracker(windowMillis = 2_000L, clock = { 1_000L })

        tracker.recordOutput(3)
        tracker.remove(3)

        assertFalse(tracker.isActive(3))
    }
}
