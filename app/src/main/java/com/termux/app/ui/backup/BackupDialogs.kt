// Warnings are about backup paths starting with "/sdcard" or "/storage/".
@file:SuppressLint("SdCardPath")

package com.termux.app.ui.backup

import android.annotation.SuppressLint
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.data.backup.DependencyStatus
import com.termux.app.data.backup.TransferResult
import com.termux.app.data.backup.TransferState
import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupRunState
import com.termux.app.domain.backup.BackupStage
import com.termux.app.domain.backup.BackupStatus
import com.termux.app.domain.backup.RestorePlan
import com.termux.app.domain.backup.formatBytes
import com.termux.app.ui.liveRegionPolite
import com.termux.app.ui.theme.ShellConfirmDialog
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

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

/** The user-facing title of a backup: its label when present, otherwise its generated name. */
internal fun backupTitle(name: String, label: String): String = label.trim().ifEmpty { name }

/**
 * Formats a backup manifest timestamp for display in the current locale. Falls back to [raw] when
 * the value is not an ISO local/offset date-time so unknown legacy values stay visible verbatim.
 */
internal fun formatBackupTimestamp(raw: String, locale: Locale = Locale.getDefault()): String {
    if (raw.isBlank() || raw == "unknown") return raw
    return runCatching {
        val parsed = runCatching { LocalDateTime.parse(raw) }.getOrNull()
            ?: OffsetDateTime.parse(raw).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(locale).format(parsed)
    }.getOrDefault(raw)
}

@Composable
internal fun entrySummary(entry: BackupEntry): String =
    formatBackupTimestamp(entry.createdAt) + " · " + formatBytes(entry.sizeBytes) + " · " +
        pluralStringResource(R.plurals.backup_packages_value, entry.packages, entry.packages)

@Composable
internal fun DependencyCard(
    dependency: DependencyStatus,
    installing: Boolean,
    enabled: Boolean,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
) {
    BackupCard {
        val message = when (dependency) {
            DependencyStatus.MissingPython -> stringResource(R.string.backup_dependencies_missing_python)
            DependencyStatus.MissingRich -> stringResource(R.string.backup_dependencies_missing_rich)
            is DependencyStatus.Failed -> stringResource(R.string.backup_dependencies_failed, dependency.message)
            DependencyStatus.Ready -> return@BackupCard
        }
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.liveRegionPolite(),
        )
        if (installing) {
            Text(
                text = stringResource(R.string.backup_dependencies_installing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.backup_cancel_action))
            }
        } else {
            Button(onClick = onInstall, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.backup_install_dependencies_action))
            }
        }
    }
}

@Composable
internal fun RestorePlanDialog(
    plan: RestorePlan,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_restore_dialog_title, backupTitle(plan.name, plan.label))) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("backup_restore_dialog_text"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (plan.label.isNotBlank()) {
                    Text(
                        text = plan.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(formatBackupTimestamp(plan.date))
                Text(
                    pluralStringResource(
                        R.plurals.backup_packages_value,
                        plan.packages,
                        plan.packages,
                    ),
                )
                Text(formatBytes(plan.sizeBytes))
                if (plan.diffAvailable &&
                    plan.toInstall != null && plan.alreadyInstalled != null && plan.deviceOnly != null
                ) {
                    Text(
                        stringResource(
                            R.string.backup_restore_plan_diff,
                            plan.toInstall,
                            plan.alreadyInstalled,
                            plan.deviceOnly,
                        ),
                    )
                }
                Text(stringResource(R.string.backup_restore_targets))
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.backup_restore_confirm_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.backup_cancel_action))
            }
        },
    )
}

@Composable
internal fun AutorunDialog(
    files: List<String>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_autorun_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.backup_autorun_dialog_message))
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    files.forEach { path ->
                        Text(path, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.backup_autorun_confirm_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.backup_cancel_action))
            }
        },
    )
}

