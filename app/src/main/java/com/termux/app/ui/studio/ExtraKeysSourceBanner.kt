package com.termux.app.ui.studio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.customization.component.ValidationIssue
import com.termux.app.domain.keys.ExtraKeysLayoutSource

@Composable
internal fun ExtraKeysSourceBanner(
    page: Int,
    source: ExtraKeysLayoutSource,
    propertyPresent: Boolean,
    appPagePresent: Boolean,
    presetSelected: Boolean,
    propertyError: Boolean = false,
    onUseSource: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag(ExtraKeysEditorTags.SOURCE_BANNER),
    ) {
        Text(
            text = stringResource(
                R.string.studio_extra_keys_source_label,
                stringResource(source.labelRes()),
            ),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.testTag(ExtraKeysEditorTags.SOURCE_TEXT),
        )
        val note = when {
            !appPagePresent && propertyPresent && propertyError ->
                R.string.studio_extra_keys_property_invalid_note
            !appPagePresent && propertyPresent -> R.string.studio_extra_keys_property_note
            appPagePresent && propertyPresent && presetSelected ->
                R.string.studio_extra_keys_precedence_note
            appPagePresent && propertyPresent -> R.string.studio_extra_keys_property_precedence_note
            appPagePresent && presetSelected -> R.string.studio_extra_keys_preset_precedence_note
            else -> null
        }
        if (note != null) {
            Text(
                text = stringResource(note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .testTag(ExtraKeysEditorTags.SOURCE_NOTE),
            )
        }
        if (appPagePresent) {
            OutlinedButton(
                onClick = onUseSource,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .padding(top = 4.dp)
                    .testTag(ExtraKeysEditorTags.USE_SOURCE),
            ) {
                Text(stringResource(R.string.studio_extra_keys_use_source))
            }
        }
    }
}

@Composable
internal fun InlineValidationText(issue: ValidationIssue) {
    Text(
        text = validationMessage(issue),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .testTag(ExtraKeysEditorTags.error(issue.path)),
    )
}

private fun ExtraKeysLayoutSource.labelRes(): Int = when (this) {
    ExtraKeysLayoutSource.APP_LAYOUT -> R.string.studio_extra_keys_source_app
    ExtraKeysLayoutSource.PROPERTY -> R.string.studio_extra_keys_source_property
    ExtraKeysLayoutSource.PRESET -> R.string.studio_extra_keys_source_preset
    ExtraKeysLayoutSource.DEFAULT -> R.string.studio_extra_keys_source_default
}
