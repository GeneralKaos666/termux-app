package com.termux.app.ui.studio

import android.view.ContextThemeWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.customization.KeycapStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.keycapVisualsEnabled
import com.termux.app.domain.customization.extraKeysPageCount
import com.termux.app.domain.customization.scaledExtraKeysHeight
import com.termux.app.data.keys.EXTRA_KEYS_PAGE_1
import com.termux.app.data.keys.EXTRA_KEYS_PAGE_2
import com.termux.app.data.keys.ExtraKeysSourceSnapshot
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ResolvedComponentStyles
import com.termux.app.domain.customization.component.resolveComponentStyles
import com.termux.app.domain.customization.component.validateComponentCustomization
import com.termux.app.domain.keys.toExtraKeysJson
import com.termux.app.domain.palette.PaletteAction
import com.termux.app.domain.sessions.SessionItem
import com.termux.app.domain.snippets.Snippet
import com.termux.app.domain.terminal.LinkAction
import com.termux.app.ui.ScreenScaffold
import com.termux.app.ui.appearance.ColorPickerDialog
import com.termux.app.ui.ShellHostCallbacks
import com.termux.app.ui.keys.ExtraKeysBar
import com.termux.app.ui.keys.ExtraKeysState
import com.termux.app.ui.sessions.SessionsBar
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.LocalChromePalette
import com.termux.app.ui.theme.LocalComponentCustomization
import com.termux.app.ui.theme.LocalResolvedComponentStyles
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.theme.toNativeExtraKeysStyle
import com.termux.shared.termux.extrakeys.ExtraKeysConstants
import com.termux.shared.termux.extrakeys.ExtraKeysInfo
import com.termux.shared.termux.extrakeys.ExtraKeysView
import com.termux.shared.termux.settings.properties.TermuxPropertyConstants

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

private val previewSessions = listOf(
    SessionItem(id = 1, title = "shell", running = true, exitCode = 0, active = true),
    SessionItem(
        id = 2,
        title = "npm run build",
        running = true,
        exitCode = 0,
        active = false,
        unseenOutput = true,
    ),
    SessionItem(
        id = 3,
        title = "A very long running task title",
        running = true,
        exitCode = 0,
        active = false,
    ),
    SessionItem(id = 4, title = "vim", running = false, exitCode = 1, active = false),
)

private val previewSnippets = listOf(
    Snippet(id = "preview-1", label = "git status", command = "git status"),
    Snippet(id = "preview-2", label = "make", command = "make"),
)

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

                CompositionLocalProvider(
                    LocalComponentCustomization provides draft,
                    LocalResolvedComponentStyles provides resolved,
                ) {
                    StudioPreview(
                        tab = tab,
                        draft = draft,
                        resolved = resolved,
                        sourceSnapshot = sourceSnapshot,
                        extraKeysEditorPage = extraKeysEditorPage,
                        extraKeysPageCount = extraKeysPages,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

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
                                text = "${issue.path}: ${validationMessage(issue)}",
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
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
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

@Composable
private fun StudioPreview(
    tab: StudioTab,
    draft: ComponentCustomization,
    resolved: ResolvedComponentStyles,
    sourceSnapshot: ExtraKeysSourceSnapshot,
    extraKeysEditorPage: Int,
    extraKeysPageCount: Int,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.background)
            .padding(vertical = 8.dp),
    ) {
        when (tab) {
            StudioTab.SESSION_BAR -> SessionBarPreview()
            StudioTab.EXTRA_KEYS -> ExtraKeysPreview(
                draft = draft,
                resolved = resolved,
                sourceSnapshot = sourceSnapshot,
                selectedPage = extraKeysEditorPage,
                pageCount = extraKeysPageCount,
            )
        }
    }
}

@Composable
private fun SessionBarPreview() {
    SessionsBar(
        sessions = previewSessions,
        onSelect = {},
        onRename = {},
        onClose = {},
        onMove = { _, _ -> },
        onNewSession = {},
        onNewFloatSession = {},
        onCollapse = {},
        onSessionBarAction = {},
    )
}

