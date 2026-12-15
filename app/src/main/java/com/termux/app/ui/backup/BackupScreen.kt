package com.termux.app.ui.backup

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.data.backup.ProvisionResult
import com.termux.app.ui.ScreenScaffold
import com.termux.app.domain.backup.BackupCommand
import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupKind
import com.termux.app.domain.backup.BackupRunState
import com.termux.app.domain.backup.formatBytes
import com.termux.app.ui.sessions.SessionIcons

/** Actions the screen offers; the activity wires them to the view model and the transfer pickers. */
data class BackupActions(
    val onCreate: (BackupCommand.Backup) -> Unit,
    val onVerify: (BackupEntry) -> Unit,
    val onDelete: (BackupEntry) -> Unit,
    val onPrune: (Int) -> Unit,
    val onUndoRestore: () -> Unit,
    val onRestore: (BackupEntry) -> Unit,
    val onExport: (BackupEntry) -> Unit,
    val onShare: (BackupEntry) -> Unit,
    val onConfirmRestore: (BackupEntry, Boolean, Boolean) -> Unit,
    val onConfirmDelete: (BackupEntry) -> Unit,
    val onDismissDialog: () -> Unit,
    val onCancelTransfer: () -> Unit,
    val onImport: () -> Unit,
    val onCancel: () -> Unit,
    val onRetry: () -> Unit,
    val onReinstallScript: () -> Unit,
    val onGrantStorage: () -> Unit,
    val onRestart: () -> Unit,
    /** Dismisses the restart prompt without restarting (it must not stay permanently open). */
    val onRestartHandled: () -> Unit,
)

/**
 * The backup screen: status header, the create form, and the list of backups with their actions.
 * Every control is disabled while a run is in flight or while provisioning has failed.
 */
@Composable
fun BackupScreen(
    state: BackupUiState,
    actions: BackupActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = !state.busy && !state.loading && state.transfer?.running != true &&
        state.provision !is ProvisionResult.Failed
    // Reinstall is the recovery path for a failed install, so it must stay enabled then.
    val reinstallEnabled = !state.busy && !state.loading && state.transfer?.running != true
    val context = androidx.compose.ui.platform.LocalContext.current

    ScreenScaffold(
        title = stringResource(R.string.title_activity_backup),
        onBack = onBack,
        modifier = modifier,
    ) { bodyModifier ->
    LazyColumn(
        modifier = bodyModifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        state.message?.let { message ->
            item {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.messageIsError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    // Announce a new message as it appears; the screen is otherwise silent.
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }

        state.result?.let { result ->
            item {
                ResultCard(result, undoAvailable = state.undoSafety != null, onUndo = actions.onUndoRestore)
            }
        }

        state.transfer?.let { transfer ->
            item { TransferCard(transfer, onCancel = actions.onCancelTransfer) }
        }

        if (state.loading) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            return@LazyColumn
        }

        item {
            StatusCard(
                state.status,
                onGrantStorage = actions.onGrantStorage,
                onRetry = actions.onRetry,
            )
        }

        state.run?.state?.let { run ->
            if (run is BackupRunState.Running) {
                item {
                    val resources = LocalResources.current
                    val strings = remember(resources) { AndroidBackupStrings(resources) }
                    RunningCard(
                        state,
                        canCancel = state.canCancelRun,
                        onCancel = actions.onCancel,
                    ) { phase -> strings.phase(phase) }
                }
            }
        }

        item {
            CreateCard(state = state, enabled = enabled, onCreate = actions.onCreate)
        }

        item {
            var overflowExpanded by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.backup_list_header),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = actions.onRetry, enabled = enabled) {
                    Text(stringResource(R.string.backup_refresh_action))
                }
                // Prune and import are secondary; an overflow menu keeps the header on one line
                // at large font sizes and in long translations.
                Box {
                    IconButton(onClick = { overflowExpanded = true }) {
                        Icon(
                            imageVector = SessionIcons.MoreVert,
                            contentDescription = stringResource(R.string.backup_more_actions),
                        )
                    }
                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { overflowExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.backup_prune_action)) },
                            enabled = enabled && state.entries.isNotEmpty(),
                            onClick = {
                                overflowExpanded = false
                                actions.onPrune(state.status?.keep ?: 5)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.backup_import_action)) },
                            enabled = enabled,
                            onClick = {
                                overflowExpanded = false
                                actions.onImport()
                            },
                        )
                    }
                }
            }
        }

        if (state.entries.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.backup_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(state.entries, key = { it.name }) { entry ->
            Box(modifier = Modifier.animateItem()) {
                EntryCard(
                    entry = entry,
                    enabled = enabled,
                    actions = actions,
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                TextButton(onClick = actions.onReinstallScript, enabled = reinstallEnabled) {
                    Text(stringResource(R.string.backup_reinstall_action))
                }
            }
        }
    }
    }

    state.restoreDialog?.let { entry ->
        RestoreDialog(
            entry = entry,
            onConfirm = { safety, packages -> actions.onConfirmRestore(entry, safety, packages) },
            onDismiss = actions.onDismissDialog,
        )
    }

    state.confirmDelete?.let { entry ->
        ConfirmDeleteDialog(
            entry = entry,
            onConfirm = { actions.onConfirmDelete(entry) },
            onDismiss = actions.onDismissDialog,
        )
    }

    if (state.restartRequired) {
        RestartDialog(
            onRestart = actions.onRestart,
            onDismiss = actions.onRestartHandled,
        )
    }
}

