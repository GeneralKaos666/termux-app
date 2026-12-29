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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.termux.app.domain.customization.component.ExtraKeysGlyphSet
import com.termux.app.domain.customization.component.ExtraKeysPage
import com.termux.app.domain.customization.component.ValidationIssue
import com.termux.app.ui.theme.ShellConfirmDialog

internal fun ExtraKeysGlyphSet.labelRes(): Int = when (this) {
    ExtraKeysGlyphSet.DEFAULT -> R.string.studio_extra_keys_glyph_set_default
    ExtraKeysGlyphSet.ARROWS_ONLY -> R.string.studio_extra_keys_glyph_set_arrows_only
    ExtraKeysGlyphSet.ARROWS_ALL -> R.string.studio_extra_keys_glyph_set_arrows_all
    ExtraKeysGlyphSet.ALL -> R.string.studio_extra_keys_glyph_set_all
    ExtraKeysGlyphSet.NONE -> R.string.studio_extra_keys_glyph_set_none
    ExtraKeysGlyphSet.SYMBOLS -> R.string.studio_extra_keys_glyph_set_symbols
    ExtraKeysGlyphSet.TRIANGLES -> R.string.studio_extra_keys_glyph_set_triangles
}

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
    var confirmUseSource by rememberSaveable { mutableStateOf(false) }
    var editTarget by rememberSaveable(stateSaver = KeyEditTargetSaver) {
        mutableStateOf<KeyEditTarget?>(null)
    }
    val lastPage = remember { mutableStateOf(page) }

    LaunchedEffect(page) {
        if (lastPage.value != page) {
            lastPage.value = page
            confirmUseSource = false
            editTarget = null
        }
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

    fun moveKey(target: KeyEditTarget, delta: Int, updated: ExtraKeySpec? = null) {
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
                            if (updated != null) mutable[target.keyIndex] = updated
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
        StudioAddActionButton(
            text = R.string.studio_extra_keys_add_row,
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
        )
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

        fun updateGlyphSet(glyphSet: ExtraKeysGlyphSet?) {
            state.update { current ->
                current.copy(extraKeys = current.extraKeys.copy(glyphSet = glyphSet))
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.studio_extra_keys_glyph_set_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.testTag(ExtraKeysEditorTags.GLYPH_SET_TITLE),
        )
        Text(
            text = stringResource(R.string.studio_extra_keys_glyph_set_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val followLabel = stringResource(R.string.studio_extra_keys_glyph_set_follow)
            FilterChip(
                selected = customization.glyphSet == null,
                onClick = { updateGlyphSet(null) },
                label = { Text(followLabel) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(ExtraKeysEditorTags.glyphSet(null)),
            )
            ExtraKeysGlyphSet.entries.forEach { glyphSet ->
                FilterChip(
                    selected = customization.glyphSet == glyphSet,
                    onClick = { updateGlyphSet(glyphSet) },
                    label = { Text(stringResource(glyphSet.labelRes())) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(ExtraKeysEditorTags.glyphSet(glyphSet)),
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        ExtraKeysStyleEditor(state = state, onPickColor = onPickColor)
    }

    if (confirmUseSource) {
        ShellConfirmDialog(
            title = stringResource(R.string.studio_extra_keys_clear_title, page),
            message = stringResource(R.string.studio_extra_keys_clear_message),
            confirmLabel = stringResource(R.string.studio_extra_keys_clear_confirm),
            dismissLabel = stringResource(R.string.studio_extra_keys_key_cancel),
            onConfirm = {
                confirmUseSource = false
                state.clearExtraKeysPage(page)
            },
            onDismiss = { confirmUseSource = false },
            confirmModifier = Modifier.testTag(ExtraKeysEditorTags.USE_SOURCE_CONFIRM),
            dismissModifier = Modifier.testTag(ExtraKeysEditorTags.USE_SOURCE_CANCEL),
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
                        onMoveLeft = { updated -> moveKey(target, -1, updated) },
                        onMoveRight = { updated -> moveKey(target, 1, updated) },
                        onDelete = { deleteKey(target) },
                        onDismiss = { editTarget = null },
                    )
                }
            }
        }
    }
}
