package com.termux.app.ui.backup

import com.termux.app.data.backup.DependencyStatus
import com.termux.app.data.backup.ProvisionResult
import com.termux.app.data.backup.TransferState
import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupProgress
import com.termux.app.domain.backup.BackupStatus
import com.termux.app.domain.backup.RestorePlan

/** What the backup screen renders. */
data class BackupUiState(
    val loading: Boolean = true,
    val provision: ProvisionResult? = null,
    val status: BackupStatus? = null,
    val entries: List<BackupEntry> = emptyList(),
    val busy: Boolean = false,
    val message: String? = null,
    val messageIsError: Boolean = true,
    val run: BackupProgress? = null,
    val dependency: DependencyStatus? = null,
    val installingDependencies: Boolean = false,
    /** A restore waiting for the RESTORE confirmation, or null. */
    val restorePlan: RestorePlan? = null,
    /** Auto-running files waiting for the AUTORUN confirmation, or null. */
    val autorunFiles: List<String>? = null,
    /** Entry whose delete is being confirmed, or null. */
    val confirmDelete: BackupEntry? = null,
    val result: RunResult? = null,
    val restartRequired: Boolean = false,
    val transfer: TransferState? = null,
    val canCancelRun: Boolean = false,
)

/** Outcome of one command, as the screen reports it. */
sealed interface RunResult {

    /** Finished successfully; [summary] is one human line. */
    data class Success(val summary: String) : RunResult

    /** Completed with warnings (failed packages or archives). */
    data class Partial(val summary: String) : RunResult

    /** The command failed; [lastError] is a human message. */
    data class Failure(val exitCode: Int, val lastError: String) : RunResult

    /** The user cancelled the run or declined a restore gate. */
    data object Cancelled : RunResult
}
