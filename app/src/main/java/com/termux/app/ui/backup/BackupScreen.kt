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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.data.backup.ProvisionResult
import com.termux.app.ui.ScreenScaffold
import com.termux.app.ui.liveRegionPolite
import com.termux.app.domain.backup.BackupCommand
import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupKind
import com.termux.app.domain.backup.BackupRunState
import com.termux.app.ui.sessions.SessionIcons
import com.termux.app.ui.theme.ShellConfirmDialog

/** Test tag of the backup screen's main scroll list. */
internal const val BackupListTag = "backup_list"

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
    val idle = !state.busy && !state.loading && state.transfer?.running != true
    val enabled = idle && state.provision !is ProvisionResult.Failed
    // Reinstall is the recovery path for a failed install, so it must stay enabled then.
    val reinstallEnabled = idle
    val context = androidx.compose.ui.platform.LocalContext.current
    var confirmPrune by rememberSaveable { mutableStateOf(false) }
    val pruneKeep = state.status?.keep ?: 5
    val pruneRemovals = pruneRemovalCount(state.entries, pruneKeep)

    ScreenScaffold(
        title = stringResource(R.string.title_activity_backup),
        onBack = onBack,
        modifier = modifier,
    ) { bodyModifier ->
    LazyColumn(
        modifier = bodyModifier.padding(horizontal = 16.dp).testTag(BackupListTag),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        state.message?.let { message ->
            item(key = "flow_message") {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.messageIsError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    // Announce a new message as it appears; the screen is otherwise silent.
                    modifier = Modifier.liveRegionPolite(),
                )
            }
        }

        state.result?.let { result ->
            item(key = "flow_result") {
                ResultCard(result, undoAvailable = state.undoSafety != null, onUndo = actions.onUndoRestore)
            }
        }

        state.transfer?.let { transfer ->
            item(key = "flow_transfer") { TransferCard(transfer, onCancel = actions.onCancelTransfer) }
        }

        if (state.loading) {
            item(key = "flow_loading") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            return@LazyColumn
        }

        item(key = "flow_status") {
            StatusCard(
                state.status,
                onGrantStorage = actions.onGrantStorage,
                onRetry = actions.onRetry,
                enabled = enabled,
            )
        }

        state.run?.state?.let { run ->
            if (run is BackupRunState.Running) {
                item(key = "flow_running") {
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

        item(key = "flow_create") {
            CreateCard(state = state, enabled = enabled, onCreate = actions.onCreate)
        }

        item(key = "flow_list_header") {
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
                OverflowMenu(
                    expanded = overflowExpanded,
                    onExpand = { overflowExpanded = true },
                    onDismiss = { overflowExpanded = false },
                    contentDescription = stringResource(R.string.backup_more_actions),
                ) {
                    OverflowMenuItem(
                        labelRes = R.string.backup_prune_action,
                        enabled = enabled && pruneRemovals > 0,
                    ) {
                        overflowExpanded = false
                        confirmPrune = true
                    }
                    OverflowMenuItem(
                        labelRes = R.string.backup_import_action,
                        enabled = enabled,
                    ) {
                        overflowExpanded = false
                        actions.onImport()
                    }
                }
            }
        }

        if (state.entries.isEmpty()) {
            item(key = "flow_empty") {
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

        item(key = "flow_reinstall") {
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

    if (confirmPrune) {
        val pruneMessage = if (pruneRemovals > 0) {
            pluralStringResource(
                R.plurals.backup_prune_dialog_message,
                pruneRemovals,
                pruneKeep,
                pruneRemovals,
            )
        } else {
            stringResource(R.string.backup_prune_none_message, pruneKeep)
        }
        ShellConfirmDialog(
            title = stringResource(R.string.backup_prune_dialog_title),
            message = pruneMessage,
            confirmLabel = stringResource(R.string.backup_prune_confirm),
            dismissLabel = stringResource(R.string.backup_cancel_action),
            onConfirm = {
                confirmPrune = false
                actions.onPrune(pruneKeep)
            },
            onDismiss = { confirmPrune = false },
        )
    }
}

/**
 * How many user backups the prune command will remove: only `termux_backup_*` entries count and a
 * keep value of 0 or less disables pruning, matching `backup_prune` in the script.
 */
internal fun pruneRemovalCount(entries: List<BackupEntry>, keep: Int): Int {
    if (keep <= 0) return 0
    val backups = entries.count { it.kind == BackupKind.BACKUP }
    return (backups - keep).coerceAtLeast(0)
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
        if (undoAvailable && (result is RunResult.Success || result is RunResult.Partial)) {
            TextButton(onClick = onUndo, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)) {
                Text(stringResource(R.string.backup_undo_restore_action))
            }
        }
        }
    }
}

@Composable
private fun OverflowMenu(
    expanded: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    contentDescription: String,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box {
        IconButton(onClick = onExpand, enabled = enabled) {
            Icon(
                imageVector = SessionIcons.MoreVert,
                contentDescription = contentDescription,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
            content()
        }
    }
}

@Composable
private fun OverflowMenuItem(
    labelRes: Int,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(labelRes)) },
        enabled = enabled,
        onClick = onClick,
    )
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
                text = entrySummary(entry),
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
                OverflowMenu(
                    expanded = overflowExpanded,
                    onExpand = { overflowExpanded = true },
                    onDismiss = { overflowExpanded = false },
                    contentDescription = stringResource(R.string.backup_entry_actions, entry.name),
                    enabled = enabled,
                ) {
                    OverflowMenuItem(R.string.backup_verify_action, enabled) {
                        overflowExpanded = false
                        actions.onVerify(entry)
                    }
                    OverflowMenuItem(R.string.backup_export_action, enabled) {
                        overflowExpanded = false
                        actions.onExport(entry)
                    }
                    OverflowMenuItem(R.string.backup_share_action, enabled) {
                        overflowExpanded = false
                        actions.onShare(entry)
                    }
                    OverflowMenuItem(R.string.backup_delete_action, enabled) {
                        overflowExpanded = false
                        actions.onDelete(entry)
                    }
                }
            }
        }
    }
}
