package com.termux.app.ui.firstrun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for the first-run onboarding state defaults and assignment. */
class FirstRunStateTest {

    @Test
    fun `defaults are hidden and not installing`() {
        val state = FirstRunState()
        assertFalse(state.visible)
        assertFalse(state.installing)
        assertFalse(state.failed)
        assertNull(state.stage)
        assertNull(state.failureReason)
    }

    @Test
    fun `visible and installing flags propagate on assignment`() {
        val state = FirstRunState()
        state.visible = true
        state.installing = true
        assertEquals(true, state.visible)
        assertEquals(true, state.installing)
        state.visible = false
        assertFalse(state.visible)
    }

    @Test
    fun `installing without a stage shows preparing`() {
        val state = FirstRunState()
        state.beginInstall()
        assertTrue(state.installing)
        // No stage yet means the download has not been announced: the overlay shows "preparing".
        assertNull(state.stage)
    }

    @Test
    fun `stage updates are observable`() {
        val state = FirstRunState()
        state.stage = BootstrapStage.EXTRACTING
        assertEquals(BootstrapStage.EXTRACTING, state.stage)
        state.stage = BootstrapStage.FINISHING
        assertEquals(BootstrapStage.FINISHING, state.stage)
    }

    @Test
    fun `beginning an install clears a stale stage`() {
        val state = FirstRunState()
        state.stage = BootstrapStage.EXTRACTING
        state.beginInstall()
        assertNull(state.stage)
    }

    @Test
    fun `failure clears stage and installing and records the error`() {
        val state = FirstRunState()
        state.beginInstall()
        state.stage = BootstrapStage.DOWNLOADING
        state.installFailed()
        assertFalse(state.installing)
        assertNull(state.stage)
        assertTrue(state.failed)
    }

    @Test
    fun `a failure keeps the installer reason`() {
        val state = FirstRunState()
        state.beginInstall()
        state.installFailed("Not enough free space")

        assertTrue(state.failed)
        assertEquals("Not enough free space", state.failureReason)
    }

    @Test
    fun `a blank failure reason is not shown`() {
        val state = FirstRunState()
        state.installFailed("   ")
        assertTrue(state.failed)
        assertNull(state.failureReason)
    }

    @Test
    fun `retrying clears a previous failure and its reason`() {
        val state = FirstRunState()
        state.installFailed("Disk full")
        state.beginInstall()
        assertFalse(state.failed)
        assertNull(state.failureReason)
        assertTrue(state.installing)
    }

    @Test
    fun `cancelling clears progress and failure but keeps the overlay visible`() {
        val state = FirstRunState()
        state.visible = true
        state.beginInstall()
        state.stage = BootstrapStage.DOWNLOADING
        state.failed = true
        state.failureReason = "stale"

        state.installCancelled()

        assertTrue(state.visible)
        assertFalse(state.installing)
        assertFalse(state.failed)
        assertNull(state.stage)
        assertNull(state.failureReason)
    }

    @Test
    fun `finishing an install clears progress and failure state`() {
        val state = FirstRunState()
        state.visible = true
        state.beginInstall()
        state.stage = BootstrapStage.FINISHING

        state.finishInstall()

        assertFalse(state.visible)
        assertFalse(state.installing)
        assertFalse(state.failed)
        assertNull(state.stage)
        assertNull(state.failureReason)
    }
}
