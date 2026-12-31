package com.termux.app.ui.backup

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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.data.backup.DependencyStatus
import com.termux.app.data.backup.ProvisionResult
import com.termux.app.domain.backup.BackupCommand
import com.termux.app.domain.backup.BackupEntry
import com.termux.app.domain.backup.BackupRunState
import com.termux.app.ui.ScreenScaffold
import com.termux.app.ui.liveRegionPolite
import com.termux.app.ui.sessions.SessionIcons
import com.termux.app.ui.theme.ShellConfirmDialog

/** Test tag of the backup screen's main scroll list. */
internal const val BackupListTag = "backup_list"

/** Actions the screen offers; the activity wires them to the view model and transfer pickers. */
data class BackupActions(
    val onCreate: (BackupCommand.Backup) -> Unit,
    val onRestore: (BackupEntry) -> Unit,
    val onConfirmRestore: () -> Unit,
    val onDeclineRestore: () -> Unit,
    val onConfirmAutorun: () -> Unit,
    val onDeclineAutorun: () -> Unit,
    val onDelete: (BackupEntry) -> Unit,
    val onExport: (BackupEntry) -> Unit,
    val onShare: (BackupEntry) -> Unit,
    val onConfirmDelete: (BackupEntry) -> Unit,
    val onDismissDialog: () -> Unit,
    val onCancelTransfer: () -> Unit,
    val onImport: () -> Unit,
    val onCancel: () -> Unit,
    val onRetry: () -> Unit,
    val onReinstallScript: () -> Unit,
    val onGrantStorage: () -> Unit,
    val onInstallDependencies: () -> Unit,
    val onRestart: () -> Unit,
    val onRestartHandled: () -> Unit,
)

/** The backup screen: status, dependency card, create form and backup entries. */
@Composable
fun BackupScreen(
    state: BackupUiState,
    actions: BackupActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onHelp: (() -> Unit)? = null,
) {
    val idle = !state.busy && !state.loading && state.transfer?.running != true
    val cliEnabled = idle &&
        state.provision !is ProvisionResult.Failed &&
        state.dependency == DependencyStatus.Ready
    val reinstallEnabled = idle
    val localBackend = state.status?.backend == "local"
    val transfersEnabled = localBackend && idle && state.provision !is ProvisionResult.Failed

    ScreenScaffold(
        title = stringResource(R.string.title_activity_backup),
        onBack = onBack,
        modifier = modifier,
        onHelp = onHelp,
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
                        modifier = Modifier.liveRegionPolite(),
                    )
                }
            }

            state.result?.let { result ->
                item(key = "flow_result") { ResultCard(result) }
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
                    enabled = idle,
                )
            }

            state.dependency?.let { dependency ->
                if (dependency != DependencyStatus.Ready) {
                    item(key = "flow_dependency") {
                        DependencyCard(
                            dependency = dependency,
                            installing = state.installingDependencies,
                            enabled = idle && !state.installingDependencies,
                            onInstall = actions.onInstallDependencies,
                            onCancel = actions.onCancel,
                        )
                    }
                }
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
                        ) { stage -> strings.phase(stage) }
                    }
                }
            }

            item(key = "flow_create") {
                CreateCard(state = state, enabled = cliEnabled, onCreate = actions.onCreate)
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
                    TextButton(onClick = actions.onRetry, enabled = idle) {
                        Text(stringResource(R.string.backup_refresh_action))
                    }
                    if (localBackend || state.status == null) {
                        OverflowMenu(
                            expanded = overflowExpanded,
                            onExpand = { overflowExpanded = true },
                            onDismiss = { overflowExpanded = false },
                            contentDescription = stringResource(R.string.backup_more_actions),
                            enabled = (localBackend && transfersEnabled) || reinstallEnabled,
                        ) {
                            if (localBackend) {
                                OverflowMenuItem(
                                    labelRes = R.string.backup_import_action,
                                    enabled = transfersEnabled,
                                ) {
                                    overflowExpanded = false
                                    actions.onImport()
                                }
                            }
                            OverflowMenuItem(
                                labelRes = R.string.backup_reinstall_action,
                                enabled = reinstallEnabled,
                            ) {
                                overflowExpanded = false
                                actions.onReinstallScript()
                            }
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
                        enabled = cliEnabled,
                        transfersEnabled = transfersEnabled,
                        actions = actions,
                    )
                }
            }

        }
    }

    state.restorePlan?.let { plan ->
        RestorePlanDialog(
            plan = plan,
            onConfirm = actions.onConfirmRestore,
            onDismiss = actions.onDeclineRestore,
        )
    }

    state.autorunFiles?.let { files ->
        AutorunDialog(
            files = files,
            onConfirm = actions.onConfirmAutorun,
            onDismiss = actions.onDeclineAutorun,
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
private fun ResultCard(result: RunResult) {
    Card(modifier = Modifier.fillMaxWidth()) {
        when (result) {
            is RunResult.Failure -> {
                var detailsExpanded by remember(result) { mutableStateOf(false) }
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.backup_command_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.liveRegionPolite(),
                    )
                    Text(
                        text = stringResource(R.string.backup_result_failure_guidance),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = { detailsExpanded = !detailsExpanded },
                        modifier = Modifier.testTag("backup_failure_details_toggle"),
                    ) {
                        Text(
                            stringResource(
                                if (detailsExpanded) {
                                    R.string.backup_result_failure_details_hide
                                } else {
                                    R.string.backup_result_failure_details_show
                                },
                            ),
                        )
                    }
                    if (detailsExpanded) {
                        Text(
                            text = stringResource(R.string.backup_result_failure_exit_code, result.exitCode),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (result.lastError.isNotBlank()) {
                            Text(
                                text = result.lastError,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
            else -> Text(
                text = when (result) {
                    is RunResult.Success -> result.summary
                    is RunResult.Partial -> result.summary
                    RunResult.Cancelled -> stringResource(R.string.backup_result_cancelled)
                    is RunResult.Failure -> error("handled above")
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp),
            )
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
private fun EntryCard(
    entry: BackupEntry,
    enabled: Boolean,
    transfersEnabled: Boolean,
    actions: BackupActions,
) {
    val title = backupTitle(entry.name, entry.label)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            if (entry.label.isNotBlank()) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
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
                OverflowMenu(
                    expanded = overflowExpanded,
                    onExpand = { overflowExpanded = true },
                    onDismiss = { overflowExpanded = false },
                    contentDescription = stringResource(R.string.backup_entry_actions, title),
                    enabled = enabled || transfersEnabled,
                ) {
                    if (transfersEnabled) {
                        OverflowMenuItem(R.string.backup_export_action, enabled = true) {
                            overflowExpanded = false
                            actions.onExport(entry)
                        }
                        OverflowMenuItem(R.string.backup_share_action, enabled = true) {
                            overflowExpanded = false
                            actions.onShare(entry)
                        }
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
