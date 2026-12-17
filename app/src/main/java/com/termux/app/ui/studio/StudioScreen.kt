package com.termux.app.ui.studio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.data.keys.EXTRA_KEYS_PAGE_1
import com.termux.app.data.keys.ExtraKeysSourceSnapshot
import com.termux.app.domain.customization.component.validateComponentCustomization
import com.termux.app.domain.customization.component.resolveComponentStyles
import com.termux.app.domain.customization.extraKeysPageCount
import com.termux.app.domain.snippets.Snippet
import com.termux.app.ui.ScreenScaffold
import com.termux.app.ui.appearance.ColorPickerDialog
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.LocalChromePalette
import com.termux.app.ui.theme.LocalComponentCustomization
import com.termux.app.ui.theme.LocalResolvedComponentStyles

/** Test tags for the studio shell controls. */
internal object StudioTags {
    const val RESET = "studio_reset"
    const val RESET_CONFIRM = "studio_reset_confirm"
    const val RESET_CANCEL = "studio_reset_cancel"
    const val DISCARD = "studio_discard"
    const val DISCARD_CONFIRM = "studio_discard_confirm"
    const val DISCARD_CANCEL = "studio_discard_cancel"
    const val SAVE = "studio_save"
    const val TAB_SESSION_BAR = "studio_tab_session_bar"
    const val TAB_EXTRA_KEYS = "studio_tab_extra_keys"

    /** Tag for the validation row of [path]. */
    fun validationIssue(path: String): String = "studio_validation_$path"
}

// Space reserved above the snackbar for the bottom Save/Discard row (48dp buttons + 24dp padding).
private val ActionRowClearance = 80.dp

/**
 * Shared studio shell: top bar with back/reset, piece tabs, pinned live preview, scrollable editor
 * body (with validation issues) and the Save/Discard bar.
 */
