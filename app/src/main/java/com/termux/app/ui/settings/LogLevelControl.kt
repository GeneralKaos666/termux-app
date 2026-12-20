package com.termux.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.settings.LogLevels
import com.termux.app.ui.keys.QuickActionIcons
import com.termux.shared.logger.Logger

/** Builds the "level (default)" label function from the current context. */
@Composable
internal fun rememberLogLevelLabel(): (Int) -> String {
    val context = LocalContext.current
    return remember(context) { { value -> Logger.getLogLevelLabel(context, value, true) } }
}

/** The log-level row and picker, shared by Advanced and the companion app screens. */
@Composable
internal fun LogLevelSetting(
    value: Int,
    label: (Int) -> String,
    onChoose: (Int) -> Unit,
    enabled: Boolean = true,
    rowTestTag: String = AdvancedTags.LOG_LEVEL,
    optionTestTag: (Int) -> String = AdvancedTags::logLevelOption,
) {
    var showDialog by remember { mutableStateOf(false) }
    LogLevelRow(
        value = value,
        label = label,
        onClick = { showDialog = true },
        enabled = enabled,
        rowTestTag = rowTestTag,
        optionTestTag = optionTestTag,
    )
    if (showDialog && enabled) {
        LogLevelDialog(
            selected = value,
            label = label,
            onConfirm = {
                onChoose(it)
                showDialog = false
            },
            onDismiss = { showDialog = false },
            optionTestTag = optionTestTag,
        )
    }
}

/** The log-level row shared by Advanced and the companion app screens. */
@Composable
internal fun LogLevelRow(
    value: Int,
    label: (Int) -> String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    rowTestTag: String = AdvancedTags.LOG_LEVEL,
    optionTestTag: (Int) -> String = AdvancedTags::logLevelOption,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag(rowTestTag)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.termux_log_level_title))
            Text(
                text = label(value),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = QuickActionIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(24.dp)
                .testTag("${rowTestTag}_chevron"),
        )
    }
}

/** The log-level picker: OK commits the local selection, Cancel reverts it. */
@Composable
internal fun LogLevelDialog(
    selected: Int,
    label: (Int) -> String,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
    optionTestTag: (Int) -> String = AdvancedTags::logLevelOption,
) {
    var choice by remember(selected) { mutableIntStateOf(selected) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.termux_log_level_title)) },
        text = {
            Column {
                LogLevels.VALUES.forEach { value ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = value == choice,
                                role = Role.RadioButton,
                                onClick = { choice = value },
                            )
                            .testTag(optionTestTag(value)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == choice, onClick = null)
                        Text(label(value))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(choice) }) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}
