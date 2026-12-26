package com.termux.app.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
    val willPrune = status != null && (keep <= 0 || backupCount >= keep)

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
                    stringResource(R.string.backup_retention_prune_all, compression)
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
                    stringResource(R.string.backup_prune_warning, keep)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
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
        AlertDialog(
            onDismissRequest = { pendingPrune = null },
            title = {
                Text(
                    stringResource(
                        if (keep <= 0) R.string.backup_prune_all_dialog_title
                        else R.string.backup_prune_dialog_title,
                    ),
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (keep <= 0) {
                            stringResource(R.string.backup_prune_all_dialog_message)
                        } else {
                            stringResource(R.string.backup_prune_dialog_message, keep)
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
                    Text(stringResource(R.string.backup_create_action))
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
