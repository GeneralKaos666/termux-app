package com.termux.app.ui

import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.viewinterop.AndroidView
import com.termux.R
import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.palette.PaletteLabels
import com.termux.app.domain.palette.paletteEntries
import com.termux.app.ui.background.TerminalBackgroundState
import com.termux.app.ui.firstrun.BootstrapInstallBanner
import com.termux.app.ui.firstrun.FirstRunState
import com.termux.app.ui.statusindicator.StatusIndicatorOverlay
import com.termux.app.ui.statusindicator.StatusIndicatorState
import com.termux.app.ui.keys.ExtraKeysState
import com.termux.app.ui.snippets.SnippetChipsState
import com.termux.app.ui.terminal.LinkActionState
import com.termux.app.ui.palette.PaletteState
import com.termux.app.ui.search.SearchSession
import com.termux.app.ui.sessions.sessionsBarAboveTerminal
import com.termux.app.ui.terminal.TerminalActionsState
import com.termux.app.ui.sessions.SessionsState
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.theme.ShellEaseOut
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.shared.termux.extrakeys.ExtraKeysView

/**
 * The chrome bars show and hide on a fade only; their height is not animated. A bar shares the
 * `Column` with the terminal, so an animated height resizes the terminal on every frame, and every
 * size change runs `TerminalView.updateSize` → `TerminalSession.updateSize` → `JNI.setPtyWindowSize`
 * plus a full emulator repaint, so a running shell reflows several times per toggle. A fade keeps
 * the height change to one frame (at the start when a bar appears, at the end when it leaves) and
 * still avoids a hard pop. Enter is slower than exit: showing a bar is the deliberate act, hiding is
 * a response.
 */
internal val ChromeFadeIn = tween<Float>(durationMillis = 150, easing = ShellEaseOut)
internal val ChromeFadeOut = tween<Float>(durationMillis = 120, easing = ShellEaseOut)

/**
 * Restores the terminal's focus ownership after the find bar closes, including clearing the
 * Compose host's focusability set by [TermuxActivity.openSearch].
 */
fun restoreTerminalFocusAfterSearch(terminalView: View) {
    terminalView.isFocusable = true
    terminalView.isFocusableInTouchMode = true
    terminalView.rootView.findViewById<View>(R.id.terminal_shell_host)?.let { host ->
        host.isFocusable = false
        host.isFocusableInTouchMode = false
    }
    terminalView.requestFocus()
}

/**
 * Callbacks from the Compose shell back to the hosting Java activity, so the Compose tree never has
 * to hold Android session-service references.
 */
interface ShellHostCallbacks {
    /** Switch the terminal to the session with the given [id]. */
    fun onSessionSelected(id: Int)

    /** Open the rename prompt for the session with the given [id]. */
    fun onSessionRename(id: Int)

    /** Close the session with the given [id], confirming first if it is still running. */
    fun onSessionClose(id: Int)

    /** Move the session with the given [id] to the target position [toIndex]. */
    fun onSessionMoved(id: Int, toIndex: Int)

    /** Start a new session. */
    fun onNewSession()

    /** Start a new floating session. */
    fun onNewFloatSession()

    /** Start a session and run [command] (the empty bar's starter chips). */
    fun onStarterCommand(command: String)

    /** Open the command palette. */
    fun onOpenPalette()

    /** Run a custom session-bar control [action] against the current session. */
    fun onSessionBarAction(action: SessionBarAction) {}

    /** Run the palette row the user chose; [payload] is the session id or snippet command. */
    fun onPaletteAction(action: com.termux.app.domain.palette.PaletteAction, payload: String?)

    /** Insert [text] into the current session without pressing Enter (snippets, palette). */
    fun onInsertText(text: String)

    /**
     * Wire the given [view] for pager [page] to its client and load that page's key layout. Called
     * once per creation, and once per key-grid page (both grids stay composed together).
     */
    fun onExtraKeysViewCreated(page: Int, view: ExtraKeysView)

    /** Drop the activity's reference to the key-grid view for pager [page] it is no longer hosting. */
    fun onExtraKeysViewReleased(page: Int)

    /** Write [text] (or a newline when empty) to the current session. */
    fun onExtraKeysTextSend(text: String)

    /** The user pressed Undo on the last snackbar with an undo action. */
    fun onSnackbarUndo()