@Composable
private fun ResultCard(result: RunResult, undoAvailable: Boolean, onUndo: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column {
        Text(
            text = when (result) {
                is RunResult.Success -> result.summary
                is RunResult.Partial -> result.summary
                is RunResult.Failure -> stringResource(
                    R.string.backup_result_failure,
                    result.exitCode,
                    result.lastError,
                )
                RunResult.Cancelled -> stringResource(R.string.backup_cancel_action)
            },
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(16.dp),
        )
        if (undoAvailable && result is RunResult.Success) {
            TextButton(onClick = onUndo, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)) {
                Text(stringResource(R.string.backup_undo_restore_action))
            }
        }
        }
    }
}

@Composable
internal fun SwitchRow(text: String, checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                enabled = enabled,
                onValueChange = onCheckedChange,
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun EntryCard(entry: BackupEntry, enabled: Boolean, actions: BackupActions) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(
                        if (entry.kind == BackupKind.SAFETY) R.string.backup_kind_safety else R.string.backup_kind_backup,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "${entry.createdAt} · ${formatBytes(entry.sizeBytes)} · " +
                    pluralStringResource(R.plurals.backup_packages_value, entry.packages, entry.packages),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider()
            var overflowExpanded by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { actions.onRestore(entry) }, enabled = enabled) {
                    Text(stringResource(R.string.backup_restore_action))
                }
                // Verify, export and delete do not fit beside Restore on a narrow screen; they
                // move into an overflow menu so the row cannot squeeze or clip.
                Box {
                    IconButton(onClick = { overflowExpanded = true }, enabled = enabled) {
                        Icon(
                            imageVector = SessionIcons.MoreVert,
                            contentDescription = stringResource(R.string.backup_entry_actions, entry.name),
                        )
                    }
                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { overflowExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.backup_verify_action)) },
                            enabled = enabled,
                            onClick = {
                                overflowExpanded = false
                                actions.onVerify(entry)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.backup_export_action)) },
                            enabled = enabled,
                            onClick = {
                                overflowExpanded = false
                                actions.onExport(entry)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.backup_share_action)) },
                            enabled = enabled,
                            onClick = {
                                overflowExpanded = false
                                actions.onShare(entry)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.backup_delete_action)) },
                            enabled = enabled,
                            onClick = {
                                overflowExpanded = false
                                actions.onDelete(entry)
                            },
                        )
                    }
                }
            }
        }
    }
}
