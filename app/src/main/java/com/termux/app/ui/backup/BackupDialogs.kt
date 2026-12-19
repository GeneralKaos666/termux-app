// The warning is about where the user's backup root points, which the script reports as a path
// starting with "/sdcard" or "/storage/".
@file:SuppressLint("SdCardPath")

package com.termux.app.ui.backup

import android.annotation.SuppressLint
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.data.backup.TransferResult
import com.termux.app.data.backup.TransferState
import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupPhase
import com.termux.app.domain.backup.BackupRunState
import com.termux.app.domain.backup.BackupStatus
import com.termux.app.domain.backup.formatBytes
import com.termux.app.ui.liveRegionPolite
import com.termux.app.ui.theme.ShellConfirmDialog

@Composable
internal fun BackupCard(
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(8.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = verticalArrangement,
            content = content,
        )
    }
}

@Composable
internal fun entrySummary(entry: BackupEntry): String =
    entry.createdAt + " · " + formatBytes(entry.sizeBytes) + " · " +
        pluralStringResource(R.plurals.backup_packages_value, entry.packages, entry.packages)

@Composable
internal fun RestoreDialog(
    entry: BackupEntry,
    onConfirm: (safety: Boolean, packages: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var safety by rememberSaveable { mutableStateOf(true) }
    var packages by rememberSaveable { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_restore_dialog_title, entry.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(entrySummary(entry))
                Text(stringResource(R.string.backup_restore_targets))
                SwitchRow(
                    text = stringResource(R.string.backup_restore_safety),
                    checked = safety,
                    enabled = true,
                    onCheckedChange = { safety = it },
                )
                if (!safety) {
                    Text(
                        text = stringResource(R.string.backup_restore_safety_off),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                SwitchRow(
                    text = stringResource(R.string.backup_restore_packages),
                    checked = packages,
                    enabled = true,
                    onCheckedChange = { packages = it },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(safety, packages) }) {
                Text(stringResource(R.string.backup_restore_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.backup_cancel_action)) }
        },
    )
}

@Composable
internal fun ConfirmDeleteDialog(entry: BackupEntry, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ShellConfirmDialog(
        title = stringResource(R.string.backup_delete_dialog_title, entry.name),
        message = stringResource(R.string.backup_delete_dialog_message),
        confirmLabel = stringResource(R.string.backup_delete_action),
        dismissLabel = stringResource(R.string.backup_cancel_action),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun RestartDialog(onRestart: () -> Unit, onDismiss: () -> Unit) {
    ShellConfirmDialog(
        title = stringResource(R.string.backup_restart_title),
        message = stringResource(R.string.backup_restart_message),
        confirmLabel = stringResource(R.string.backup_restart_action),
        dismissLabel = stringResource(R.string.backup_cancel_action),
        onConfirm = onRestart,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun TransferCard(transfer: TransferState, onCancel: () -> Unit) {
    BackupCard {
        val progress = transfer.progress
        Text(
            text = transfer.operation?.uppercase().orEmpty(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when {
            transfer.running && progress != null && progress.indeterminate -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(progress.fileName, style = MaterialTheme.typography.bodySmall)
            }
            transfer.running && progress != null && progress.bytesTotal > 0 -> {
                LinearProgressIndicator(
                    progress = { (progress.bytesDone.toFloat() / progress.bytesTotal).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(progress.fileName, style = MaterialTheme.typography.bodySmall)
            }
            transfer.running -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        when (val result = transfer.result) {
            is TransferResult.Success -> Text(
                text = result.name,
                style = MaterialTheme.typography.bodyMedium,
            )
            is TransferResult.Failed -> Text(
                text = result.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            TransferResult.Cancelled -> Text(
                text = stringResource(R.string.backup_cancel_action),
                style = MaterialTheme.typography.bodyMedium,
            )
            null -> Unit
        }
        if (transfer.running) {
            CancelButtonRow(onCancel)
        }
    }
}

@Composable
internal fun StatusCard(
    status: BackupStatus?,
    onGrantStorage: () -> Unit,
    onRetry: () -> Unit = {},
    enabled: Boolean = true,
) {
    BackupCard(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (status == null) {
            // The read failed or is still running: never leave the user with "unknown" and no way
            // to try again.
            Text(stringResource(R.string.backup_unknown_value), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onRetry, enabled = enabled) { Text(stringResource(R.string.backup_retry_action)) }
            return@BackupCard
        }
        LabeledValue(R.string.backup_directory_label, status.root)
        LabeledValue(R.string.backup_count_label, status.backups.toString())
        LabeledValue(R.string.backup_free_space_label, formatBytes(status.freeSpaceBytes))
        LabeledValue(R.string.backup_writable_label, yesNo(status.writable))
        LabeledValue(R.string.backup_storage_label, yesNo(status.storageAccess))
        if (status.root.startsWith("/sdcard") || status.root.startsWith("/storage/")) {
            Text(
                text = stringResource(R.string.backup_sdcard_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!status.storageAccess) {
            Text(
                text = stringResource(R.string.backup_storage_missing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(onClick = onGrantStorage, enabled = enabled) {
                Text(stringResource(R.string.backup_grant_storage_action))
            }
        }
    }
}

@Composable
internal fun RunningCard(
    state: BackupUiState,
    canCancel: Boolean,
    onCancel: () -> Unit,
    phaseLabel: (BackupPhase) -> String,
) {
    val phase = (state.run?.state as? BackupRunState.Running)?.phase?.let(phaseLabel) ?: ""
    BackupCard {
        Text(
            text = stringResource(R.string.backup_phase_running, phase),
            style = MaterialTheme.typography.bodyMedium,
            // Each phase change is progress worth announcing, not just a visual update.
            modifier = Modifier.liveRegionPolite(),
        )
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        if (canCancel) {
            CancelButtonRow(onCancel)
        }
    }
}

@Composable
private fun CancelButtonRow(onCancel: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onCancel) {
            Text(stringResource(R.string.backup_cancel_action))
        }
    }
}

@Composable
internal fun LabeledValue(labelRes: Int, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
internal fun yesNo(value: Boolean): String =
    stringResource(if (value) R.string.backup_yes else R.string.backup_no)
