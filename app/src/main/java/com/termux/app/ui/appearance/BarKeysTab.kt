package com.termux.app.ui.appearance

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.termux.app.data.keys.ExtraKeysSourceSnapshot
import com.termux.app.domain.customization.component.resolveComponentStyles
import com.termux.app.domain.customization.component.validateComponentCustomization
import com.termux.app.domain.customization.extraKeysPageCount
import com.termux.app.domain.snippets.Snippet
import com.termux.app.ui.studio.DefaultExtraKeysSourceSnapshot
import com.termux.app.ui.studio.ExtraKeysEditor
import com.termux.app.ui.studio.SessionBarEditor
import com.termux.app.ui.studio.StudioPreview
import com.termux.app.ui.studio.StudioTab
import com.termux.app.ui.studio.StudioTags
import com.termux.app.ui.studio.validationLocation
import com.termux.app.ui.studio.validationMessage
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.LocalChromePalette
import com.termux.app.ui.theme.LocalComponentCustomization
import com.termux.app.ui.theme.LocalResolvedComponentStyles
import com.termux.app.ui.theme.ShellConfirmDialog

private data class BarKeysColorRequest(
    val initialColor: Int,
    val onConfirm: (Int) -> Unit,
)

/**
 * The Controls tab: the former Studio editors hosted inline inside Appearance with one shared
 * draft. Edits stage into [AppearanceState] and persist only through Appearance's Apply bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BarKeysTab(
    state: AppearanceState,
    tab: StudioTab,
    onTabChange: (StudioTab) -> Unit,
    snippets: List<Snippet> = emptyList(),
    sourceSnapshot: ExtraKeysSourceSnapshot = DefaultExtraKeysSourceSnapshot,
    extraKeysToolbarHeightScale: Float = 1f,
) {
    val studio = state.studio
    val draft = studio.draft
    val issues = validateComponentCustomization(draft)
    val chrome = LocalChromePalette.current
    val layout = state.layout
    val resolved = remember(chrome, layout, draft) {
        resolveComponentStyles(chrome, layout, draft)
    }
    val baseCustomization = LocalAppCustomization.current
    var confirmReset by remember { mutableStateOf(false) }
    var colorPicker by remember { mutableStateOf<BarKeysColorRequest?>(null) }
    var extraKeysEditorPage by rememberSaveable { mutableIntStateOf(EXTRA_KEYS_PAGE_1) }
    val extraKeysPages = extraKeysPageCount(layout)
    val onPickColor: (Int, (Int) -> Unit) -> Unit = { initialColor, onConfirm ->
        colorPicker = BarKeysColorRequest(initialColor, onConfirm)
    }

    CompositionLocalProvider(
        LocalComponentCustomization provides draft,
        LocalResolvedComponentStyles provides resolved,
        LocalAppCustomization provides baseCustomization.copy(layout = layout),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                StudioTab.entries.forEachIndexed { index, entry ->
                    SegmentedButton(
                        selected = entry == tab,
                        onClick = { onTabChange(entry) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = StudioTab.entries.size,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag(entry.tag()),
                    ) {
                        Text(stringResource(entry.labelRes()))
                    }
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
            ) {
                StudioPreview(
                    tab = tab,
                    draft = draft,
                    resolved = resolved,
                    sourceSnapshot = sourceSnapshot,
                    extraKeysEditorPage = extraKeysEditorPage,
                    extraKeysPageCount = extraKeysPages,
                    modifier = Modifier.fillMaxWidth(),
                    extraKeysToolbarHeightScale = extraKeysToolbarHeightScale,
                )
                HorizontalDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    AppearanceTabIntro(R.string.appearance_tab_bar_keys_intro)
                    if (issues.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.studio_validation_heading),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        issues.forEach { issue ->
                            Text(
                                text = "${validationLocation(issue, draft)}: ${validationMessage(issue)}",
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
                            state = studio,
                            errors = issues,
                            onPickColor = onPickColor,
                            snippets = snippets,
                        )
                    } else {
                        ExtraKeysEditor(
                            state = studio,
                            errors = issues,
                            pageCount = extraKeysPages,
                            onPickColor = onPickColor,
                            sourceSnapshot = sourceSnapshot,
                            selectedPage = extraKeysEditorPage,
                            onPageSelected = { extraKeysEditorPage = it },
                        )
                    }
                    AppearanceResetButton(
                        label = if (tab == StudioTab.SESSION_BAR) {
                            R.string.appearance_reset_session_bar_button
                        } else {
                            R.string.appearance_reset_extra_keys_button
                        },
                        modifier = Modifier.testTag(StudioTags.RESET),
                    ) { confirmReset = true }
                }
            }
        }
    }

    if (confirmReset) {
        ShellConfirmDialog(
            title = stringResource(
                if (tab == StudioTab.SESSION_BAR) {
                    R.string.appearance_reset_session_bar_title
                } else {
                    R.string.appearance_reset_extra_keys_title
                },
            ),
            message = stringResource(
                if (tab == StudioTab.SESSION_BAR) {
                    R.string.appearance_reset_session_bar_message
                } else {
                    R.string.appearance_reset_extra_keys_message
                },
            ),
            confirmLabel = stringResource(R.string.appearance_reset_confirm),
            dismissLabel = stringResource(R.string.appearance_action_cancel),
            onConfirm = {
                confirmReset = false
                when (tab) {
                    StudioTab.SESSION_BAR -> state.resetSessionBar()
                    StudioTab.EXTRA_KEYS -> state.resetExtraKeys()
                }
            },
            onDismiss = { confirmReset = false },
            confirmModifier = Modifier.testTag(StudioTags.RESET_CONFIRM),
            dismissModifier = Modifier.testTag(StudioTags.RESET_CANCEL),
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

private fun StudioTab.labelRes(): Int = when (this) {
    StudioTab.SESSION_BAR -> R.string.studio_tab_session_bar
    StudioTab.EXTRA_KEYS -> R.string.studio_tab_extra_keys
}

private fun StudioTab.tag(): String = when (this) {
    StudioTab.SESSION_BAR -> StudioTags.TAB_SESSION_BAR
    StudioTab.EXTRA_KEYS -> StudioTags.TAB_EXTRA_KEYS
}
