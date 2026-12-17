package com.termux.app.ui.snippets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CornerBasedShape
import com.termux.R
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.domain.snippets.MAX_SNIPPETS
import com.termux.app.domain.snippets.Snippet
import com.termux.app.ui.ScreenScaffold
import com.termux.app.ui.fillColor
import com.termux.app.ui.materialIcon
import com.termux.app.ui.partContentColor
import com.termux.app.ui.partOutlineColor
import com.termux.app.ui.partShape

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
    ) { bodyModifier ->
        Column(modifier = bodyModifier) {
        if (state.items.isEmpty()) {
            Text(
                text = stringResource(R.string.snippets_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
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
            Button(onClick = { state.addBlank() }, enabled = !state.atLimit) {
                Text(stringResource(R.string.snippets_add))
            }
            Button(onClick = onApply, enabled = state.dirty) {
                Text(stringResource(R.string.snippets_apply))
            }
        }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.snippets_discard_title)) },
            text = { Text(stringResource(R.string.snippets_discard_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onDiscard()
                }) {
                    Text(stringResource(R.string.appearance_action_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) {
                    Text(stringResource(R.string.appearance_action_cancel))
                }
            },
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
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = SnippetsIcons.Delete,
                contentDescription = stringResource(R.string.snippets_delete),
            )
        }
    }
}

/** A row of quick-insert chips for the shell, drawn above the extra-keys grid. */
@Composable
fun SnippetChipsRow(
    items: List<Snippet>,
    onInsert: (String) -> Unit,
    modifier: Modifier = Modifier,
    style: ResolvedPartStyle? = null,
) {
    if (items.isEmpty()) return
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(items, key = { it.id.ifEmpty { it.label } }) { snippet ->
            if (style == null) {
                AssistChip(
                    onClick = { onInsert(snippet.command) },
                    label = { Text(snippet.label) },
                )
            } else {
                StyledSnippetChip(
                    label = snippet.label,
                    onClick = { onInsert(snippet.command) },
                    style = style,
                )
            }
        }
    }
}

/** The concrete visual properties a resolved snippet-chip style applies to [AssistChip]. */
internal data class SnippetChipVisual(
    val fontSize: TextUnit,
    val containerColor: Color,
    val labelColor: Color,
    val shape: CornerBasedShape,
    val border: BorderStroke?,
)

internal fun snippetChipVisual(style: ResolvedPartStyle): SnippetChipVisual = SnippetChipVisual(
    fontSize = style.size.sp,
    containerColor = style.fillColor(),
    labelColor = style.partContentColor(),
    shape = style.partShape(),
    border = if (style.outlineWidthDp > 0) {
        BorderStroke(style.outlineWidthDp.dp, style.partOutlineColor())
    } else {
        null
    },
)

/** A snippet chip with the resolved extra-key snippet-chip colours, shape and label size. */
@Composable
private fun StyledSnippetChip(
    label: String,
    onClick: () -> Unit,
    style: ResolvedPartStyle,
) {
    val visual = snippetChipVisual(style)
    AssistChip(
        onClick = onClick,
        label = { Text(label, fontSize = visual.fontSize) },
        shape = visual.shape,
        colors = AssistChipDefaults.assistChipColors(
            containerColor = visual.containerColor,
            labelColor = visual.labelColor,
        ),
        border = visual.border,
    )
}

/** Material "delete" glyph, used by a snippet row. */
private object SnippetsIcons {
    val Delete: ImageVector = materialIcon(
        "Delete",
        "M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z",
    )
}
