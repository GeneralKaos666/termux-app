@file:OptIn(ExperimentalLayoutApi::class)

package com.termux.app.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.customization.component.ComponentLimits
import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.ui.liveRegionPolite

internal data class KeyEditTarget(
    val page: Int,
    val rowIndex: Int,
    val keyIndex: Int,
)

@Composable
internal fun ExtraKeyEditorDialog(
    initial: ExtraKeySpec,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    onSave: (ExtraKeySpec) -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var value by remember { mutableStateOf(initial.value) }
    var label by remember { mutableStateOf(initial.label.orEmpty()) }
    var isMacro by remember { mutableStateOf(initial.isMacro) }
    var popupEnabled by remember { mutableStateOf(initial.popup != null) }
    var popupValue by remember { mutableStateOf(initial.popup?.value.orEmpty()) }
    var popupLabel by remember { mutableStateOf(initial.popup?.label.orEmpty()) }
    var popupIsMacro by remember { mutableStateOf(initial.popup?.isMacro == true) }

    val valueInvalid = value.trim().isEmpty()
    val popupInvalid = popupEnabled && popupValue.trim().isEmpty()
    val valid = !valueInvalid && !popupInvalid

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(ExtraKeysEditorTags.KEY_DIALOG),
        title = { Text(stringResource(R.string.studio_extra_keys_key_editor_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
            ) {
                KeyModeSelector(
                    isMacro = isMacro,
                    onSelect = { isMacro = it },
                    keyTag = ExtraKeysEditorTags.KEY_MODE_KEY,
                    macroTag = ExtraKeysEditorTags.KEY_MODE_MACRO,
                    keyDescription = R.string.studio_extra_keys_mode_key_description,
                    macroDescription = R.string.studio_extra_keys_mode_macro_description,
                )
                Spacer(Modifier.height(8.dp))
                KeyValueField(
                    value = value,
                    onValueChange = { value = it },
                    labelRes = if (isMacro) {
                        R.string.studio_extra_keys_macro_value
                    } else {
                        R.string.studio_extra_keys_key_value
                    },
                    errorRes = if (isMacro) {
                        R.string.studio_extra_keys_macro_value_error
                    } else {
                        R.string.studio_extra_keys_key_value_error
                    },
                    invalid = valueInvalid,
                    valueTag = ExtraKeysEditorTags.KEY_VALUE,
                    errorTag = ExtraKeysEditorTags.KEY_VALUE_ERROR,
                )
                Spacer(Modifier.height(8.dp))
                KeyLabelField(
                    value = label,
                    onValueChange = { label = it },
                    labelRes = R.string.studio_extra_keys_key_label,
                    tag = ExtraKeysEditorTags.KEY_LABEL,
                )
                Spacer(Modifier.height(8.dp))
                StudioToggleRow(
                    text = R.string.studio_extra_keys_key_popup_toggle,
                    checked = popupEnabled,
                    onCheckedChange = { popupEnabled = it },
                    tag = ExtraKeysEditorTags.KEY_POPUP_TOGGLE,
                )
                if (popupEnabled) {
                    KeyModeSelector(
                        isMacro = popupIsMacro,
                        onSelect = { popupIsMacro = it },
                        keyTag = ExtraKeysEditorTags.KEY_POPUP_MODE_KEY,
                        macroTag = ExtraKeysEditorTags.KEY_POPUP_MODE_MACRO,
                        keyDescription = R.string.studio_extra_keys_popup_mode_key_description,
                        macroDescription = R.string.studio_extra_keys_popup_mode_macro_description,
                    )
                    Spacer(Modifier.height(8.dp))
                    KeyValueField(
                        value = popupValue,
                        onValueChange = { popupValue = it },
                        labelRes = if (popupIsMacro) {
                            R.string.studio_extra_keys_popup_macro_value
                        } else {
                            R.string.studio_extra_keys_key_popup_value
                        },
                        errorRes = if (popupIsMacro) {
                            R.string.studio_extra_keys_popup_macro_value_error
                        } else {
                            R.string.studio_extra_keys_key_popup_value_error
                        },
                        invalid = popupInvalid,
                        valueTag = ExtraKeysEditorTags.KEY_POPUP_VALUE,
                        errorTag = ExtraKeysEditorTags.KEY_POPUP_ERROR,
                    )
                    Spacer(Modifier.height(8.dp))
                    KeyLabelField(
                        value = popupLabel,
                        onValueChange = { popupLabel = it },
                        labelRes = R.string.studio_extra_keys_key_popup_label,
                        tag = ExtraKeysEditorTags.KEY_POPUP_LABEL,
                    )
                }
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(
                        onClick = onMoveLeft,
                        enabled = canMoveLeft,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(ExtraKeysEditorTags.KEY_MOVE_LEFT),
                    ) {
                        Text(stringResource(R.string.studio_extra_keys_key_move_left))
                    }
                    TextButton(
                        onClick = onMoveRight,
                        enabled = canMoveRight,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(ExtraKeysEditorTags.KEY_MOVE_RIGHT),
                    ) {
                        Text(stringResource(R.string.studio_extra_keys_key_move_right))
                    }
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(ExtraKeysEditorTags.KEY_DELETE),
                    ) {
                        Text(stringResource(R.string.studio_extra_keys_key_delete))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val popup = if (popupEnabled) {
                        ExtraKeySpec(
                            value = popupValue.trim(),
                            label = popupLabel.trim().takeIf { it.isNotEmpty() },
                            isMacro = popupIsMacro,
                        )
                    } else {
                        null
                    }
                    onSave(
                        ExtraKeySpec(
                            value = value.trim(),
                            label = label.trim().takeIf { it.isNotEmpty() },
                            popup = popup,
                            isMacro = isMacro,
                        ),
                    )
                },
                enabled = valid,
                modifier = Modifier.testTag(ExtraKeysEditorTags.KEY_SAVE),
            ) {
                Text(stringResource(R.string.studio_extra_keys_key_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag(ExtraKeysEditorTags.KEY_CANCEL),
            ) {
                Text(stringResource(R.string.studio_extra_keys_key_cancel))
            }
        },
    )
}

@Composable
private fun KeyValueField(
    value: String,
    onValueChange: (String) -> Unit,
    labelRes: Int,
    errorRes: Int,
    invalid: Boolean,
    valueTag: String,
    errorTag: String,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { next ->
            onValueChange(next.take(ComponentLimits.MAX_KEY_VALUE_LENGTH))
        },
        label = { Text(stringResource(labelRes)) },
        singleLine = true,
        isError = invalid,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(valueTag),
    )
    if (invalid) {
        Text(
            text = stringResource(errorRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier
                .fillMaxWidth()
                .liveRegionPolite()
                .testTag(errorTag),
        )
    }
}

@Composable
private fun KeyLabelField(
    value: String,
    onValueChange: (String) -> Unit,
    labelRes: Int,
    tag: String,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { next ->
            onValueChange(next.take(ComponentLimits.MAX_KEY_LABEL_LENGTH))
        },
        label = { Text(stringResource(labelRes)) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
    )
}

@Composable
private fun KeyModeSelector(
    isMacro: Boolean,
    onSelect: (Boolean) -> Unit,
    keyTag: String,
    macroTag: String,
    keyDescription: Int,
    macroDescription: Int,
) {
    val keyContentDescription = stringResource(keyDescription)
    val macroContentDescription = stringResource(macroDescription)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = !isMacro,
            onClick = { onSelect(false) },
            label = { Text(stringResource(R.string.studio_extra_keys_mode_key)) },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics { contentDescription = keyContentDescription }
                .testTag(keyTag),
        )
        FilterChip(
            selected = isMacro,
            onClick = { onSelect(true) },
            label = { Text(stringResource(R.string.studio_extra_keys_mode_macro)) },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics { contentDescription = macroContentDescription }
                .testTag(macroTag),
        )
    }
}
