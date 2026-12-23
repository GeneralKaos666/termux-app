package com.termux.app.ui.backup

import com.termux.app.data.backup.BackupDependencyChecker
import com.termux.app.data.backup.BackupProvisioner
import com.termux.app.data.backup.BackupSessionClient
import com.termux.app.data.backup.BackupSessionRunner
import com.termux.app.data.backup.BackupSnapshotReader
import com.termux.app.data.backup.DependencyStatus
import com.termux.app.data.backup.ProvisionResult
import com.termux.app.data.backup.StartResult
import com.termux.app.data.backup.TransferResult
import com.termux.app.data.backup.TransferState
import com.termux.app.domain.backup.BackupCommand
import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupProgress
import com.termux.app.domain.backup.BackupResult
import com.termux.app.domain.backup.BackupRunState
import com.termux.app.domain.backup.ConfirmationGate
import com.termux.app.domain.backup.formatBytes
import com.termux.shared.shell.command.ExecutionCommand
import com.termux.terminal.TerminalSession
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * State owner for the backup screen: provisions the tool, checks Python/rich, loads status and
 * backups, runs termux-sync commands, handles restore confirmation gates, and maps events into
 * [RunResult]s.
 */
class BackupViewModel(
    private val provisioner: BackupProvisioner,
    private val snapshot: BackupSnapshotReader,
    private val dependencies: BackupDependencyChecker,
    private val runner: BackupSessionRunner,
    private val startSession: (ExecutionCommand, BackupSessionClient) -> TerminalSession?,
    private val async: (suspend () -> Unit) -> Unit,
    private val strings: BackupStrings,
    private val releaseSession: (TerminalSession) -> Unit = {},
) {

    private val mutableState = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = mutableState.asStateFlow()

    private val inFlightCommands = AtomicInteger(0)
    private val commandInFlight = AtomicBoolean(false)

    /** The gate already answered in this run, so polling cannot reopen its dialog. */
    private var handledGate: ConfirmationGate? = null

    /** Provisions the tool, checks dependencies, then loads status and the backup list. */
    fun open() {
        if (!commandInFlight.compareAndSet(false, true)) return
        mutableState.update { it.copy(loading = true, busy = true, message = null) }
        async {
            try {
                val provision = provisioner.provision()
                mutableState.update { it.copy(provision = provision, loading = false) }
                if (provision is ProvisionResult.Failed) {
                    mutableState.update {
                        it.copy(busy = false, message = provision.message, messageIsError = true)
                    }
                    return@async
                }
                runner.sweepStaleLock()
                val dependency = probeDependencies()
                mutableState.update { it.copy(dependency = dependency) }
                val attached = runner.attach()
                val initial = runner.state.value
                handledGate = null
                mutableState.update {
                    it.copy(
                        run = initial,
                        canCancelRun = if (initial.state is BackupRunState.Running) runner.canCancel() else false,
                    )
                }
                if (initial.state is BackupRunState.Running) {
                    publishGate(initial)
                    loadAll()
                    val latest = runner.state.value
                    if (latest.state is BackupRunState.Running) {
                        publishGate(latest)
                        mutableState.update {
                            it.copy(run = latest, canCancelRun = runner.canCancel(), busy = true)
                        }
                    } else {
                        applyTerminalSnapshot(latest)
                    }
                    return@async
                }
                loadAll()
                mutableState.update { it.copy(busy = false, canCancelRun = false) }
            } finally {
                commandInFlight.set(false)
            }
        }
    }

    /** Reloads status and the backup list. */
    fun refreshList() = async { loadAll() }

    /** Runs [command] when dependencies are ready and reloads afterwards. */
    fun start(command: BackupCommand) {
        if (state.value.transfer?.running == true) {
            mutableState.update { it.copy(message = strings.transferRunning(), messageIsError = false) }
            return
        }
        if (state.value.dependency != DependencyStatus.Ready) return
        runCommand(command)
    }

    /** Starts restoring [entry]; the CLI emits a plan and waits for the RESTORE gate. */
    fun onRestore(entry: BackupEntry) {
        if (state.value.dependency != DependencyStatus.Ready) return
        runCommand(BackupCommand.Restore(entry.name))
    }

    /** Confirms the plan and sends RESTORE to the waiting process. */
    fun onConfirmRestore() = answerGate(ConfirmationGate.RESTORE, "RESTORE")

    /** Declines the plan, sending CANCEL to the waiting process. */
    fun onDeclineRestore() = answerGate(ConfirmationGate.RESTORE, "CANCEL")

    /** Confirms replacing auto-running files and sends AUTORUN. */
    fun onConfirmAutorun() = answerGate(ConfirmationGate.AUTORUN, "AUTORUN")

    /** Declines replacing auto-running files, sending CANCEL. */
    fun onDeclineAutorun() = answerGate(ConfirmationGate.AUTORUN, "CANCEL")

    /** Opens the delete confirmation for [entry]. */
    fun onDelete(entry: BackupEntry) {
        mutableState.update { it.copy(confirmDelete = entry) }
    }

    /** Deletes the backup the user confirmed. */
    fun onConfirmDelete(entry: BackupEntry) {
        mutableState.update { it.copy(confirmDelete = null) }
        if (state.value.dependency != DependencyStatus.Ready) return
        runCommand(BackupCommand.Delete(entry.name))
    }

    /** Closes the delete confirmation dialog. */
    fun onDismissDialog() {
        mutableState.update { it.copy(confirmDelete = null) }
    }

    /** Clears the restart prompt once the user acted on it. */
    fun onRestartHandled() {
        mutableState.update { it.copy(restartRequired = false) }
    }

    /** Stops the running command or dependency install and releases the lock. */
    fun cancel() {
        if (!runner.canCancel() && !state.value.installingDependencies) return
        val wasInstalling = state.value.installingDependencies
        mutableState.update {
            it.copy(
                result = RunResult.Cancelled,
                message = null,
                messageIsError = false,
                installingDependencies = false,
            )
        }
        async {
            runner.cancel()
            val dependency = if (wasInstalling) probeDependencies() else state.value.dependency
            mutableState.update {
                it.copy(
                    run = runner.state.value,
                    result = RunResult.Cancelled,
                    message = null,
                    messageIsError = false,
                    busy = false,
                    canCancelRun = false,
                    installingDependencies = false,
                    restorePlan = null,
                    autorunFiles = null,
                    dependency = dependency,
                )
            }
        }
    }

    /** Rewrites the installed tool from the APK assets. */
    fun reinstallScript() {
        if (!commandInFlight.compareAndSet(false, true)) return
        mutableState.update { it.copy(busy = true, message = null, messageIsError = true) }
        async {
            try {
                val provision = provisioner.provision(force = true)
                publishProvision(provision)
                if (provision !is ProvisionResult.Failed) loadAll()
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
            async { loadAll() }
        }
    }

    /** Installs Python/rich through the in-app button, then re-probes and reloads. */
    fun onInstallDependencies() {
        val dependency = state.value.dependency
        if (dependency == null || dependency == DependencyStatus.Ready) return
        if (state.value.busy || state.value.transfer?.running == true) return
        if (!commandInFlight.compareAndSet(false, true)) return
        mutableState.update {
            it.copy(
                busy = true,
                installingDependencies = true,
                message = null,
                messageIsError = true,
                result = null,
                restorePlan = null,
                autorunFiles = null,
            )
        }
        async {
            try {
                when (val started = runner.startDependencyInstall(releaseSession, startSession)) {
                    StartResult.Started -> {
                        val transcript = runner.awaitResult()
                        if (mutableState.value.result is RunResult.Cancelled) return@async
                        val exit = runner.exitStatus()
                        if (exit != 0) {
                            mutableState.update {
                                it.copy(message = lastErrorLine(transcript), messageIsError = true)
                            }
                        }
                    }
                    is StartResult.Refused ->
                        mutableState.update { it.copy(message = started.reason, messageIsError = true) }
                    is StartResult.Failed ->
                        mutableState.update { it.copy(message = started.message, messageIsError = true) }
                }
                val updated = probeDependencies()
                mutableState.update { it.copy(dependency = updated) }
                if (updated == DependencyStatus.Ready) loadAll()
            } finally {
                mutableState.update { it.copy(busy = false, installingDependencies = false) }
                commandInFlight.set(false)
            }
        }
    }

    /** Publishes a progress snapshot, called from the activity's collector. */
    fun onProgress(progress: BackupProgress) {
        val state = progress.state
        val terminal = when (state) {
            is BackupRunState.Finished, BackupRunState.Interrupted, is BackupRunState.Unsupported -> true
            else -> false
        }
        if (!terminal) {
            publishGate(progress)
        }
        val idle = inFlightCommands.get() == 0
        val attachedFinish = terminal && idle && mutableState.value.result == null
        val classified = if (attachedFinish) classify(progress, null, null, null) else null
        val attachedFailure = (classified?.first as? RunResult.Failure)?.lastError
        mutableState.update {
            it.copy(
                run = progress,
                busy = if (terminal && idle) false else it.busy,
                canCancelRun = if (terminal) false else runner.canCancel(),
                result = classified?.first ?: it.result,
                restartRequired = if (attachedFinish) classified?.second ?: it.restartRequired else it.restartRequired,
                restorePlan = if (terminal) null else it.restorePlan,
                autorunFiles = if (terminal) null else it.autorunFiles,
                message = if (attachedFinish && attachedFailure != null) attachedFailure else it.message,
                messageIsError = if (attachedFinish && attachedFailure != null) true else it.messageIsError,
            )
        }
        if (attachedFinish) {
            async { loadAll() }
        }
    }

    /** Re-reads the configuration/status/entries after a failed read, repairing provisioning. */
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
                mutableState.update { it.copy(dependency = probeDependencies()) }
                loadAll()
                mutableState.update { it.copy(busy = false, loading = false) }
            } finally {
                commandInFlight.set(false)
            }
        }
    }

    private fun probeDependencies(): DependencyStatus =
        runCatching { dependencies.check() }.getOrElse {
            DependencyStatus.Failed(it.message ?: strings.commandFailed())
        }

    /** Publishes a terminal attached snapshot without reopening any gate dialog. */
    private fun applyTerminalSnapshot(progress: BackupProgress) {
        val classified = classify(progress, null, null, null)
        val failure = (classified?.first as? RunResult.Failure)?.lastError
        mutableState.update {
            it.copy(
                run = progress,
                busy = false,
                canCancelRun = false,
                restorePlan = null,
                autorunFiles = null,
                result = classified?.first ?: it.result,
                restartRequired = classified?.second ?: it.restartRequired,
                message = if (failure != null) failure else it.message,
                messageIsError = if (failure != null) true else it.messageIsError,
            )
        }
    }

    private fun publishGate(progress: BackupProgress) {
        val gate = progress.pendingGate ?: return
        if (handledGate == gate) return
        when (gate) {
            ConfirmationGate.RESTORE -> {
                val plan = progress.plan ?: return
                if (mutableState.value.restorePlan == null) {
                    mutableState.update { it.copy(restorePlan = plan) }
                }
            }
            ConfirmationGate.AUTORUN -> {
                val files = progress.autorunFiles
                if (files.isNotEmpty() && mutableState.value.autorunFiles == null) {
                    mutableState.update { it.copy(autorunFiles = files) }
                }
            }
        }
    }

    private fun answerGate(gate: ConfirmationGate, token: String) {
        val open = when (gate) {
            ConfirmationGate.RESTORE -> mutableState.value.restorePlan != null
            ConfirmationGate.AUTORUN -> mutableState.value.autorunFiles != null
        }
        if (!open) return
        if (!runner.sendConfirmation(token)) {
            mutableState.update { it.copy(message = strings.commandFailed(), messageIsError = true) }
            return
        }
        handledGate = gate
        mutableState.update {
            when (gate) {
                ConfirmationGate.RESTORE -> it.copy(restorePlan = null, message = null)
                ConfirmationGate.AUTORUN -> it.copy(autorunFiles = null, message = null)
            }
        }
    }

    private fun runCommand(command: BackupCommand) {
        if (!commandInFlight.compareAndSet(false, true)) return
        handledGate = null
        mutableState.update {
            it.copy(
                busy = true,
                message = null,
                result = null,
                restorePlan = null,
                autorunFiles = null,
                restartRequired = false,
            )
        }
        async {
            inFlightCommands.incrementAndGet()
            try {
                val outcome = try {
                    execute(command)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableState.update {
                        it.copy(message = e.message ?: strings.commandFailed(), messageIsError = true)
                    }
                    Outcome(null, null, null, started = false)
                }
                if (mutableState.value.result !is RunResult.Cancelled) {
                    finish(command, outcome)
                }
                loadAll()
            } finally {
                inFlightCommands.decrementAndGet()
                clearCommandFlight()
            }
        }
    }

    private fun finish(command: BackupCommand, outcome: Outcome) {
        if (!outcome.started) return
        val progress = outcome.progress
        val classified = classify(progress, command, outcome.transcript, outcome.exitCode)
            ?: (RunResult.Failure(outcome.exitCode ?: 1, lastErrorLine(outcome.transcript)) to false)
        mutableState.update {
            it.copy(
                result = classified.first,
                restartRequired = classified.second,
                restorePlan = null,
                autorunFiles = null,
            )
        }
    }

    /**
     * Classifies a terminal snapshot or missing terminal event. Returns the result and whether a
     * restart is required; null means no terminal outcome is available yet.
     */
    private fun classify(
        progress: BackupProgress?,
        command: BackupCommand?,
        transcript: String?,
        exitCode: Int?,
    ): Pair<RunResult, Boolean>? {
        val state = progress?.state
        if (state is BackupRunState.Unsupported) {
            return RunResult.Failure(2, strings.unsupportedProtocol(state.version)) to false
        }
        if (state is BackupRunState.Finished && state.cancelled) {
            return RunResult.Cancelled to false
        }
        val error = progress?.error
        if (error != null) {
            val message = listOf(error.message, error.hint)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { strings.commandFailed() }
            return RunResult.Failure(error.exitCode, message) to false
        }
        val result = progress?.result
        if (result != null) {
            return summarize(command, result) to result.restartRequired
        }
        if (state is BackupRunState.Finished) {
            return RunResult.Failure(state.exitCode, lastErrorLine(transcript)) to false
        }
        if (state is BackupRunState.Interrupted) {
            return RunResult.Failure(1, strings.commandFailed()) to false
        }
        // Process ended without a terminal protocol event: report failure using the exit status.
        if (progress != null || exitCode != null) {
            return RunResult.Failure(exitCode ?: 1, lastErrorLine(transcript)) to false
        }
        return null
    }

    private fun summarize(command: BackupCommand?, result: BackupResult): RunResult {
        val delete = result.deleted || result.command == "delete" || command is BackupCommand.Delete
        if (delete) return RunResult.Success(strings.deleted(result.name.takeIf { it.isNotEmpty() }))
        val restore = result.restartRequired || result.verified != null || command is BackupCommand.Restore
        if (restore) {
            return if (result.warnings) {
                RunResult.Partial(
                    strings.restoredPartial(
                        result.name.takeIf { it.isNotEmpty() },
                        result.packagesFailed.size,
                        result.archivesFailed.size,
                    ),
                )
            } else {
                RunResult.Success(strings.restored(result.name.takeIf { it.isNotEmpty() }))
            }
        }
        if (result.name.isNotEmpty()) {
            return RunResult.Success(
                strings.created(result.name, formatBytes(result.sizeBytes), result.packages),
            )
        }
        return RunResult.Success(strings.done())
    }

    private suspend fun execute(command: BackupCommand): Outcome {
        return when (val result = runner.start(command, releaseSession, startSession)) {
            StartResult.Started -> {
                val transcript = runner.awaitResult()
                val progress = runner.refresh()
                if (mutableState.value.result is RunResult.Cancelled &&
                    progress.state !is BackupRunState.Finished
                ) {
                    return Outcome(progress, transcript, null, started = true)
                }
                val state = progress.state
                val terminal = state is BackupRunState.Finished ||
                    state is BackupRunState.Unsupported ||
                    progress.error != null ||
                    progress.result != null
                val exit = when {
                    state is BackupRunState.Finished -> state.exitCode
                    terminal -> null
                    else -> runner.exitStatus()
                }
                Outcome(progress, transcript, exit, started = true)
            }
            is StartResult.Refused -> {
                mutableState.update { it.copy(message = result.reason, messageIsError = true) }
                Outcome(null, null, null, started = false)
            }
            is StartResult.Failed -> {
                mutableState.update { it.copy(message = result.message, messageIsError = true) }
                Outcome(null, null, null, started = false)
            }
        }
    }

    private suspend fun loadAll() {
        val config = try {
            snapshot.config()
        } catch (e: Exception) {
            reportReadFailure()
            return
        }
        if (config.storage == "local") {
            val list = try {
                snapshot.list() ?: com.termux.app.domain.backup.BackupList(config.localPath.path, emptyList())
            } catch (e: Exception) {
                reportReadFailure()
                return
            }
            val status = try {
                snapshot.status(list.entries.size)
            } catch (e: Exception) {
                reportReadFailure()
                return
            }
            mutableState.update { it.copy(entries = list.entries, status = status) }
            return
        }
        var entries = mutableState.value.entries
        if (mutableState.value.dependency == DependencyStatus.Ready &&
            mutableState.value.run?.state !is BackupRunState.Running
        ) {
            inFlightCommands.incrementAndGet()
            val outcome = try {
                execute(BackupCommand.ListBackups)
            } finally {
                inFlightCommands.decrementAndGet()
            }
            entries = outcome.progress?.entries ?: emptyList()
            val progress = outcome.progress
            val unsupported = progress?.state as? BackupRunState.Unsupported
            val error = progress?.error
            when {
                unsupported != null -> mutableState.update {
                    it.copy(message = strings.unsupportedProtocol(unsupported.version), messageIsError = true)
                }
                error != null -> mutableState.update {
                    val text = listOf(error.message, error.hint)
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                        .ifBlank { strings.commandFailed() }
                    it.copy(message = text, messageIsError = true)
                }
            }
        } else if (mutableState.value.dependency != DependencyStatus.Ready) {
            entries = emptyList()
        }
        val status = try {
            snapshot.status(entries.size)
        } catch (e: Exception) {
            reportReadFailure()
            return
        }
        mutableState.update { it.copy(entries = entries, status = status) }
    }

    private fun reportReadFailure() {
        mutableState.update { it.copy(message = strings.readFailed(), messageIsError = true) }
    }

    private fun clearCommandFlight() {
        mutableState.update { it.copy(busy = false) }
        commandInFlight.set(false)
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

    /** Last human line of the transcript, ignoring JSON events and the session's exit marker. */
    private fun lastErrorLine(transcript: String?): String {
        val line = transcript.orEmpty()
            .split('\n')
            .map { it.trim().trimEnd('\r') }
            .lastOrNull {
                it.isNotEmpty() && !it.startsWith("{") && !it.startsWith("[Process completed")
            }
        return line ?: strings.commandFailed()
    }

    private class Outcome(
        val progress: BackupProgress?,
        val transcript: String?,
        val exitCode: Int?,
        val started: Boolean,
    )
}
