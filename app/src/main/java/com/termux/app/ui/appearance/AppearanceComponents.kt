package com.termux.app.ui.appearance

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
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
) {
    ShellConfirmDialog(
        title = stringResource(title),
        message = stringResource(message),
        confirmLabel = stringResource(confirmLabel),
        dismissLabel = stringResource(R.string.appearance_action_cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun AppearanceResetButton(label: Int, onClick: () -> Unit) {
    Spacer(Modifier.height(16.dp))
    OutlinedButton(onClick = onClick) {
        Text(stringResource(label))
    }
    Spacer(Modifier.height(16.dp))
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
