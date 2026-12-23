package com.termux.app.data.backup

import com.termux.app.domain.backup.BackupCommand
import com.termux.app.domain.backup.BackupProgress
import com.termux.shared.shell.command.ExecutionCommand
import com.termux.terminal.TerminalSession
import kotlinx.coroutines.flow.StateFlow

/** Port the backup screen uses to run the CLI in a hidden session. */
interface BackupSessionRunner {

    /** Latest parsed progress; updated by [refresh] and by the runner's own poll loop. */
    val state: StateFlow<BackupProgress>

    /** Re-reads the events file and publishes it. */
    fun refresh(): BackupProgress

    /** Re-reads the events file for a screen that just opened and resumes polling a live run. */
    fun attach(): BackupProgress

    /**
     * Starts [command] unless a live run holds the lock.
     *
     * @param releaseSession called when the session is abandoned before it can report that it
     *   finished, so the owner can drop the count it took when creating the session
     * @param startSession creates the hidden session; returns the terminal session or null on failure
     */
    fun start(
        command: BackupCommand,
        releaseSession: (TerminalSession) -> Unit = {},
        startSession: (ExecutionCommand, BackupSessionClient) -> TerminalSession?,
    ): StartResult

    /** Stops the running command and releases the lock. */
    fun cancel()

    /**
     * Whether this runner owns the session of the current run. A false value means the run was
     * attached from the events file: cancelling it would delete another process's lock without
     * stopping that process, so the screen must not offer cancel.
     */
    fun ownsRun(): Boolean = true

    /** Whether [cancel] can stop the current run, including one attached from another screen. */
    fun canCancel(): Boolean = ownsRun()

    /** Suspends until the started session ends and returns its transcript, or null. */
    suspend fun awaitResult(timeoutMs: Long = AWAIT_TIMEOUT_MS): String?

    /** Clears a lock left behind by a killed run. */
    fun sweepStaleLock()

    /** Writes one confirmation JSON line for a restore gate. */
    fun sendConfirmation(token: String): Boolean

    /** Last hidden session exit status, or null while it has not finished. */
    fun exitStatus(): Int?

    /** Runs the Python/rich install command in a hidden session under the same lock. */
    fun startDependencyInstall(
        releaseSession: (TerminalSession) -> Unit = {},
        startSession: (ExecutionCommand, BackupSessionClient) -> TerminalSession?,
    ): StartResult

    companion object {
        /** How long a result may take before it is treated as missing. */
        const val AWAIT_TIMEOUT_MS: Long = 3_600_000L
    }
}
