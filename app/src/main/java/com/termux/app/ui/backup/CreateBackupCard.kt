package com.termux.app.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.backup.BackupCommand
import com.termux.app.ui.liveRegionPolite

@Composable
internal fun CreateCard(
    state: BackupUiState,
    enabled: Boolean,
    onCreate: (BackupCommand.Backup) -> Unit,
) {
    var label by rememberSaveable { mutableStateOf("") }
    var labelError by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPrune by remember { mutableStateOf<BackupCommand.Backup?>(null) }
    val invalidLabel = stringResource(R.string.backup_invalid_label)
    val status = state.status
    val keep = status?.keep ?: 0
    val compression = status?.compression?.ifBlank { "gz" } ?: "gz"
    val backupCount = maxOf(state.entries.size, status?.backups ?: 0)
    val deleteCount = when {
        status == null -> 0
        keep <= 0 -> backupCount + 1
        else -> maxOf(0, backupCount + 1 - keep)
    }
    val willPrune = deleteCount > 0

    fun submit(command: BackupCommand.Backup) {
        if (willPrune) {
            pendingPrune = command
        } else {
            onCreate(command)
        }
    }

    BackupCard {
        Text(
            text = stringResource(R.string.backup_create_header),
            style = MaterialTheme.typography.titleMedium,
        )
        if (status != null) {
            Text(
                text = if (keep <= 0) {
                    stringResource(R.string.backup_retention_prune_all)
                } else {
                    pluralStringResource(R.plurals.backup_retention_value, keep, keep, compression)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.backup_retention_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedTextField(
            value = label,
            onValueChange = {
                label = it
                labelError = null
            },
            isError = labelError != null,
            supportingText = labelError?.let { error ->
                {
                    Text(
                        text = error,
                        modifier = Modifier.liveRegionPolite(),
                    )
                }
            },
            label = { Text(stringResource(R.string.backup_label_hint)) },
            singleLine = true,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().testTag("backup_label_field"),
        )
        if (willPrune) {
            Text(
                text = if (keep <= 0) {
                    stringResource(R.string.backup_prune_all_warning)
                } else {
                    val deletedLabel = pluralStringResource(
                        R.plurals.backup_prune_deleted_count,
                        deleteCount,
                        deleteCount,
                    )
                    val keptLabel = pluralStringResource(
                        R.plurals.backup_prune_kept_count,
                        keep,
                        keep,
                    )
                    stringResource(R.string.backup_prune_warning, deletedLabel, keptLabel)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (keep <= 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.liveRegionPolite().testTag("backup_prune_warning"),
            )
        }
        Button(
            onClick = {
                val trimmed = label.trim()
                val error = if (trimmed.isEmpty()) null else BackupCommand.labelError(trimmed)
                if (error != null) {
                    labelError = invalidLabel
                    return@Button
                }
                submit(BackupCommand.Backup(trimmed.ifBlank { null }))
            },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.backup_create_action))
        }
    }

    pendingPrune?.let { command ->
        val keptLabel = if (keep <= 0) {
            ""
        } else {
            pluralStringResource(R.plurals.backup_prune_kept_count, keep, keep)
        }
        val deletedLabel = if (keep <= 0) {
            ""
        } else {
            pluralStringResource(R.plurals.backup_prune_deleted_count, deleteCount, deleteCount)
        }
        AlertDialog(
            onDismissRequest = { pendingPrune = null },
            title = {
                Text(
                    if (keep <= 0) {
                        stringResource(R.string.backup_prune_all_dialog_title)
                    } else {
                        pluralStringResource(
                            R.plurals.backup_prune_dialog_title,
                            deleteCount,
                            deleteCount,
                        )
                    },
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .testTag("backup_prune_dialog_text"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        if (keep <= 0) {
                            stringResource(R.string.backup_prune_all_dialog_message)
                        } else {
                            stringResource(
                                R.string.backup_prune_dialog_message,
                                keptLabel,
                                deletedLabel,
                            )
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingPrune = null
                        onCreate(command)
                    },
                    modifier = Modifier.testTag("backup_prune_confirm"),
                ) {
                    Text(
                        if (keep <= 0) {
                            stringResource(R.string.backup_prune_all_confirm_action)
                        } else {
                            pluralStringResource(
                                R.plurals.backup_prune_confirm_action,
                                deleteCount,
                                deleteCount,
                            )
                        },
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPrune = null }) {
                    Text(stringResource(R.string.backup_cancel_action))
                }
            },
        )
    }
}