@Composable
internal fun StudioScreen(
    state: StudioState,
    tab: StudioTab,
    onTabChange: (StudioTab) -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    onBack: () -> Unit,
    snippets: List<Snippet> = emptyList(),
    sourceSnapshot: ExtraKeysSourceSnapshot = ExtraKeysSourceSnapshot(
        propertyPage1Present = false,
        propertyPage2Present = false,
        presetPage1Selected = false,
        presetPage2Selected = false,
    ),
) {
    val draft = state.draft
    val issues = validateComponentCustomization(draft)
    val chrome = LocalChromePalette.current
    val layout = LocalAppCustomization.current.layout
    val resolved = remember(chrome, layout, draft) {
        resolveComponentStyles(chrome, layout, draft)
    }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var colorPicker by remember { mutableStateOf<ColorPickerRequest?>(null) }
    var extraKeysEditorPage by rememberSaveable { mutableIntStateOf(EXTRA_KEYS_PAGE_1) }
    val extraKeysPages = extraKeysPageCount(layout)
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(enabled = state.isDirty) { confirmDiscard = true }

    LaunchedEffect(state.message) {
        val text = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        state.clearMessage()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ScreenScaffold(
            title = stringResource(R.string.studio_title),
            onBack = { if (state.isDirty) confirmDiscard = true else onBack() },
            actions = {
                TextButton(
                    onClick = { confirmReset = true },
                    modifier = Modifier.testTag(StudioTags.RESET),
                ) {
                    Text(stringResource(R.string.studio_reset))
                }
            },
        ) { bodyModifier ->
            CompositionLocalProvider(
                LocalComponentCustomization provides draft,
                LocalResolvedComponentStyles provides resolved,
            ) {
                Column(modifier = bodyModifier) {
                    SecondaryTabRow(selectedTabIndex = tab.ordinal) {
                        StudioTab.entries.forEach { entry ->
                            Tab(
                                selected = entry == tab,
                                onClick = { onTabChange(entry) },
                                text = { Text(stringResource(entry.labelRes())) },
                                modifier = Modifier.testTag(entry.tag()),
                            )
                        }
                    }

                    StudioPreview(
                        tab = tab,
                        draft = draft,
                        resolved = resolved,
                        sourceSnapshot = sourceSnapshot,
                        extraKeysEditorPage = extraKeysEditorPage,
                        extraKeysPageCount = extraKeysPages,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    HorizontalDivider()

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .imePadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        if (issues.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.studio_validation_heading),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            issues.forEach { issue ->
                                Text(
                                    text = "${validationLocation(issue, draft)}: ${
                                        validationMessage(issue)
                                    }",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                        .testTag(StudioTags.validationIssue(issue.path)),
                                )
                            }
                        }
                        if (tab == StudioTab.SESSION_BAR) {
                            SessionBarEditor(
                                state = state,
                                errors = issues,
                                onPickColor = { initialColor, onConfirm ->
                                    colorPicker = ColorPickerRequest(initialColor, onConfirm)
                                },
                                snippets = snippets,
                            )
                        } else {
                            ExtraKeysEditor(
                                state = state,
                                errors = issues,
                                pageCount = extraKeysPages,
                                onPickColor = { initialColor, onConfirm ->
                                    colorPicker = ColorPickerRequest(initialColor, onConfirm)
                                },
                                sourceSnapshot = sourceSnapshot,
                                selectedPage = extraKeysEditorPage,
                                onPageSelected = { extraKeysEditorPage = it },
                            )
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .imePadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (state.isDirty) confirmDiscard = true else onDiscard()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag(StudioTags.DISCARD),
                        ) {
                            Text(stringResource(R.string.studio_discard))
                        }
                        Button(
                            onClick = onSave,
                            enabled = issues.isEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag(StudioTags.SAVE),
                        ) {
                            Text(stringResource(R.string.studio_save))
                        }
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .imePadding()
                .padding(bottom = ActionRowClearance),
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.studio_reset_title)) },
            text = { Text(stringResource(R.string.studio_reset_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmReset = false
                        when (tab) {
                            StudioTab.SESSION_BAR -> state.resetSessionBar()
                            StudioTab.EXTRA_KEYS -> state.resetExtraKeys()
                        }
                    },
                    modifier = Modifier.testTag(StudioTags.RESET_CONFIRM),
                ) {
                    Text(stringResource(R.string.studio_reset_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmReset = false },
                    modifier = Modifier.testTag(StudioTags.RESET_CANCEL),
                ) {
                    Text(stringResource(R.string.appearance_action_cancel))
                }
            },
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.studio_discard_title)) },
            text = { Text(stringResource(R.string.studio_discard_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDiscard = false
                        state.discard()
                        onDiscard()
                    },
                    modifier = Modifier.testTag(StudioTags.DISCARD_CONFIRM),
                ) {
                    Text(stringResource(R.string.studio_discard))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmDiscard = false },
                    modifier = Modifier.testTag(StudioTags.DISCARD_CANCEL),
                ) {
                    Text(stringResource(R.string.appearance_action_cancel))
                }
            },
        )
    }

    colorPicker?.let { request ->
        ColorPickerDialog(
            initialColor = request.initialColor,
            title = stringResource(R.string.studio_color_picker_title),
            onDismiss = { colorPicker = null },
            onConfirm = { picked ->
                colorPicker = null
                request.onConfirm(picked)
            },
        )
    }
}

private data class ColorPickerRequest(
    val initialColor: Int,
    val onConfirm: (Int) -> Unit,
)

private fun StudioTab.labelRes(): Int = when (this) {
    StudioTab.SESSION_BAR -> R.string.studio_tab_session_bar
    StudioTab.EXTRA_KEYS -> R.string.studio_tab_extra_keys
}

private fun StudioTab.tag(): String = when (this) {
    StudioTab.SESSION_BAR -> StudioTags.TAB_SESSION_BAR
    StudioTab.EXTRA_KEYS -> StudioTags.TAB_EXTRA_KEYS
}
