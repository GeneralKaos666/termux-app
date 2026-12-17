@file:OptIn(ExperimentalLayoutApi::class)

package com.termux.app.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.customization.component.ComponentLimits
import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ValidationIssue
import com.termux.app.ui.keys.QuickActionIcons
import com.termux.app.ui.materialIcon

internal val ExtraKeysAddIcon: ImageVector = materialIcon("Add", "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z")

private val DeleteIcon: ImageVector = materialIcon(
    "Delete",
    "M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z",
)

/** One editable extra-keys row with its reorder controls and key cells. */
@Composable
internal fun ExtraKeysRow(
    row: List<ExtraKeySpec>,
    rowIndex: Int,
    rowPath: String,
    errors: List<ValidationIssue>,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDeleteRow: () -> Unit,
    onAddKey: () -> Unit,
    onEditKey: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag(ExtraKeysEditorTags.row(rowIndex)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.studio_extra_keys_row_label, rowIndex + 1),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onMoveUp,
                enabled = canMoveUp,
                modifier = Modifier.testTag(ExtraKeysEditorTags.rowUp(rowIndex)),
            ) {
                Icon(
                    imageVector = QuickActionIcons.ChevronUp,
                    contentDescription = stringResource(
                        R.string.studio_extra_keys_row_up,
                        rowIndex + 1,
                    ),
                )
            }
            IconButton(
                onClick = onMoveDown,
                enabled = canMoveDown,
                modifier = Modifier.testTag(ExtraKeysEditorTags.rowDown(rowIndex)),
            ) {
                Icon(
                    imageVector = QuickActionIcons.ChevronDown,
                    contentDescription = stringResource(
                        R.string.studio_extra_keys_row_down,
                        rowIndex + 1,
                    ),
                )
            }
            IconButton(
                onClick = onDeleteRow,
                modifier = Modifier.testTag(ExtraKeysEditorTags.rowDelete(rowIndex)),
            ) {
                Icon(
                    imageVector = DeleteIcon,
                    contentDescription = stringResource(
                        R.string.studio_extra_keys_row_delete,
                        rowIndex + 1,
                    ),
                )
            }
        }
        if (row.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEachIndexed { keyIndex, key ->
                    val keyPath = "$rowPath.key.$keyIndex"
                    val keyErrors = errors.filter { it.path == keyPath }
                    val keyLabel = if (key.value.isBlank()) {
                        stringResource(R.string.studio_extra_keys_key_empty)
                    } else {
                        key.value
                    }
                    val keyDescription = stringResource(
                        R.string.studio_extra_keys_key_edit,
                        keyLabel,
                    )
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        OutlinedButton(
                            onClick = { onEditKey(keyIndex) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics {
                                    contentDescription = keyDescription
                                }
                                .testTag(ExtraKeysEditorTags.key(rowIndex, keyIndex)),
                        ) {
                            Column(verticalArrangement = Arrangement.Center) {
                                val primary = key.label?.takeIf { it.isNotBlank() }
                                    ?: keyLabel
                                Text(
                                    text = primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (key.label != null &&
                                    key.value.isNotBlank() &&
                                    key.label != key.value
                                ) {
                                    Text(
                                        text = key.value,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                key.popup?.let { popup ->
                                    val popupFallback = if (popup.value.isBlank()) {
                                        stringResource(R.string.studio_extra_keys_key_empty)
                                    } else {
                                        popup.value
                                    }
                                    val popupText = popup.label?.takeIf {
                                        it.isNotBlank()
                                    } ?: popupFallback
                                    Text(
                                        text = stringResource(
                                            R.string.studio_extra_keys_key_popup_summary,
                                            popupText,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        if (keyErrors.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .width(140.dp)
                                    .testTag(ExtraKeysEditorTags.error(keyPath)),
                            ) {
                                keyErrors.forEach { issue ->
                                    Text(
                                        text = validationMessage(issue),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        OutlinedButton(
            onClick = onAddKey,
            enabled = row.size < ComponentLimits.MAX_KEYS_PER_ROW,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .padding(top = 4.dp)
                .testTag(ExtraKeysEditorTags.addKey(rowIndex)),
        ) {
            Icon(ExtraKeysAddIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.studio_extra_keys_add_key))
        }
    }
}
