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
    private var reportStage: ((BootstrapStage) -> Unit)? = null
    private var reportFailed: (() -> Unit)? = null

    private fun flow(state: FirstRunState): FirstRunFlow = FirstRunFlow(
        state,
        { stage, _, failed ->
            installs++
            reportStage = stage
            reportFailed = failed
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
        flow.beginInstall()

        reportFailed!!.invoke()

        assertFalse(state.installing)
        assertTrue(state.failed)
        assertNull(state.stage)
    }
}
