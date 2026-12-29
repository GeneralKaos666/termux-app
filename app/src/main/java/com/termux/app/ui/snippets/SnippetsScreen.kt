package com.termux.app.ui.snippets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.snippets.MAX_SNIPPETS
import com.termux.app.domain.snippets.Snippet
import com.termux.app.ui.ScreenScaffold
import com.termux.app.ui.ShellIcons
import com.termux.app.ui.theme.ShellConfirmDialog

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
            Text(
                text = stringResource(R.string.snippets_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
            // Consume the remaining height so Add and Apply sit at the same bottom edge they
            // occupy once rows exist, instead of jumping down after the first snippet is added.
            Spacer(Modifier.weight(1f))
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
                        onDelete = { state.remove(snippet.id) },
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

        // Add and Apply sit together at the bottom, next to the list they act on, instead of
        // splitting the two actions between the top and the bottom of the screen.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = { state.addBlank() }, enabled = !state.atLimit) {
                Text(stringResource(R.string.snippets_add))
            }
            Button(onClick = onApply, enabled = state.dirty) {
                Text(stringResource(R.string.snippets_apply))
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

