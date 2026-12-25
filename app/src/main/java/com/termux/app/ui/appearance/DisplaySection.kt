package com.termux.app.ui.appearance

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.termux.R

@Composable
internal fun LabeledSlider(
    tag: String,
    title: Int,
    summary: Int? = null,
    value: Int,
    range: IntRange,
    unit: String = "",
    enabled: Boolean = true,
    onChange: (Int) -> Unit,
) {
    var sliderValue by remember(value) { mutableFloatStateOf(value.toFloat()) }
    var editing by remember { mutableStateOf(false) }
    // The slider and both labels read the drag value in [SliderBlock]'s own scope: a drag
    // recomposes that block once per frame, and keeping the read out of this composable keeps the
    // surrounding form still.
    SliderBlock(
        tag = tag,
        title = title,
        summary = summary,
        unit = unit,
        currentValue = { sliderValue },
        range = range,
        enabled = enabled,
        onEditValue = { editing = true },
        onChange = { sliderValue = it },
        onCommit = {
            val chosen = sliderValue.toInt()
            if (chosen != value) onChange(chosen)
        },
    )
    if (editing) {
        ValueEditDialog(
            title = stringResource(title),
            initial = sliderValue.toInt().coerceIn(range.first, range.last),
            range = range,
            unit = unit,
            enabled = enabled,
            onConfirm = { chosen ->
                editing = false
                sliderValue = chosen.toFloat()
                if (chosen != value) onChange(chosen)
            },
            onDismiss = { editing = false },
        )
    }
}

/** The slider plus its live labels; recomposes per drag frame, independently of the form. */
@Composable
private fun SliderBlock(
    tag: String,
    title: Int,
    summary: Int?,
    unit: String,
    currentValue: () -> Float,
    range: IntRange,
    enabled: Boolean,
    onEditValue: () -> Unit,
    onChange: (Float) -> Unit,
    onCommit: () -> Unit,
) {
    val sliderValue = currentValue()
    val titleText = stringResource(title)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
    ) {
        Text(titleText, modifier = Modifier.weight(1f))
        val valueText = "${sliderValue.toInt()}$unit"
        Surface(
            onClick = onEditValue,
            enabled = enabled,
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
                .testTag("${tag}_value")
                .semantics { contentDescription = "$titleText: $valueText" },
        ) {
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
    if (summary != null) {
        val summaryText = stringResource(summary)
        Text(
            text = if (summaryText.contains("%1\$s")) {
                stringResource(summary, sliderValue.toInt().toString())
            } else {
                summaryText
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val minValue = range.first.toFloat()
    val maxValue = range.last.toFloat()
    val shownValue = sliderValue.coerceIn(minValue, maxValue)
    val sliderState = rememberSliderState(shownValue, trackRange = minValue..maxValue)
    sliderState.value = shownValue
    Slider(
        state = sliderState,
        enabled = enabled,
        onValueChange = onChange,
        onValueChangeFinished = onCommit,
        modifier = Modifier
            .testTag(tag)
            .semantics { contentDescription = titleText },
    )
}

@Composable
private fun ValueEditDialog(
    title: String,
    initial: Int,
    range: IntRange,
    unit: String,
    enabled: Boolean,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember(initial) { mutableStateOf(initial.toString()) }
    val parsed = text.trim().toIntOrNull()
    val valid = parsed != null && parsed in range
    val showError = text.isNotBlank() && !valid
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { next ->
                    if (next.length <= 6 && next.all { it.isDigit() || it == '-' }) text = next
                },
                singleLine = true,
                enabled = enabled,
                isError = showError,
                label = { Text(stringResource(R.string.appearance_value_edit_value)) },
                suffix = if (unit.isNotBlank()) {
                    { Text(unit.trim()) }
                } else {
                    null
                },
                supportingText = if (showError) {
                    {
                        Text(
                            stringResource(
                                R.string.appearance_value_edit_error,
                                range.first,
                                range.last,
                            ),
                        )
                    }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (range.first < 0) KeyboardType.Text else KeyboardType.Number,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(AppearanceTags.VALUE_EDIT_FIELD),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { parsed?.let(onConfirm) },
                enabled = enabled && valid,
                modifier = Modifier.testTag(AppearanceTags.VALUE_EDIT_CONFIRM),
            ) {
                Text(stringResource(R.string.appearance_action_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag(AppearanceTags.VALUE_EDIT_CANCEL),
            ) {
                Text(stringResource(R.string.appearance_action_cancel))
            }
        },
    )
}

@Composable
internal fun ToggleRow(
    title: Int,
    summary: Int,
    checked: Boolean,
    tag: String,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(title))
            Text(
                text = stringResource(summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = null)
    }
}

@Composable
internal fun MarginRow(enabled: Boolean, onChange: (Boolean) -> Unit) {
    ToggleRow(
        title = R.string.termux_terminal_view_terminal_margin_adjustment_title,
        summary = if (enabled) {
            R.string.termux_terminal_view_terminal_margin_adjustment_on
        } else {
            R.string.termux_terminal_view_terminal_margin_adjustment_off
        },
        checked = enabled,
        tag = AppearanceTags.DISPLAY_MARGIN,
        onChange = onChange,
    )
}