    /** The user pressed Install on the first-run overlay; starts the bootstrap install. */
    fun onFirstRunInstall()

    /** The user skipped the first-run install; open the failsafe session instead. */
    fun onFirstRunSkip()

    /** The user confirmed stopping the first-run install and cleaning partial output. */
    fun onFirstRunCancel() {}

    /** Reopen the install flow from the persistent missing-bootstrap banner. */
    fun onInstallBasePackages() {}

    /** The user chose [action] for [url] in the link action sheet. */
    fun onLinkAction(action: com.termux.app.domain.terminal.LinkAction, url: String)
}

/**
 * The keys grid stays expanded unless the user collapsed it. When the floating chevron is off the
 * grid cannot be collapsed, so a previously collapsed grid opens again and cannot get stranded.
 */
internal fun extraKeysGridExpanded(extraKeysExpanded: Boolean, handleVisible: Boolean): Boolean =
    extraKeysExpanded || !handleVisible

/**
 * Installs the Compose shell host into [composeView], rendering the sessions bar above the existing
 * [terminalView] (a [com.termux.view.TerminalView]) which is embedded through [AndroidView], and the
 * extra-keys bar below it.
 *
 * This is called from the Java [TermuxActivity]; composables and
 * [ComposeView.setContent] cannot be invoked from Java directly, hence this non-composable entry
 * point.
 *
 * The terminal is the single leaf Android view inside the Compose tree. Its focus and IME
 * behaviour must be validated on device (see the shell workstream plan, tasks A2/A3).
 */
fun installTerminalShellHost(
    composeView: ComposeView,
    terminalView: View,
    sessionsState: SessionsState,
    extraKeysState: ExtraKeysState,
    snackbarState: SnackbarState,
    terminalBackgroundState: TerminalBackgroundState,
    shellChromeState: ShellChromeState,
    firstRunState: FirstRunState,
    paletteState: PaletteState,
    snippetChipsState: SnippetChipsState,
    linkActionState: LinkActionState,
    savedTextInput: String?,
    callbacks: ShellHostCallbacks,
    searchSession: SearchSession? = null,
    actionsState: TerminalActionsState,
    statusIndicatorState: StatusIndicatorState,
) {
    // Restore a rotated-out draft into the activity-owned state before the bar is first composed,
    // so the writing field's initial text and the state cannot hold different drafts.
    if (savedTextInput != null && extraKeysState.textInputDraft.isEmpty()) {
        extraKeysState.textInputDraft = savedTextInput
    }
    composeView.setContent {
        TerminalShellHost(
            terminalView,
            sessionsState,
            extraKeysState,
            snackbarState,
            terminalBackgroundState,
            shellChromeState,
            firstRunState,
            paletteState,
            snippetChipsState,
            linkActionState,
            callbacks,
            searchSession,
            actionsState,
            statusIndicatorState,
        )
    }
}