@Composable
internal fun ConfirmDeleteDialog(entry: BackupEntry, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ShellConfirmDialog(
        title = stringResource(R.string.backup_delete_dialog_title, backupTitle(entry.name, entry.label)),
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
private fun transferTitle(transfer: TransferState): String? {
    if (transfer.result == TransferResult.Cancelled) return null
    val failed = transfer.result is TransferResult.Failed
    val success = transfer.result is TransferResult.Success
    return when (transfer.operation) {
        "export" -> stringResource(
            when {
                failed -> R.string.backup_transfer_export_failed
                success -> R.string.backup_transfer_export_complete
                else -> R.string.backup_transfer_exporting
            },
        )
        "import" -> stringResource(
            when {
                failed -> R.string.backup_transfer_import_failed
                success -> R.string.backup_transfer_import_complete
                else -> R.string.backup_transfer_importing
            },
        )
        null, "" -> if (failed) stringResource(R.string.backup_transfer_title) else null
        else -> stringResource(
            if (success) R.string.backup_transfer_complete else R.string.backup_transfer_title,
        )
    }
}

@Composable
internal fun TransferCard(transfer: TransferState, onCancel: () -> Unit) {
    BackupCard {
        val progress = transfer.progress
        transferTitle(transfer)?.let { title ->
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
                text = stringResource(R.string.backup_transfer_cancelled),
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
            Text(stringResource(R.string.backup_unknown_value), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onRetry, enabled = enabled) {
                Text(stringResource(R.string.backup_retry_action))
            }
            return@BackupCard
        }
        if (status.backend == "local") {
            var detailsExpanded by remember { mutableStateOf(false) }
            LabeledValue(R.string.backup_status_target_label, status.target)
            val countText = pluralStringResource(
                R.plurals.backup_summary_backups,
                status.backups,
                status.backups,
            )
            val freeText = status.freeSpaceBytes?.let {
                stringResource(R.string.backup_summary_free_space, formatBytes(it))
            }
            Text(
                text = listOfNotNull(countText, freeText).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (status.target.startsWith("/sdcard") || status.target.startsWith("/storage/")) {
                Text(
                    text = stringResource(R.string.backup_sdcard_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (status.storageAccess == false) {
                Text(
                    text = stringResource(R.string.backup_storage_missing),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = onGrantStorage, enabled = enabled) {
                    Text(stringResource(R.string.backup_grant_storage_action))
                }
            }
            TextButton(
                onClick = { detailsExpanded = !detailsExpanded },
                enabled = enabled,
                modifier = Modifier.testTag("backup_status_details_toggle"),
            ) {
                Text(
                    stringResource(
                        if (detailsExpanded) {
                            R.string.backup_status_details_hide
                        } else {
                            R.string.backup_status_details_show
                        },
                    ),
                )
            }
            if (detailsExpanded) {
                LabeledValue(R.string.backup_status_backend_label, status.backend)
                status.writable?.let { LabeledValue(R.string.backup_writable_label, yesNo(it)) }
                status.storageAccess?.let { LabeledValue(R.string.backup_storage_label, yesNo(it)) }
            }
        } else {
            LabeledValue(R.string.backup_status_backend_label, status.backend)
            LabeledValue(R.string.backup_status_target_label, status.target)
            LabeledValue(R.string.backup_count_label, status.backups.toString())
        }
    }
}

@Composable
internal fun RunningCard(
    state: BackupUiState,
    canCancel: Boolean,
    onCancel: () -> Unit,
    phaseLabel: (BackupStage) -> String,
) {
    val running = state.run?.state as? BackupRunState.Running
    val phase = running?.stage?.let(phaseLabel) ?: ""
    BackupCard {
        Text(
            text = stringResource(R.string.backup_phase_running, phase),
            style = MaterialTheme.typography.bodyMedium,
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SelectionContainer {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun yesNo(value: Boolean): String =
    stringResource(if (value) R.string.backup_yes else R.string.backup_no)
