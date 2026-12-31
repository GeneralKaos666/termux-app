package com.termux.app.ui.snippets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.snippets.MAX_SNIPPETS
import com.termux.app.domain.snippets.Snippet
import com.termux.app.ui.ScreenScaffold
import com.termux.app.ui.ShellIcons
import com.termux.app.ui.liveRegionPolite
import com.termux.app.ui.theme.ShellConfirmDialog
import kotlinx.coroutines.launch

/** Test tags for the Snippets editor. */
internal object SnippetsTags {
    const val EMPTY = "snippets_empty"
    const val UNSAVED = "snippets_unsaved"
}

/**
 * Editor for the saved snippets: one row per snippet with its label, its command and a delete
 * action, plus an add button and Apply. Edits are held by [SnippetsState] until Apply.
 */
@Composable
fun SnippetsScreen(
    state: SnippetsState,
    onApply: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = onDiscard,
    onHelp: (() -> Unit)? = null,
) {
    var confirmDiscard by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val deletedMessage = stringResource(R.string.snippets_deleted)
    val undoLabel = stringResource(R.string.snippets_undo)

    fun deleteSnippet(snippet: Snippet) {
        val index = state.items.indexOfFirst { it.id == snippet.id }
        if (index < 0) return
        state.remove(snippet.id)
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = deletedMessage,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                state.restoreRemoved(index, snippet)
            }
        }
    }

    // Back must not silently throw edits away; Apply is the only save.
    BackHandler(enabled = state.dirty) { confirmDiscard = true }

    ScreenScaffold(
        title = stringResource(R.string.snippets_title),
        onBack = {
            if (state.dirty) confirmDiscard = true else onBack()
        },
        modifier = modifier,
        onHelp = onHelp,
    ) { bodyModifier ->
        Column(modifier = bodyModifier) {
        if (state.items.isEmpty()) {
            // Keep the action row anchored while the empty message owns the remaining space.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.snippets_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag(SnippetsTags.EMPTY),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.items, key = { it.id }) { snippet ->
                    SnippetRow(
                        snippet = snippet,
                        onLabelChange = { state.updateLabel(snippet.id, it) },
                        onCommandChange = { state.updateCommand(snippet.id, it) },
                        onDelete = { deleteSnippet(snippet) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }

        if (state.atLimit) {
            Text(
                text = pluralStringResource(R.plurals.snippets_limit, MAX_SNIPPETS, MAX_SNIPPETS),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        if (state.dirty) {
            Text(
                text = stringResource(R.string.snippets_unsaved),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
                    .liveRegionPolite()
                    .testTag(SnippetsTags.UNSAVED),
            )
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )

        // Add and Apply stay together at the bottom next to the list they act on; clean lists
        // show no disabled Apply, and an empty list promotes Add to the primary action.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.items.isEmpty() && !state.dirty) {
                Button(onClick = { state.addBlank() }, enabled = !state.atLimit) {
                    Text(stringResource(R.string.snippets_add))
                }
            } else {
                OutlinedButton(onClick = { state.addBlank() }, enabled = !state.atLimit) {
                    Text(stringResource(R.string.snippets_add))
                }
            }
            if (state.dirty) {
                Button(onClick = onApply) {
                    Text(stringResource(R.string.snippets_apply))
                }
            }
        }
        }
    }

    if (confirmDiscard) {
        ShellConfirmDialog(
            title = stringResource(R.string.snippets_discard_title),
            message = stringResource(R.string.snippets_discard_message),
            confirmLabel = stringResource(R.string.appearance_action_discard),
            dismissLabel = stringResource(R.string.appearance_action_cancel),
            onConfirm = {
                confirmDiscard = false
                onDiscard()
            },
            onDismiss = { confirmDiscard = false },
        )
    }
}

@Composable
private fun SnippetRow(
    snippet: Snippet,
    onLabelChange: (String) -> Unit,
    onCommandChange: (String) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            OutlinedTextField(
                value = snippet.label,
                onValueChange = onLabelChange,
                label = { Text(stringResource(R.string.snippets_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = snippet.command,
                onValueChange = onCommandChange,
                label = { Text(stringResource(R.string.snippets_command)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            )
        }
        val deleteLabel = if (snippet.label.isBlank()) {
            stringResource(R.string.snippets_delete)
        } else {
            stringResource(R.string.snippets_delete_named, snippet.label)
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = ShellIcons.Delete,
                contentDescription = deleteLabel,
            )
        }
    }
}

