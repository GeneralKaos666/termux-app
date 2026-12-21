package com.termux.app.ui.backup

import com.termux.app.data.backup.BackupProvisioner
import com.termux.app.data.backup.BackupSessionClient
import com.termux.app.data.backup.BackupSessionRunner
import com.termux.app.data.backup.BackupSnapshotReader
import com.termux.app.data.backup.ProvisionResult
import com.termux.app.data.backup.StartResult
import com.termux.app.data.backup.TransferResult
import com.termux.app.data.backup.TransferState
import com.termux.app.domain.backup.BackupCommand
import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupJson
import com.termux.app.domain.backup.BackupProgress
import com.termux.app.domain.backup.BackupRunState
import com.termux.app.domain.backup.formatBytes
import com.termux.shared.shell.command.ExecutionCommand
import com.termux.terminal.TerminalSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * State owner for the backup screen: provisions the script, loads `status` and the backup list,
 * runs commands, and turns their transcripts into [RunResult]s.
 *
 * @param async runs a suspending block off the main thread; tests pass a synchronous executor
 */
class BackupViewModel(
    private val provisioner: BackupProvisioner,
    /** Reads the status and the list straight from disk; a shell session cannot be required for them. */
    private val snapshot: BackupSnapshotReader,
    private val runner: BackupSessionRunner,
    private val startSession: (ExecutionCommand, BackupSessionClient) -> TerminalSession?,
    private val async: (suspend () -> Unit) -> Unit,
    private val strings: BackupStrings,
    /** Releases the count a hidden session took, for one the runner had to abandon. */
    private val releaseSession: (TerminalSession) -> Unit = {},
) {

    private val mutableState = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = mutableState.asStateFlow()

    /**
     * Commands whose `start`/`awaitResult` follow-up work has not returned yet. Counted because the
     * poller publishes a terminal snapshot before the run's own reloads finish, so `busy` may only
     * be cleared once nothing is running.
     */
    private val inFlightCommands = AtomicInteger(0)

    /** Synchronous gate: two taps must not dispatch two commands before `busy` is published. */
    private val commandInFlight = AtomicBoolean(false)

    /** Provisions the script, then loads the status and the backup list. */
    fun open() {
        if (!commandInFlight.compareAndSet(false, true)) return
        mutableState.update { it.copy(loading = true, busy = true, message = null) }
        async {
            try {
                val provision = provisioner.provision()
                mutableState.update { it.copy(provision = provision, loading = false) }
                if (provision is ProvisionResult.Failed) {
                    // Not busy: the screen must still allow Reinstall to recover from a failed install.
                    mutableState.update {
                        it.copy(busy = false, message = provision.message, messageIsError = true)
                    }
                    return@async
                }
                runner.sweepStaleLock()
                val progress = runner.attach()
                mutableState.update { it.copy(run = progress, canCancelRun = runner.canCancel()) }
                if (progress.state is BackupRunState.Running) {
                    // Status and list are disk reads, so they work during a run too; only the
                    // controls stay disabled until the run finishes.
                    reloadAll()
                    mutableState.update { it.copy(busy = true) }
                    return@async
                }
                reloadAll()
                mutableState.update { it.copy(busy = false, canCancelRun = false) }
            } finally {
                commandInFlight.set(false)
            }
        }
    }

    /** Reloads the backup list. */
    fun refreshList() = async { loadListNow() }

    /** Runs [command] and reloads the list when it finishes. */
    fun start(command: BackupCommand) {
        if (state.value.transfer?.running == true) {
            // Informational, not a failure: the screen must not paint it as an error.
            mutableState.update { it.copy(message = strings.transferRunning(), messageIsError = false) }
            return
        }
        runCommand(command)
    }

    /** Opens the restore confirmation for [entry]. */
    fun onRestore(entry: BackupEntry) {
        mutableState.update { it.copy(restoreDialog = entry) }
    }

    /** Starts the restore the user confirmed. */
    fun onConfirmRestore(entry: BackupEntry, safety: Boolean, packages: Boolean) {
        mutableState.update { it.copy(restoreDialog = null) }
        runCommand(BackupCommand.Restore(entry.name, safety = safety, packages = packages))
    }

    /** Opens the delete confirmation for [entry]. */
    fun onDelete(entry: BackupEntry) {
        mutableState.update { it.copy(confirmDelete = entry) }
    }

    /** Deletes the backup the user confirmed. */
    fun onConfirmDelete(entry: BackupEntry) {
        mutableState.update { it.copy(confirmDelete = null) }
        runCommand(BackupCommand.Delete(entry.name))
    }

    /** Runs `verify` for [entry] and records the verdict under its name. */
    fun onVerify(entry: BackupEntry) = runCommand(BackupCommand.Verify(entry.name))

    /** Restores the safety archive a completed restore made, undoing it. */
    fun undoRestore() {
        val safety = state.value.undoSafety ?: return
        runCommand(BackupCommand.Restore(safety, safety = false, packages = true))
    }

    /** Prunes every backup but the newest [keep]. */
    fun onPrune(keep: Int) = runCommand(BackupCommand.Prune(keep))

    /** Closes whichever confirmation dialog is open. */
    fun onDismissDialog() {
        mutableState.update { it.copy(restoreDialog = null, confirmDelete = null) }
    }

    /** Clears the restart prompt once the user acted on it. */
    fun onRestartHandled() {
        mutableState.update { it.copy(restartRequired = false) }
    }

    /** Stops the running command, including one attached from another screen. */
    fun cancel() {
        if (!runner.canCancel()) return
        // Publish the cancellation before blocking on process teardown: the poller can wake the
        // command's awaitResult while the runner is still killing the child, and it must see this
        // result rather than reporting a missing exit code as a command failure.
        mutableState.update {
            it.copy(result = RunResult.Cancelled, message = null, messageIsError = false)
        }
        async {
            runner.cancel()
            // The runner published the cancelled outcome; re-reading the progress file would
            // report the abandoned run again.
            mutableState.update {
                it.copy(
                    run = runner.state.value,
                    result = RunResult.Cancelled,
                    message = null,
                    messageIsError = false,
                    busy = false,
                    canCancelRun = false,
                )
            }
        }
    }

    /** Rewrites the installed script from the APK assets. */
    fun reinstallScript() {
        if (!commandInFlight.compareAndSet(false, true)) return
        mutableState.update { it.copy(busy = true, message = null, messageIsError = true) }
        async {
            try {
                val provision = provisioner.provision(force = true)
                publishProvision(provision)
                if (provision !is ProvisionResult.Failed) reloadAll()
            } finally {
                clearCommandFlight()
            }
        }
    }

    /** Publishes a transfer snapshot and reloads the list when one succeeds. */
    fun onTransfer(transfer: TransferState) {
        val idle = !transfer.running &&
            transfer.operation == null &&
            transfer.progress == null &&
            transfer.result == null
        mutableState.update { it.copy(transfer = if (idle) null else transfer) }
        if (transfer.result is TransferResult.Success) {
            async { reloadAll() }
        }
    }

    /** Publishes a progress snapshot, called from the activity's collector. */
    fun onProgress(progress: BackupProgress) {
        val terminal = when (progress.state) {
            is BackupRunState.Finished, BackupRunState.Interrupted -> true
            else -> false
        }
        // A terminal snapshot arrives while the run's own reloads still hold the session, so the
        // controls must stay disabled until `runCommand` returns.
        val idle = inFlightCommands.get() == 0
        val attachedFinish = terminal && idle && state.value.result == null
        val finished = progress.state as? BackupRunState.Finished
        val attachedUndo = if (attachedFinish && finished?.command == "restore") progress.safety else null
        val attachedResult = if (attachedFinish) attachedRestoreResult(finished, attachedUndo) else null
        mutableState.update {
            it.copy(
                run = progress,
                busy = if (terminal && idle) false else it.busy,
                canCancelRun = if (terminal) false else runner.canCancel(),
                result = attachedResult ?: it.result,
                partialSuccess = if (attachedFinish) attachedResult is RunResult.Partial else it.partialSuccess,
                undoSafety = attachedUndo ?: it.undoSafety,
                restartRequired = if (attachedFinish && finished?.command == "restore" &&
                    (finished.ok || finished.exitCode == 3)
                ) true else it.restartRequired,
                // A run attached from another activity has no command coroutine to publish a
                // result; say how it ended instead of leaving the screen silent.
                message = if (attachedFinish && attachedResult == null) {
                    when (val run = progress.state) {
                        is BackupRunState.Finished ->
                            if (run.ok) strings.done() else strings.commandFailed()
                        BackupRunState.Interrupted -> strings.commandFailed()
                        else -> it.message
                    }
                } else it.message,
                messageIsError = if (attachedFinish && attachedResult == null &&
                    (progress.state as? BackupRunState.Finished)?.ok != true
                ) true else it.messageIsError,
            )
        }
        // A run attached from another activity has no command coroutine to reload the screen, so
        // publish its final disk state here. Skipped while our own command is still unwinding.
        if (attachedFinish) {
            async { reloadAll() }
        }
    }

    /**
     * Classifies an attached restore from the terminal snapshot. A safety archive names the
     * restore's undo, but its presence does not turn a failed run into a success: exit 3 stays
     * partial and any other non-zero exit stays a failure.
     */
    private fun attachedRestoreResult(
        finished: BackupRunState.Finished?,
        safety: String?,
    ): RunResult? {
        if (finished?.command != "restore") return null
        return when {
            finished.exitCode == 0 && safety != null ->
                RunResult.Success(strings.restoredSafety(safety))
            finished.exitCode == 3 -> RunResult.Partial(
                if (safety != null) strings.restoredSafety(safety) else strings.restored(null, null),
            )
            finished.exitCode != 0 -> RunResult.Failure(finished.exitCode, strings.commandFailed())
            else -> null
        }
    }

    private fun runCommand(command: BackupCommand) {
        // Two quick taps would otherwise both pass the `busy` check, which is only published from
        // inside the async block, and both reach the runner before its lock is written.
        if (!commandInFlight.compareAndSet(false, true)) return
        mutableState.update {
            it.copy(busy = true, message = null, result = null, undoSafety = null, partialSuccess = false)
        }
        async {
            inFlightCommands.incrementAndGet()
            try {
                val outcome = try {
                    execute(command)
                } catch (e: CancellationException) {
                    // The screen was destroyed; this is not a command failure. Let the scope unwind.
                    throw e
                } catch (e: Exception) {
                    mutableState.update {
                        it.copy(message = e.message ?: strings.commandFailed(), messageIsError = true)
                    }
                    Outcome(null, null)
                }
                if (outcome.exitCode != null) {
                    finish(command, outcome)
                    // A fresh backup is verified before the user is told it succeeded: a corrupt archive
                    // is only useful to discover at creation, not when a restore is already running.
                    if (command is BackupCommand.Backup && outcome.exitCode == 0) {
                        createdName(outcome.transcript)?.let { name ->
                            val verify = execute(BackupCommand.Verify(name))
                            recordVerdict(name, verify)
                        }
                    }
                } else if (state.value.result !is RunResult.Cancelled && state.value.message == null) {
                    // Killed session, lost run_end or an await timeout: do not leave the screen
                    // without a result.
                    mutableState.update { it.copy(message = strings.commandFailed(), messageIsError = true) }
                }
                reloadAll()
            } finally {
                inFlightCommands.decrementAndGet()
                clearCommandFlight()
            }
        }
    }

    /**
     * Records the verdict of an automatic verify without touching [BackupUiState.result]: the create
     * already reported success, and replacing its summary with "verified" would hide what happened.
     */
    private fun recordVerdict(name: String, outcome: Outcome) {
        val valid = outcome.transcript
            ?.let { runCatching { BackupJson.verified(jsonOf(it)).valid }.getOrNull() }
            ?: return
        mutableState.update {
            // The created card stays a success, but a failed automatic verify must not be silent:
            // it is the only warning before the user relies on a corrupt archive.
            if (valid) it.copy(verified = it.verified + (name to true)) else it.copy(
                verified = it.verified + (name to false),
                message = strings.verified(name, false),
                messageIsError = true,
            )
        }
    }

    /** The name of the backup the create reported, or null when its JSON is unreadable. */
    private fun createdName(transcript: String?): String? = transcript
        ?.let { runCatching { BackupJson.lastJsonLine(it) }.getOrNull() }
        ?.let { line -> runCatching { BackupJson.created(line).name }.getOrNull() }
        ?.takeIf { it.isNotBlank() }

    private fun finish(command: BackupCommand, outcome: Outcome) {
        val transcript = outcome.transcript
        val exitCode = outcome.exitCode ?: return
        val result = when {
            exitCode == 3 -> RunResult.Partial(summaryFor(command, transcript))
            exitCode == 0 -> RunResult.Success(summaryFor(command, transcript))
            else -> RunResult.Failure(exitCode, failureMessage(command, transcript))
        }
        val verified = if (command is BackupCommand.Verify) {
            val valid = runCatching { BackupJson.verified(jsonOf(transcript)).valid }.getOrNull()
            if (valid != null) state.value.verified + (command.name to valid) else state.value.verified
        } else {
            state.value.verified
        }
        val safety = if (command is BackupCommand.Restore) {
            transcript?.let { runCatching { BackupJson.restored(jsonOf(it)).safety }.getOrNull() }
        } else {
            null
        }
        mutableState.update {
            it.copy(
                result = result,
                // Only the restore that just ran may offer an undo: a non-restore success must not
                // resurrect an older safety archive.
                undoSafety = if (command is BackupCommand.Restore) safety else null,
                partialSuccess = result is RunResult.Partial,
                restartRequired = command is BackupCommand.Restore && exitCode in setOf(0, 3),
                verified = verified,
            )
        }
    }

    private fun summaryFor(command: BackupCommand, transcript: String?): String {
        val json = transcript?.let { runCatching { BackupJson.lastJsonLine(it) }.getOrNull() }
        return when (command) {
            is BackupCommand.Backup -> json?.let {
                runCatching {
                    val created = BackupJson.created(it)
                    strings.created(created.name, formatBytes(created.sizeBytes), created.packages)
                }.getOrNull()
            } ?: strings.created(null, null, null)
            is BackupCommand.Restore -> json?.let {
                runCatching {
                    val restored = BackupJson.restored(it)
                    strings.restored(restored.name, restored.safety)
                }.getOrNull()
            } ?: strings.restored(null, null)
            is BackupCommand.Delete -> json?.let {
                runCatching { strings.deleted(BackupJson.deleted(it).name) }.getOrNull()
            } ?: strings.deleted(null)
            is BackupCommand.Prune -> json?.let {
                runCatching {
                    val pruned = BackupJson.pruned(it)
                    strings.pruned(pruned.removed, pruned.kept)
                }.getOrNull()
            } ?: strings.pruned(null, null)
            is BackupCommand.Verify -> json?.let {
                runCatching {
                    val checked = BackupJson.verified(it)
                    strings.verified(checked.name, checked.valid)
                }.getOrNull()
            } ?: strings.verified(null, null)
            BackupCommand.ListBackups, BackupCommand.Status -> strings.done()
        }
    }

    /**
     * Runs [command] and returns its transcript and exit code, reporting refusals and start
     * failures on the screen instead of throwing.
     */
    private suspend fun execute(command: BackupCommand): Outcome {
        return when (val result = runner.start(command, releaseSession, startSession)) {
            StartResult.Started -> {
                val transcript = runner.awaitResult()
                // A cancel already published `Cancelled`; re-reading the progress file would
                // resurrect the killed run and overwrite that result with its exit code.
                val cancelled = state.value.result is RunResult.Cancelled
                Outcome(transcript, if (cancelled) null else exitCodeOf(runner.refresh()))
            }
            is StartResult.Refused -> {
                mutableState.update { it.copy(message = result.reason, messageIsError = true) }
                Outcome(null, null)
            }
            is StartResult.Failed -> {
                mutableState.update { it.copy(message = result.message, messageIsError = true) }
                Outcome(null, null)
            }
        }
    }

    private fun exitCodeOf(progress: BackupProgress): Int? = when (val run = progress.state) {
        is BackupRunState.Finished -> run.exitCode
        else -> null
    }

    /**
     * Reads the status from disk. A failure is reported instead of leaving `status == null` with no
     * explanation, which read as "unknown" and could not be retried.
     */
    private fun loadStatusNow() {
        val status = runCatching { snapshot.status() }.getOrElse {
            reportReadFailure()
            return
        }
        mutableState.update { it.copy(status = status) }
    }

    /** Reads the backup list from disk, reporting a failure the same way. */
    private fun loadListNow() {
        val entries = runCatching { snapshot.list().entries }.getOrElse {
            reportReadFailure()
            return
        }
        mutableState.update { it.copy(entries = entries) }
    }

    private fun reportReadFailure() {
        mutableState.update { it.copy(message = strings.readFailed(), messageIsError = true) }
    }

    private fun reloadAll() {
        loadStatusNow()
        loadListNow()
    }

    private fun clearCommandFlight() {
        mutableState.update { it.copy(busy = false) }
        commandInFlight.set(false)
    }

    /** Re-reads the status and the list after a failed read, repairing a failed install first. */
    fun retry() {
        if (!commandInFlight.compareAndSet(false, true)) return
        async {
            try {
                mutableState.update { it.copy(busy = true, loading = true, message = null) }
                if (state.value.provision is ProvisionResult.Failed) {
                    val provision = provisioner.provision(force = true)
                    publishProvision(provision)
                    if (provision is ProvisionResult.Failed) {
                        mutableState.update { it.copy(busy = false, loading = false) }
                        return@async
                    }
                }
                reloadAll()
                mutableState.update { it.copy(busy = false, loading = false) }
            } finally {
                commandInFlight.set(false)
            }
        }
    }

    private fun publishProvision(provision: ProvisionResult) {
        mutableState.update {
            it.copy(
                provision = provision,
                message = (provision as? ProvisionResult.Failed)?.message,
                messageIsError = true,
            )
        }
    }

    private fun jsonOf(transcript: String?): String =
        transcript?.let { runCatching { BackupJson.lastJsonLine(it) }.getOrNull() } ?: ""

    /**
     * Message for a failed run. A failed `verify` reports its verdict as JSON only — `--json`
     * suppresses the CLI's own "checksum mismatch" line — so the verdict names the backup instead
     * of falling back to a generic failure.
     */
    private fun failureMessage(command: BackupCommand, transcript: String?): String {
        if (command is BackupCommand.Verify) {
            val verdict = transcript
                ?.let { runCatching { BackupJson.verified(BackupJson.lastJsonLine(it)) }.getOrNull() }
            if (verdict != null && !verdict.valid) {
                return strings.verified(verdict.name, false)
            }
        }
        return lastErrorLine(transcript)
    }

    /** Last human line of the transcript, for a failure message. */
    private fun lastErrorLine(transcript: String?): String {
        // The hidden session appends its own "[Process completed (code N) …]" line after the
        // command's output, which would otherwise be reported instead of the command's error.
        val line = transcript.orEmpty()
            .split('\n')
            .map { it.trim().trimEnd('\r') }
            .lastOrNull {
                it.isNotEmpty() && !it.startsWith("{") && !it.startsWith("[Process completed")
            }
        return line ?: strings.commandFailed()
    }

    private class Outcome(val transcript: String?, val exitCode: Int?)
}
