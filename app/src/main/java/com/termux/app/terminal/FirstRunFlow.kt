package com.termux.app.terminal

import com.termux.app.ui.firstrun.BootstrapStage
import com.termux.app.ui.firstrun.FirstRunState

/**
 * Drives the first-run onboarding overlay: whether it is visible and the bootstrap install
 * progress it reports.
 *
 * The activity keeps everything that needs a `Context` or the session list — it decides when a
 * first run is due, calls `TermuxInstaller` and adds the first session through [onInstalled]. This
 * class only owns the transitions of [FirstRunState].
 */
class FirstRunFlow(
    private val state: FirstRunState,
    private val install: (
        onStage: (BootstrapStage) -> Unit,
        onDone: () -> Unit,
        onFailed: (String?) -> Unit,
        onCancelled: () -> Unit,
    ) -> Unit,
    private val onInstalled: () -> Unit = {},
    private val cancelBootstrap: () -> Boolean = { false },
) {

    /** Shows the overlay because a first run still needs the bootstrap prefix. */
    fun show() {
        state.visible = true
    }

    /** Hides the overlay and keeps it hidden, e.g. when the user skips the install. */
    fun hide() {
        state.visible = false
    }

    /** Starts the install once; a stage or error left over from a previous attempt is cleared. */
    fun beginInstall() {
        if (state.installing) return
        state.beginInstall()
        install(::stage, ::done, ::fail, ::cancelled)
    }

    /** Requests cancellation; the installer acknowledges through [cancelled] after cleanup. */
    fun cancelInstall() {
        if (!state.installing) return
        if (!cancelBootstrap()) cancelled()
    }

    /** The installer entered [stage]. */
    fun stage(stage: BootstrapStage) {
        state.stage = stage
    }

    /** The install finished; hides the overlay and [onInstalled] adds the first session. */
    fun done() {
        state.finishInstall()
        onInstalled()
    }

    /** The install failed; the overlay returns to its install button and explains why. */
    fun fail(reason: String? = null) {
        state.installFailed(reason)
    }

    /** The installer stopped after cancellation and removed the partial install. */
    fun cancelled() {
        state.installCancelled()
    }
}
