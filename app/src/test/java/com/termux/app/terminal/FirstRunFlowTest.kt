package com.termux.app.terminal

import com.termux.app.ui.firstrun.BootstrapStage
import com.termux.app.ui.firstrun.FirstRunState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/**
 * The first-run overlay transitions: the install starts when requested, the installer's stages
 * land in the Compose state, and a failure returns the overlay to its retry state.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@ConscryptMode(ConscryptMode.Mode.OFF)
class FirstRunFlowTest {

    private var installs = 0
    private var cancels = 0
    private var cancelResult = true
    private var reportStage: ((BootstrapStage) -> Unit)? = null
    private var reportFailed: ((String?) -> Unit)? = null
    private var reportCancelled: (() -> Unit)? = null

    private fun flow(state: FirstRunState): FirstRunFlow = FirstRunFlow(
        state,
        { stage, _, failed, cancelled ->
            installs++
            reportStage = stage
            reportFailed = failed
            reportCancelled = cancelled
        },
        cancelBootstrap = {
            cancels++
            cancelResult
        },
    )

    @Test
    fun beginInstallMakesTheOverlayVisibleAndInstalling() {
        val state = FirstRunState()
        val flow = flow(state)

        flow.show()
        assertTrue(state.visible)

        flow.beginInstall()
        assertEquals(1, installs)
        assertTrue(state.installing)
        assertFalse(state.failed)
        assertNull(state.stage)
    }

    @Test
    fun stagesAreForwarded() {
        val state = FirstRunState()
        val flow = flow(state)
        flow.beginInstall()

        reportStage!!.invoke(BootstrapStage.DOWNLOADING)
        assertEquals(BootstrapStage.DOWNLOADING, state.stage)

        reportStage!!.invoke(BootstrapStage.EXTRACTING)
        assertEquals(BootstrapStage.EXTRACTING, state.stage)
    }

    @Test
    fun failureEndsTheInstall() {
        val state = FirstRunState()
        val flow = flow(state)
        flow.show()
        flow.beginInstall()

        reportFailed!!.invoke(null)

        assertFalse(state.installing)
        assertTrue(state.failed)
        assertNull(state.stage)
        assertTrue("a failed install must leave the overlay visible for retry", state.visible)
    }

    @Test
    fun failureKeepsTheInstallerReason() {
        val state = FirstRunState()
        val flow = flow(state)
        flow.beginInstall()

        reportFailed!!.invoke("Could not reach the package server")

        assertEquals("Could not reach the package server", state.failureReason)
    }

    @Test
    fun beginInstallIsIgnoredWhileAnInstallIsRunning() {
        val state = FirstRunState()
        val flow = flow(state)

        flow.beginInstall()
        flow.beginInstall()

        assertEquals("a second tap must not start a second install", 1, installs)
        assertTrue(state.installing)
    }

    @Test
    fun cancelInstallRequestsBootstrapCancellation() {
        val state = FirstRunState()
        val flow = flow(state)
        flow.show()
        flow.beginInstall()

        flow.cancelInstall()

        assertEquals(1, cancels)
        assertTrue("progress stays until the installer acknowledges cancellation", state.installing)

        reportCancelled!!.invoke()

        assertTrue("the overlay must stay visible for a retry", state.visible)
        assertFalse(state.installing)
        assertFalse(state.failed)
        assertNull(state.stage)
    }

    @Test
    fun cancelInstallClearsStateWhenNothingIsRunning() {
        cancelResult = false
        val state = FirstRunState()
        val flow = flow(state)
        flow.show()
        flow.beginInstall()

        flow.cancelInstall()

        assertEquals(1, cancels)
        assertFalse("an unacknowledged cancel must not leave the overlay stuck", state.installing)
        assertTrue(state.visible)
    }

    @Test
    fun successHidesOverlayBeforeAddingTheFirstSession() {
        val state = FirstRunState()
        var visibleWhenInstalled: Boolean? = null
        var installed = 0
        val flow = FirstRunFlow(
            state,
            { _, _, _, _ -> },
            onInstalled = {
                installed++
                visibleWhenInstalled = state.visible
            },
        )

        flow.show()
        flow.beginInstall()
        flow.done()

        assertEquals(1, installed)
        assertFalse("successful install must clear the first-run overlay flag", state.visible)
        assertFalse("successful install must clear the progress flag", state.installing)
        assertFalse("successful install must clear a stale failure flag", state.failed)
        assertNull("successful install must clear the last stage", state.stage)
        assertFalse("the session must be added only after the overlay flag clears", visibleWhenInstalled!!)
    }
}