@Composable
private fun ExtraKeysPreview(
    draft: ComponentCustomization,
    resolved: ResolvedComponentStyles,
    sourceSnapshot: ExtraKeysSourceSnapshot,
    selectedPage: Int,
    pageCount: Int,
) {
    val baseContext = LocalContext.current
    val themedContext = remember(baseContext) {
        ContextThemeWrapper(baseContext, R.style.Theme_TermuxApp_DayNight_NoActionBar)
    }
    val appCustomization = LocalAppCustomization.current
    val layout = appCustomization.layout
    val animationsEnabled = LocalShellAnimationsEnabled.current
    val resources = LocalResources.current
    val rowHeightPx = remember(resources, layout.extraKeysScalePercent) {
        scaledExtraKeysHeight(
            resources.getDimensionPixelSize(R.dimen.terminal_toolbar_extra_keys_row_height),
            layout.extraKeysScalePercent,
        )
    }
    val previewExtraKeys = remember(draft.extraKeys, sourceSnapshot) {
        draft.extraKeys.withSeededPages(sourceSnapshot)
    }
    val previewState = rememberExtraKeysPreviewState(previewExtraKeys, rowHeightPx)
    val previewPage = extraKeysPreviewPageIndex(selectedPage, pageCount)
    val previewLayout = remember(layout) { extraKeysPreviewLayout(layout) }
    val previewAppCustomization = remember(appCustomization, previewLayout) {
        appCustomization.copy(layout = previewLayout)
    }
    LaunchedEffect(previewPage) {
        if (previewState.page != previewPage) previewState.page = previewPage
    }
    val extraKeysState = rememberUpdatedState(previewExtraKeys)
    val resolvedState = rememberUpdatedState(resolved)
    val layoutState = rememberUpdatedState(previewLayout)
    val heightState = rememberUpdatedState(rowHeightPx.toFloat())
    val callbacks = remember {
        PreviewExtraKeysCallbacks { page, view ->
            reloadPreviewExtraKeys(
                page = page,
                view = view,
                extraKeys = extraKeysState.value,
                resolved = resolvedState.value,
                layout = layoutState.value,
                rowHeightPx = heightState.value,
            )
        }
    }
    LaunchedEffect(previewExtraKeys, resolved.extraKeys, layout.keycapStyle, previewLayout) {
        callbacks.reloadAll()
    }
    CompositionLocalProvider(
        LocalContext provides themedContext,
        LocalAppCustomization provides previewAppCustomization,
    ) {
        ExtraKeysBar(
            state = previewState,
            keysVisible = true,
            initialText = null,
            animationsEnabled = animationsEnabled,
            callbacks = callbacks,
            onLeaveWritingPage = {},
            snippets = previewSnippets,
            onInsertSnippet = {},
        )
    }
}

/** The preview always exposes both pages so Page 2 stays previewable while runtime page count is 1. */
internal fun extraKeysPreviewLayout(layout: LayoutSettings) =
    layout.copy(extraKeysPages = 2)

/** Maps the editor's 1/2 page selection to the preview pager's [ExtraKeysState] page index. */
@Suppress("UNUSED_PARAMETER")
internal fun extraKeysPreviewPageIndex(editorPage: Int, pageCount: Int): Int =
    if (editorPage == EXTRA_KEYS_PAGE_2) {
        ExtraKeysState.PAGE_KEYS_2
    } else {
        ExtraKeysState.PAGE_KEYS
    }

/**
 * The effective page JSON the preview uses: the draft page when set, otherwise the built-in
 * default. Kept shared by the row-count calculation and the native grid reload so the grid height
 * always matches the rows actually rendered.
 */
internal fun extraKeysPreviewPageJson(extraKeys: ExtraKeysCustomization, page: Int): String = when (page) {
    ExtraKeysState.PAGE_KEYS_2 ->
        extraKeys.page2?.toExtraKeysJson()
            ?: TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_PAGE2
    else ->
        extraKeys.page1?.toExtraKeysJson()
            ?: TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS
}

/**
 * Counts the row arrays in an extra-keys matrix string. Handles both the draft codec's double-quoted
 * JSON and the shared default string's single-quoted/relaxed object syntax.
 */
internal fun extraKeysJsonRowCount(json: String): Int {
    var depth = 0
    var rows = 0
    var inString = false
    var quote = '\u0000'
    var escaped = false
    for (ch in json) {
        if (inString) {
            when {
                escaped -> escaped = false
                ch == '\\' -> escaped = true
                ch == quote -> inString = false
            }
            continue
        }
        when (ch) {
            '"', '\'' -> {
                inString = true
                quote = ch
            }
            '[' -> {
                if (depth == 1) rows += 1
                depth += 1
            }
            ']' -> depth -= 1
        }
    }
    return rows.coerceAtLeast(1)
}

/**
 * Preview state whose grid heights track the effective row counts of the draft pages (or the
 * default pages when a draft page is unset). Heights update when the draft or scale changes.
 */
