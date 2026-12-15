package com.termux.app.ui.appearance

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
    onChange: (Int) -> Unit,
) {
    var sliderValue by remember(value) { mutableFloatStateOf(value.toFloat()) }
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
        onChange = { sliderValue = it },
        onCommit = {
            val chosen = sliderValue.toInt()
            if (chosen != value) onChange(chosen)
        },
    )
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
    onChange: (Float) -> Unit,
    onCommit: () -> Unit,
) {
    val sliderValue = currentValue()
    val titleText = stringResource(title)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(titleText, modifier = Modifier.weight(1f))
        Text(
            text = "${sliderValue.toInt()}$unit",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
        onValueChange = onChange,
        onValueChangeFinished = onCommit,
        modifier = Modifier
            .testTag(tag)
            .semantics { contentDescription = titleText },
    )
}

@Composable
internal fun ToggleRow(title: Int, summary: Int, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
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
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
internal fun MarginRow(enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = enabled, role = Role.Switch, onValueChange = onChange)
            .testTag(AppearanceTags.DISPLAY_MARGIN),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.termux_terminal_view_terminal_margin_adjustment_title))
            Text(
                text = stringResource(
                    if (enabled) {
                        R.string.termux_terminal_view_terminal_margin_adjustment_on
                    } else {
                        R.string.termux_terminal_view_terminal_margin_adjustment_off
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = enabled, onCheckedChange = null)
    }
}

@Composable
internal fun ActionBar(enabled: Boolean, onReset: () -> Unit, onApply: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onReset, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.appearance_action_reset))
        }
        Button(
            onClick = onApply,
            enabled = enabled,
            modifier = Modifier.testTag(AppearanceTags.ACTION_APPLY),
        ) { Text(stringResource(R.string.appearance_action_apply)) }
    }
}
