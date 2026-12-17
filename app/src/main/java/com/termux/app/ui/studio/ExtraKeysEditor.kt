@file:OptIn(ExperimentalLayoutApi::class)

package com.termux.app.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.data.keys.EXTRA_KEYS_PAGE_1
import com.termux.app.data.keys.EXTRA_KEYS_PAGE_2
import com.termux.app.data.keys.ExtraKeysSourceSnapshot
import com.termux.app.data.keys.extraKeysSourceFor
import com.termux.app.domain.customization.component.ComponentLimits
import com.termux.app.domain.customization.component.ExtraKeySpec
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.domain.customization.component.ValidationIssue

@Composable
internal fun ExtraKeysEditor(
    state: StudioState,
    errors: List<ValidationIssue>,
    pageCount: Int,
    onPickColor: (Int, (Int) -> Unit) -> Unit,
    sourceSnapshot: ExtraKeysSourceSnapshot,
    selectedPage: Int = EXTRA_KEYS_PAGE_1,
    onPageSelected: (Int) -> Unit = {},
) {
    val page = if (selectedPage == EXTRA_KEYS_PAGE_2) EXTRA_KEYS_PAGE_2 else EXTRA_KEYS_PAGE_1
    val draft = state.draft
    val customization = draft.extraKeys
    val effectivePage = customization.seededPage(page, sourceSnapshot)
    val pagePath = "extraKeys.page$page"
    val source = extraKeysSourceFor(customization, page, sourceSnapshot)
    val propertyPresent = if (page == EXTRA_KEYS_PAGE_2) {
        sourceSnapshot.propertyPage2Present
    } else {
        sourceSnapshot.propertyPage1Present
    }
    val propertyError = if (page == EXTRA_KEYS_PAGE_2) {
        sourceSnapshot.propertyPage2Error
    } else {
        sourceSnapshot.propertyPage1Error
    }
    val appPagePresent = if (page == EXTRA_KEYS_PAGE_2) {
        customization.page2 != null
    } else {
        customization.page1 != null
    }
    val presetSelected = if (page == EXTRA_KEYS_PAGE_2) {
        sourceSnapshot.presetPage2Selected
    } else {
        sourceSnapshot.presetPage1Selected
    }
    var confirmUseSource by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<KeyEditTarget?>(null) }

    LaunchedEffect(page) {
        confirmUseSource = false
        editTarget = null
    }

    fun updatePage(transform: (ExtraKeysPage) -> ExtraKeysPage) {
        state.update { current ->
            val extraKeys = current.extraKeys
            val base = extraKeys.seededPage(page, sourceSnapshot)
            val updated = transform(base)
            current.copy(
                extraKeys = if (page == EXTRA_KEYS_PAGE_2) {
                    extraKeys.copy(page2 = updated)
                } else {
                    extraKeys.copy(page1 = updated)
                },
            )
        }
        state.markExtraKeysPageEdited(page)
    }

    fun moveRow(from: Int, to: Int) {
        updatePage { current ->
            val rows = current.rows.toMutableList()
            if (from !in rows.indices || to !in rows.indices) return@updatePage current
            val row = rows.removeAt(from)
            rows.add(to, row)
            current.copy(rows = rows)
        }
    }

    fun updateKey(target: KeyEditTarget, transform: (ExtraKeySpec) -> ExtraKeySpec) {
        updatePage { current ->
            current.copy(
                rows = current.rows.mapIndexed { rowIndex, row ->
                    if (rowIndex != target.rowIndex) {
                        row
                    } else {
                        row.mapIndexed { keyIndex, key ->
                            if (keyIndex == target.keyIndex) transform(key) else key
                        }
                    }
                },
            )
        }
    }

    fun deleteKey(target: KeyEditTarget) {
        updatePage { current ->
            current.copy(
                rows = current.rows.mapIndexed { rowIndex, row ->
                    if (rowIndex == target.rowIndex) {
                        row.filterIndexed { keyIndex, _ -> keyIndex != target.keyIndex }
                    } else {
                        row
                    }
                },
            )
        }
        editTarget = null
    }

    fun moveKey(target: KeyEditTarget, delta: Int) {
        updatePage { current ->
            current.copy(
                rows = current.rows.mapIndexed { rowIndex, row ->
                    if (rowIndex != target.rowIndex) {
                        row
                    } else {
                        val to = target.keyIndex + delta
                        if (target.keyIndex !in row.indices || to !in row.indices) {
                            row
                        } else {
                            val mutable = row.toMutableList()
                            val key = mutable.removeAt(target.keyIndex)
                            mutable.add(to, key)
                            mutable
                        }
                    }
                },
            )
        }
        editTarget = null
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = page == EXTRA_KEYS_PAGE_1,
                onClick = { onPageSelected(EXTRA_KEYS_PAGE_1) },
                label = { Text(stringResource(R.string.studio_extra_keys_page_1)) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(ExtraKeysEditorTags.PAGE_1),
            )
            FilterChip(
                selected = page == EXTRA_KEYS_PAGE_2,
                onClick = { onPageSelected(EXTRA_KEYS_PAGE_2) },
                label = { Text(stringResource(R.string.studio_extra_keys_page_2)) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(ExtraKeysEditorTags.PAGE_2),
            )
        }
        if (pageCount <= 1 && page == EXTRA_KEYS_PAGE_2) {
            Text(
                text = stringResource(R.string.studio_extra_keys_page2_inactive),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .testTag(ExtraKeysEditorTags.PAGE2_INACTIVE),
            )
        }

        ExtraKeysSourceBanner(
            page = page,
            source = source,
            propertyPresent = propertyPresent,
            appPagePresent = appPagePresent,
            presetSelected = presetSelected,
            propertyError = propertyError,
            onUseSource = { confirmUseSource = true },
        )

        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.studio_extra_keys_layout_title),
            style = MaterialTheme.typography.titleMedium,
        )
        errors.filter { it.path == pagePath }.forEach { issue ->
            InlineValidationText(issue)
        }
        effectivePage.rows.forEachIndexed { rowIndex, row ->
            val rowPath = "$pagePath.row.$rowIndex"
            ExtraKeysRow(
                row = row,
                rowIndex = rowIndex,
                rowPath = rowPath,
                errors = errors,
                canMoveUp = rowIndex > 0,
                canMoveDown = rowIndex < effectivePage.rows.lastIndex,
                onMoveUp = { moveRow(rowIndex, rowIndex - 1) },
                onMoveDown = { moveRow(rowIndex, rowIndex + 1) },
                onDeleteRow = {
                    editTarget = null
                    updatePage { current ->
                        current.copy(
                            rows = current.rows.filterIndexed { index, _ ->
                                index != rowIndex
                            },
                        )
                    }
                },
                onAddKey = {
                    updatePage { current ->
                        current.copy(
                            rows = current.rows.mapIndexed { index, rowKeys ->
                                if (index == rowIndex) {
                                    rowKeys + ExtraKeySpec(value = "")
                                } else {
                                    rowKeys
                                }
                            },
                        )
                    }
                },
                onEditKey = { keyIndex ->
                    editTarget = KeyEditTarget(page, rowIndex, keyIndex)
                },
            )
        }
        if (effectivePage.rows.any { it.size >= ComponentLimits.MAX_KEYS_PER_ROW }) {
            Text(
                text = stringResource(
                    R.string.studio_extra_keys_key_limit,
                    ComponentLimits.MAX_KEYS_PER_ROW,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .testTag(ExtraKeysEditorTags.KEY_LIMIT),
            )
        }
        OutlinedButton(
            onClick = {
                updatePage { current ->
                    current.copy(rows = current.rows + listOf(emptyList<ExtraKeySpec>()))
                }
            },
            enabled = effectivePage.rows.size < ComponentLimits.MAX_KEY_ROWS,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(top = 8.dp)
                .testTag(ExtraKeysEditorTags.ADD_ROW),
        ) {
            Icon(ExtraKeysAddIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.studio_extra_keys_add_row))
        }
        if (effectivePage.rows.size >= ComponentLimits.MAX_KEY_ROWS) {
            Text(
                text = stringResource(
                    R.string.studio_extra_keys_row_limit,
                    ComponentLimits.MAX_KEY_ROWS,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .testTag(ExtraKeysEditorTags.ROW_LIMIT),
            )
        }

        Spacer(Modifier.height(12.dp))
        ExtraKeysStyleEditor(state = state, onPickColor = onPickColor)
    }

    if (confirmUseSource) {
        AlertDialog(
            onDismissRequest = { confirmUseSource = false },
            title = {
                Text(
                    stringResource(R.string.studio_extra_keys_clear_title, page),
                )
            },
            text = { Text(stringResource(R.string.studio_extra_keys_clear_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmUseSource = false
                        state.clearExtraKeysPage(page)
                    },
                    modifier = Modifier.testTag(ExtraKeysEditorTags.USE_SOURCE_CONFIRM),
                ) {
                    Text(stringResource(R.string.studio_extra_keys_clear_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmUseSource = false },
                    modifier = Modifier.testTag(ExtraKeysEditorTags.USE_SOURCE_CANCEL),
                ) {
                    Text(stringResource(R.string.studio_extra_keys_key_cancel))
                }
            },
        )
    }

    editTarget?.let { target ->
        if (target.page == page) {
            val targetRow = effectivePage.rows.getOrNull(target.rowIndex)
            val targetKey = targetRow?.getOrNull(target.keyIndex)
            if (targetKey != null) {
                key(target) {
                    ExtraKeyEditorDialog(
                        initial = targetKey,
                        canMoveLeft = target.keyIndex > 0,
                        canMoveRight = target.keyIndex < (targetRow.lastIndex),
                        onSave = { updated ->
                            updateKey(target) { updated }
                            editTarget = null
                        },
                        onMoveLeft = { moveKey(target, -1) },
                        onMoveRight = { moveKey(target, 1) },
                        onDelete = { deleteKey(target) },
                        onDismiss = { editTarget = null },
                    )
                }
            }
        }
    }
}
