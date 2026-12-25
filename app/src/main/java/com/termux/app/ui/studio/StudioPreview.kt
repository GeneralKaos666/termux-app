package com.termux.app.ui.studio

import android.view.ContextThemeWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.data.keys.EXTRA_KEYS_PAGE_2
import com.termux.app.data.keys.ExtraKeysSourceSnapshot
import com.termux.app.data.keys.extraKeysDisplayStyleFor
import com.termux.app.domain.customization.KeycapStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.domain.customization.component.ComponentCustomization
import com.termux.app.domain.customization.component.ExtraKeysCustomization
import com.termux.app.domain.customization.component.ResolvedComponentStyles
import com.termux.app.domain.customization.keycapVisualsEnabled
import com.termux.app.domain.customization.scaledExtraKeysHeight
import com.termux.app.domain.keys.toExtraKeysJson
import com.termux.app.domain.palette.PaletteAction
import com.termux.app.domain.sessions.SessionItem
import com.termux.app.domain.terminal.LinkAction
import com.termux.app.ui.ShellHostCallbacks
import com.termux.app.ui.keys.ExtraKeysBar
import com.termux.app.ui.keys.ExtraKeysState
import com.termux.app.ui.sessions.SessionsBarPreviewContent
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.theme.toNativeExtraKeysStyle
import com.termux.shared.termux.extrakeys.ExtraKeysConstants
import com.termux.shared.termux.extrakeys.ExtraKeysInfo
import com.termux.shared.termux.extrakeys.ExtraKeysView
import com.termux.shared.termux.settings.properties.TermuxPropertyConstants

private val previewSessions = listOf(
    SessionItem(id = 1, title = "shell", running = true, exitCode = 0, active = true),
    SessionItem(
        id = 2,
        title = "npm run build",
        running = true,
        exitCode = 0,
        active = false,
        busy = true,
        unseenOutput = true,
    ),
    SessionItem(
        id = 3,
        title = "A very long running task title",
        running = true,
        exitCode = 0,
        active = false,
        busy = true,
    ),
    SessionItem(id = 4, title = "vim", running = false, exitCode = 1, active = false),
    SessionItem(id = 5, title = "done", running = false, exitCode = 0, active = false),
)

@Composable
internal fun StudioPreview(
    tab: StudioTab,
    draft: ComponentCustomization,
    resolved: ResolvedComponentStyles,
    sourceSnapshot: ExtraKeysSourceSnapshot,
    extraKeysEditorPage: Int,
    extraKeysPageCount: Int,
    modifier: Modifier = Modifier,
    extraKeysToolbarHeightScale: Float = 1f,
) {
    val previewDescription = stringResource(R.string.appearance_preview_controls_label)
    Box(
        modifier = modifier
            .testTag(StudioTags.PREVIEW)
            .background(MaterialTheme.colorScheme.background)
            .padding(vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier.clearAndSetSemantics {
                contentDescription = previewDescription
            },
        ) {
            when (tab) {
                StudioTab.SESSION_BAR -> SessionsBarPreviewContent(
                    sessions = previewSessions,
                    onSessionBarAction = {},
                )
                StudioTab.EXTRA_KEYS -> ExtraKeysPreview(
                    draft = draft,
                    resolved = resolved,
                    sourceSnapshot = sourceSnapshot,
                    selectedPage = extraKeysEditorPage,
                    pageCount = extraKeysPageCount,
                    toolbarHeightScale = extraKeysToolbarHeightScale,
                )
            }
        }
        // The live bars behind this overlay are visual-only: block taps so preview buttons,
        // tabs, pager dots and native keys cannot react; drags still scroll the editor.
        Box(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(Unit) { detectTapGestures(onTap = {}) },
        )
    }
}

@Composable
private fun ExtraKeysPreview(
    draft: ComponentCustomization,
    resolved: ResolvedComponentStyles,
    sourceSnapshot: ExtraKeysSourceSnapshot,
    selectedPage: Int,
    pageCount: Int,
    toolbarHeightScale: Float,
) {
    val baseContext = LocalContext.current
    val themedContext = remember(baseContext) {
        ContextThemeWrapper(baseContext, R.style.Theme_TermuxApp_DayNight_NoActionBar)
    }
    val appCustomization = LocalAppCustomization.current
    val layout = appCustomization.layout
    val animationsEnabled = LocalShellAnimationsEnabled.current
    val resources = LocalResources.current
    val rowHeightPx = remember(resources, layout.extraKeysScalePercent, toolbarHeightScale) {
        scaledExtraKeysHeight(
            resources.getDimensionPixelSize(R.dimen.terminal_toolbar_extra_keys_row_height),
            layout.extraKeysScalePercent,
            toolbarHeightScale,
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
    val snapshotState = rememberUpdatedState(sourceSnapshot)
    val callbacks = remember {
        PreviewExtraKeysCallbacks { page, view ->
            reloadPreviewExtraKeys(
                page = page,
                view = view,
                extraKeys = extraKeysState.value,
                resolved = resolvedState.value,
                layout = layoutState.value,
                rowHeightPx = heightState.value,
                sourceSnapshot = snapshotState.value,
            )
        }
    }
    LaunchedEffect(
        previewExtraKeys,
        resolved.extraKeys,
        layout.keycapStyle,
        previewLayout,
        sourceSnapshot,
    ) {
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
 * JSON and the shared default string's single-quoted/relaxed object syntax. Empty or unparseable
 * content yields 0 rows, matching an empty layout rather than reserving one phantom row.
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
    return rows
}

/**
 * Preview state whose grid heights track the effective row counts of the draft pages (or the
 * default pages when a draft page is unset). Heights update synchronously with composition so
 * the grid never paints a frame at the previous row count.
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
        }
    }
    // Update before the bar reads the heights so a row-count edit paints in the same frame.
    val page1Height = rowHeightPx * page1Rows
    val page2Height = rowHeightPx * page2Rows
    if (previewState.gridHeightPx != page1Height) previewState.gridHeightPx = page1Height
    if (previewState.grid2HeightPx != page2Height) previewState.grid2HeightPx = page2Height
    return previewState
}

/**
 * Loads one preview grid with the shell's actual extra-keys text-all-caps and display style
 * properties, matching what the terminal bar will show for the same layout.
 */
internal fun reloadPreviewExtraKeys(
    page: Int,
    view: ExtraKeysView,
    extraKeys: ExtraKeysCustomization,
    resolved: ResolvedComponentStyles,
    layout: LayoutSettings,
    rowHeightPx: Float,
    sourceSnapshot: ExtraKeysSourceSnapshot,
) {
    val pageJson = extraKeysPreviewPageJson(extraKeys, page)
    val info = runCatching {
        ExtraKeysInfo(
            pageJson,
            extraKeysDisplayStyleFor(extraKeys, sourceSnapshot.extraKeysDisplayStyle),
            ExtraKeysConstants.CONTROL_CHARS_ALIASES,
        )
    }.getOrNull() ?: return
    val keycapStyle = layout.keycapStyle
    view.setButtonTextAllCaps(sourceSnapshot.textAllCaps)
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
