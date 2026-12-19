package com.termux.app.ui.appearance

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.ui.keys.QuickActionIcons
import com.termux.app.ui.theme.ShellConfirmDialog

@Composable
internal fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

@Composable
internal fun ChoiceChip(
    label: Int,
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(stringResource(label)) },
        modifier = modifier,
    )
}

@Composable
internal fun <T> EnumChipRow(
    entries: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    labelRes: (T) -> Int,
) {
    ChipRow {
        entries.forEach { entry ->
            ChoiceChip(
                label = labelRes(entry),
                selected = entry == selected,
                onClick = { onSelect(entry) },
            )
        }
    }
}

@Composable
internal fun AppearanceConfirmDialog(
    title: Int,
    message: Int,
    confirmLabel: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmModifier: Modifier = Modifier,
    dismissModifier: Modifier = Modifier,
) {
    ShellConfirmDialog(
        title = stringResource(title),
        message = stringResource(message),
        confirmLabel = stringResource(confirmLabel),
        dismissLabel = stringResource(R.string.appearance_action_cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        confirmModifier = confirmModifier,
        dismissModifier = dismissModifier,
    )
}

@Composable
internal fun AppearanceResetButton(
    label: Int,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Spacer(Modifier.height(16.dp))
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Text(stringResource(label))
    }
    Spacer(Modifier.height(16.dp))
}

/** The shared Discard/Apply bar pinned below every Appearance tab. */
@Composable
internal fun AppearanceApplyBar(
    hasChanges: Boolean,
    busy: Boolean,
    onDiscard: () -> Unit,
    onApply: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasChanges) {
                Text(
                    text = stringResource(R.string.appearance_unsaved_changes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp)
                        .testTag(AppearanceTags.UNSAVED_CHANGES),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            TextButton(
                onClick = onDiscard,
                enabled = hasChanges && !busy,
                modifier = Modifier.testTag(AppearanceTags.ACTION_DISCARD),
            ) {
                Text(stringResource(R.string.appearance_action_discard))
            }
            Button(
                onClick = onApply,
                enabled = hasChanges && !busy,
                modifier = Modifier.testTag(AppearanceTags.ACTION_APPLY),
            ) {
                Text(stringResource(R.string.appearance_action_apply))
            }
        }
    }
}

@Composable
internal fun AppearanceScrollableTab(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }),
        content = content,
    )
}

/**
 * An expandable Appearance category: title and current-value summary in the header, controls in
 * the body. Swatches, when supplied, preview the active colour scheme next to the summary.
 */
@Composable
internal fun CollapsibleSection(
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    swatches: List<Int> = emptyList(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val stateText = stringResource(
        if (expanded) R.string.appearance_section_expanded else R.string.appearance_section_collapsed,
    )
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = onToggle)
                .semantics {
                    role = Role.Button
                    stateDescription = stateText
                }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (swatches.isNotEmpty()) {
                        Row(modifier = Modifier.padding(end = 8.dp)) {
                            swatches.take(8).forEach { color ->
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(Color(color)),
                                )
                            }
                        }
                    }
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                imageVector = if (expanded) QuickActionIcons.ChevronDown else QuickActionIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded) {
            Column(
                modifier = Modifier.padding(bottom = 8.dp),
                content = content,
            )
        }
    }
}