@Composable
private fun TerminalShellHost(
    terminalView: View,
    sessionsState: SessionsState,
    extraKeysState: ExtraKeysState,
    snackbarState: SnackbarState,
    terminalBackgroundState: TerminalBackgroundState,
    shellChromeState: ShellChromeState,
    firstRunState: FirstRunState,
    paletteState: PaletteState,
    snippetChipsState: SnippetChipsState,
    linkActionState: LinkActionState,
    callbacks: ShellHostCallbacks,
    searchSession: SearchSession?,
    actionsState: TerminalActionsState,
    statusIndicatorState: StatusIndicatorState,
) {
    val hostView = LocalView.current
    val snackbarHostState = remember { SnackbarHostState() }
    val animationsEnabled = LocalShellAnimationsEnabled.current

    // Deferred, so this composition never reads the session list: the list is reassigned on every
    // title, active and unseen-output change, and reading it here would recompose the terminal and
    // both bars with it. Each consumer reads it inside its own scope instead.
    //
    // Visibility is the state flag alone: the overlay can be reopened from the missing-bootstrap
    // banner while a failsafe session already exists, so an empty session list is not a condition.
    val firstRunOverlayVisible = { firstRunState.visible }
    val firstRunHasSessions = { sessionsState.sessions.isNotEmpty() }

    // Rows are rebuilt from localized labels; snippets join this list once their store exists.
    val paletteLabels = PaletteLabels(
        newSession = stringResource(R.string.palette_action_new_session),
        newFloatSession = stringResource(R.string.palette_action_new_float_session),
        openAppearance = stringResource(R.string.palette_action_appearance),
        openSettings = stringResource(R.string.palette_action_settings),
        toggleKeys = stringResource(R.string.palette_action_toggle_keys),
        paste = stringResource(R.string.palette_action_paste),
        findInTerminal = stringResource(R.string.palette_action_find),
    )
    // The session list is read inside the effect, not in composition, so a title or active change
    // only rebuilds the palette rows. The rows are compared structurally, so an irrelevant field of
    // a session does not republish them.
    LaunchedEffect(paletteLabels) {
        snapshotFlow {
            paletteEntries(sessionsState.sessions, snippetChipsState.items, paletteLabels)
        }
            .distinctUntilChanged()
            .collect { entries -> paletteState.updateEntries(entries) }
    }

    // Whether the sessions bar is expanded. Persisted across rotation; when collapsed, only the
    // floating restore handle stays on screen.
    var sessionsBarExpanded by rememberSaveable { mutableStateOf(true) }

    // Whether the extra-keys grids are expanded. Collapsed, the bar keeps no height and the
    // terminal grows down to the bottom edge, where the floating handle restores the keys. When
    // the chevron is switched off, the grid stays expanded.
    var extraKeysExpanded by rememberSaveable { mutableStateOf(true) }
    val keysHandleVisible = extraKeysState.handleVisible
    val keysExpanded = extraKeysGridExpanded(extraKeysExpanded, keysHandleVisible)
    LaunchedEffect(keysHandleVisible) {
        if (!keysHandleVisible) extraKeysExpanded = true
    }

    // Measured heights of the bars, so a handle parked at the bottom rests above them instead of
    // under them. A hidden bar keeps the last height it measured: its exit is a fade, and
    // `onSizeChanged` never reports the collapsed zero once the content is disposed. Visibility is
    // applied when the obstruction is computed (see `bottomObstructionPx`), not here.
    var extraKeysBarHeightPx by remember { mutableIntStateOf(0) }

    // Same for a sessions bar placed below the terminal.
    var sessionsBarHeightPx by remember { mutableIntStateOf(0) }

    // Dark-first chrome: the terminal and the extra-keys grid are always dark, so the shell follows
    // them rather than the system light/dark setting. Material You (dark variant) on API 31+,
    // Termux palette fallback elsewhere; see the theme module.
    TermuxShellTheme {
        ShellBackground(
            state = terminalBackgroundState,
            modifier = if (shellChromeState.splashVisible) {
                Modifier.clearAndSetSemantics {}
            } else {
                Modifier
            },
        ) {
            val sessionsAbove = sessionsBarAboveTerminal(LocalAppCustomization.current.layout.sessionBarPlacement)
            val sessionsBar: @Composable (Modifier) -> Unit = { barModifier ->
                ShellSessionsBar(
                    expanded = sessionsBarExpanded,
                    animationsEnabled = animationsEnabled,
                    firstRunOverlayVisible = firstRunOverlayVisible,
                    sessionsState = sessionsState,
                    callbacks = callbacks,
                    chromeAlpha = chromeBackgroundAlpha(shellChromeState.barTransparencyPercent),
                    bellFlash = shellChromeState.bellFlash,
                    onCollapse = { sessionsBarExpanded = false },
                    modifier = barModifier,
                )
            }
            Column(modifier = Modifier.fillMaxSize()) {
                if (sessionsAbove) {
                    sessionsBar(Modifier.onSizeChanged { sessionsBarHeightPx = it.height })
                }

                TerminalPane(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    terminalView = terminalView,
                    snackbarHostState = snackbarHostState,
                    shellChromeState = shellChromeState,
                    actionsState = actionsState,
                )

                if (!sessionsAbove) {
                    sessionsBar(Modifier.onSizeChanged { sessionsBarHeightPx = it.height })
                }

                if (!sessionsState.bootstrapInstalled) {
                    BootstrapInstallBanner(onInstall = callbacks::onInstallBasePackages)
                }

                ShellExtraKeys(
                    extraKeysState = extraKeysState,
                    extraKeysExpanded = keysExpanded,
                    animationsEnabled = animationsEnabled,
                    callbacks = callbacks,
                    terminalView = terminalView,
                    modifier = Modifier.onSizeChanged { extraKeysBarHeightPx = it.height },
                    onToggleKeys = { extraKeysExpanded = false },
                )
            }

            // The keys handle is the restore affordance only: while the grid is expanded the bar's
            // docked header owns the hide-keys control, so nothing floats over the terminal.
            val keysHandleObstructionPx =
                if (!sessionsAbove && sessionsBarExpanded) sessionsBarHeightPx else 0
            ShellHandleLayer(
                sessionsVisible = { !firstRunOverlayVisible() && !sessionsBarExpanded },
                keysVisible = {
                    extraKeysState.visible && extraKeysState.handleVisible && !keysExpanded
                },
                sessionsAtTop = sessionsAbove,
                extraKeysExpanded = keysExpanded,
                bottomObstructionPx = bottomObstructionPx(
                    extraKeysVisible = extraKeysState.visible,
                    extraKeysBarHeightPx = extraKeysBarHeightPx,
                    sessionsExpanded = sessionsBarExpanded,
                    sessionsAtTop = sessionsAbove,
                    sessionsBarHeightPx = sessionsBarHeightPx,
                ),
                keysBottomObstructionPx = keysHandleObstructionPx,
                bellFlash = shellChromeState.bellFlash,
                // Ignore a click during the exit fade: expanding then would put the bar behind the
                // first-run overlay.
                onExpandSessions = { if (!firstRunOverlayVisible()) sessionsBarExpanded = true },
                onToggleKeys = { if (extraKeysState.handleVisible) extraKeysExpanded = !extraKeysExpanded },
                animationsEnabled = animationsEnabled,
            )

            ShellOverlays(
                firstRunOverlayVisible = firstRunOverlayVisible,
                firstRunHasSessions = firstRunHasSessions,
                firstRunState = firstRunState,
                shellChromeState = shellChromeState,
                searchSession = searchSession,
                terminalView = terminalView,
                paletteState = paletteState,
                linkActionState = linkActionState,
                callbacks = callbacks,
            )

            val statusTopObstructionPx = if (sessionsAbove && sessionsBarExpanded) sessionsBarHeightPx else 0
            val snackbarObstructionPx = if (snackbarHostState.currentSnackbarData != null) {
                with(LocalDensity.current) { 64.dp.roundToPx() }
            } else {
                0
            }
            val statusBottomObstructionPx = bottomObstructionPx(
                extraKeysVisible = extraKeysState.visible,
                extraKeysBarHeightPx = extraKeysBarHeightPx,
                sessionsExpanded = sessionsBarExpanded,
                sessionsAtTop = sessionsAbove,
                sessionsBarHeightPx = sessionsBarHeightPx,
            ) + snackbarObstructionPx
            StatusIndicatorOverlay(
                state = statusIndicatorState,
                suppressed = { firstRunOverlayVisible() || shellChromeState.splashVisible },
                modifier = Modifier.matchParentSize(),
                topObstructionPx = statusTopObstructionPx,
                bottomObstructionPx = statusBottomObstructionPx,
            )
        }
    }

    // The visual bell lights the chrome for a moment; a bell arriving during the flash bumps the
    // sequence, restarting the timer instead of being lost.
    LaunchedEffect(shellChromeState.bellSequence) {
        if (shellChromeState.bellSequence <= 0) return@LaunchedEffect
        delay(ShellChromeState.BELL_FLASH_MILLIS)
        shellChromeState.clearBellFlash()
    }

    LaunchedEffect(snackbarState.sequence) {
        if (snackbarState.sequence <= 0) return@LaunchedEffect

        val message = snackbarState.message ?: return@LaunchedEffect
        val undoLabel = snackbarState.undoLabel
        val result = if (undoLabel != null) {
            snackbarHostState.showSnackbar(message, actionLabel = undoLabel, duration = SnackbarDuration.Short)
        } else {
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
        if (result == SnackbarResult.ActionPerformed) callbacks.onSnackbarUndo()
    }

    SideEffect {
        // The Compose host (AndroidComposeView) is itself focusable(-in-touch-mode), so it keeps
        // focus for the Compose tree. An embedded Android view that calls requestFocus() (the
        // terminal does so on tap) would then never become the focused Android view, and the IME
        // would bind its input connection to the host instead of the terminal, so the soft
        // keyboard would never show. Hand focus to descendants instead.
        hostView.isFocusable = false
        hostView.isFocusableInTouchMode = false
        (hostView as? ViewGroup)?.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
    }
}
