package com.termux.app.ui.firstrun

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The stages the bootstrap install reports while it runs. The order is the order the installer
 * enters them; the overlay only names the current one.
 */
enum class BootstrapStage {
    DOWNLOADING,
    EXTRACTING,
    FINISHING,
}

/**
 * Compose-observable first-run onboarding state, mutated from the Java
 * [TermuxActivity] like the other shell states. The property setters are
 * intentionally public so Java can assign them directly.
 *
 * The overlay is shown by Compose whenever [visible] is true. A first run shows it while the shell
 * is empty; the missing-bootstrap banner shows it again while a session already exists so the
 * install can be retried without restarting the app.
 */
class FirstRunState {
    var visible: Boolean by mutableStateOf(false)

    /** True while the bootstrap install is running; the overlay switches to a progress state. */
    var installing: Boolean by mutableStateOf(false)

    /** Current install stage; null while the installer has not reported one yet. */
    var stage: BootstrapStage? by mutableStateOf(null)

    /**
     * True after an install attempt failed without producing a usable prefix. The overlay shows
     * the failure and offers a retry instead of silently returning to the Install button.
     */
    var failed: Boolean by mutableStateOf(false)

    /** Concise installer failure detail, when the installer supplied one. */
    var failureReason: String? by mutableStateOf(null)

    /** Starts a fresh install: a stage or error left over from a previous attempt must not show. */
    fun beginInstall() {
        installing = true
        failed = false
        stage = null
        failureReason = null
    }

    /** The install finished successfully; clear the progress state so a later run starts clean. */
    fun finishInstall() {
        visible = false
        installing = false
        failed = false
        stage = null
        failureReason = null
    }

    /** The install failed; the overlay returns to its install button and explains why. */
    fun installFailed(reason: String? = null) {
        installing = false
        failed = true
        stage = null
        failureReason = reason?.takeIf { it.isNotBlank() }
    }

    /** The user cancelled the install; return to the install button without showing a failure. */
    fun installCancelled() {
        installing = false
        failed = false
        stage = null
        failureReason = null
    }
}