@Composable
internal fun rememberExtraKeysPreviewState(
    extraKeys: ExtraKeysCustomization,
    rowHeightPx: Int,
): ExtraKeysState {
    val page1Rows = remember(extraKeys.page1) {
        extraKeysJsonRowCount(extraKeysPreviewPageJson(extraKeys, ExtraKeysState.PAGE_KEYS))
    }
    val page2Rows = remember(extraKeys.page2) {
        extraKeysJsonRowCount(extraKeysPreviewPageJson(extraKeys, ExtraKeysState.PAGE_KEYS_2))
    }
    val previewState = remember {
        ExtraKeysState().apply {
            visible = true
            page = ExtraKeysState.PAGE_KEYS
            gridHeightPx = rowHeightPx * page1Rows
            grid2HeightPx = rowHeightPx * page2Rows
        }
    }
    LaunchedEffect(rowHeightPx, page1Rows, page2Rows) {
        val page1Height = rowHeightPx * page1Rows
        val page2Height = rowHeightPx * page2Rows
        if (previewState.gridHeightPx != page1Height) previewState.gridHeightPx = page1Height
        if (previewState.grid2HeightPx != page2Height) previewState.grid2HeightPx = page2Height
    }
    return previewState
}

private fun reloadPreviewExtraKeys(
    page: Int,
    view: ExtraKeysView,
    extraKeys: ExtraKeysCustomization,
    resolved: ResolvedComponentStyles,
    layout: LayoutSettings,
    rowHeightPx: Float,
) {
    val pageJson = extraKeysPreviewPageJson(extraKeys, page)
    val info = runCatching {
        ExtraKeysInfo(
            pageJson,
            TermuxPropertyConstants.DEFAULT_IVALUE_EXTRA_KEYS_STYLE,
            ExtraKeysConstants.CONTROL_CHARS_ALIASES,
        )
    }.getOrNull() ?: return
    val keycapStyle = layout.keycapStyle
    view.setButtonTextAllCaps(false)
    view.setKeycapVisuals(keycapVisualsEnabled(keycapStyle))
    view.setKeycapStyle(keycapStyleConstant(keycapStyle))
    view.setExtraKeysStyle(resolved.extraKeys.toNativeExtraKeysStyle(extraKeys.style))
    view.reload(info, rowHeightPx)
}

private fun keycapStyleConstant(style: KeycapStyle): Int = when (style) {
    KeycapStyle.FLAT -> ExtraKeysView.KEYCAP_STYLE_FLAT
    KeycapStyle.OUTLINED -> ExtraKeysView.KEYCAP_STYLE_OUTLINED
    KeycapStyle.ELEVATED -> ExtraKeysView.KEYCAP_STYLE_ELEVATED
    KeycapStyle.DIVIDED -> ExtraKeysView.KEYCAP_STYLE_DIVIDED
}

/** Inert callback bridge for the extra-keys preview: reloads the native grid and never writes. */
private class PreviewExtraKeysCallbacks(
    private val onViewCreated: (Int, ExtraKeysView) -> Unit,
) : ShellHostCallbacks {
    private val views = mutableMapOf<Int, ExtraKeysView>()

    fun reloadAll() {
        views.toList().forEach { (page, view) -> onViewCreated(page, view) }
    }

    override fun onSessionSelected(id: Int) = Unit
    override fun onSessionRename(id: Int) = Unit
    override fun onSessionClose(id: Int) = Unit
    override fun onSessionMoved(id: Int, toIndex: Int) = Unit
    override fun onNewSession() = Unit
    override fun onNewFloatSession() = Unit
    override fun onStarterCommand(command: String) = Unit
    override fun onOpenPalette() = Unit
    override fun onPaletteAction(action: PaletteAction, payload: String?) = Unit
    override fun onInsertText(text: String) = Unit
    override fun onExtraKeysViewCreated(page: Int, view: ExtraKeysView) {
        views[page] = view
        onViewCreated(page, view)
    }

    override fun onExtraKeysViewReleased(page: Int) {
        views.remove(page)
    }

    override fun onExtraKeysTextSend(text: String) = Unit
    override fun onSnackbarUndo() = Unit
    override fun onFirstRunInstall() = Unit
    override fun onFirstRunSkip() = Unit
    override fun onLinkAction(action: LinkAction, url: String) = Unit
}

private fun StudioTab.labelRes(): Int = when (this) {
    StudioTab.SESSION_BAR -> R.string.studio_tab_session_bar
    StudioTab.EXTRA_KEYS -> R.string.studio_tab_extra_keys
}

private fun StudioTab.tag(): String = when (this) {
    StudioTab.SESSION_BAR -> StudioTags.TAB_SESSION_BAR
    StudioTab.EXTRA_KEYS -> StudioTags.TAB_EXTRA_KEYS
}
