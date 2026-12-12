package com.termux.app.ui

import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.termux.app.ui.keys.ExtraKeysBar
import com.termux.app.ui.keys.ExtraKeysState
import com.termux.app.ui.sessions.SessionsBar
import com.termux.app.ui.sessions.SessionsRestoreHandle
import com.termux.app.ui.sessions.SessionsState
import com.termux.app.ui.snippets.SnippetChipsState
import com.termux.app.domain.customization.paletteBarEnabled
import com.termux.app.ui.theme.LocalAppCustomization
import com.termux.app.ui.theme.ShellEaseOut

/**
 * The sessions tab bar, hidden under the first-run overlay and while collapsed.
 *
 * [firstRunOverlayVisible] is read here rather than by the shell root, so a session list change
 * does not recompose the terminal and both bars.
 */
@Composable
internal fun ShellSessionsBar(
    expanded: Boolean,
    animationsEnabled: Boolean,
    firstRunOverlayVisible: () -> Boolean,
    sessionsState: SessionsState,
    callbacks: ShellHostCallbacks,
    chromeAlpha: Float,
    bellFlash: Boolean,
    onCollapse: () -> Unit,
) {
    if (firstRunOverlayVisible()) return
    val layout = LocalAppCustomization.current.layout
    // Method references capture the callbacks object; remembering them keeps the bar's parameters
    // stable when nothing it renders changed. Without this every recomposition of the shell hands
    // the bar new lambdas.
    val onSelect = remember(callbacks) { callbacks::onSessionSelected }
    val onRename = remember(callbacks) { callbacks::onSessionRename }
    val onClose = remember(callbacks) { callbacks::onSessionClose }
    val onMove = remember(callbacks) { callbacks::onSessionMoved }
    val onNewSession = remember(callbacks) { callbacks::onNewSession }
    val onNewFloatSession = remember(callbacks) { callbacks::onNewFloatSession }
    val onStarterCommand = remember(callbacks) { callbacks::onStarterCommand }
    val onOpenPalette = remember(callbacks) { callbacks::onOpenPalette }
    AnimatedVisibility(
        visible = expanded,
        enter = if (animationsEnabled) fadeIn(ChromeFadeIn) else EnterTransition.None,
        exit = if (animationsEnabled) fadeOut(ChromeFadeOut) else ExitTransition.None,
    ) {
        SessionsBar(
            sessions = sessionsState.sessions,
            onSelect = onSelect,
            onRename = onRename,
            onClose = onClose,
            onMove = onMove,
            onNewSession = onNewSession,
            onNewFloatSession = onNewFloatSession,
            onCollapse = onCollapse,
            onStarterCommand = onStarterCommand,
            onOpenPalette = onOpenPalette,
            backgroundAlpha = chromeAlpha,
            starterCommands = sessionsState.starterCommands,
            bellFlash = bellFlash,
            density = layout.sessionBarDensity,
            visibleActions = remember(layout.visibleSessionActions, layout.paletteTrigger) {                layout.visibleSessionActions.filter {
                    it != com.termux.app.domain.customization.SessionAction.PALETTE ||
                        paletteBarEnabled(layout.paletteTrigger)
                }
            },
        )
    }
}

/** The extra-keys pager, including its collapse handle state. */
@Composable
internal fun ShellExtraKeys(
    extraKeysState: ExtraKeysState,
    extraKeysExpanded: Boolean,
    snippetChipsState: SnippetChipsState,
    savedTextInput: String?,
    animationsEnabled: Boolean,
    callbacks: ShellHostCallbacks,
    terminalView: View,
    chromeAlpha: Float,
) {
    AnimatedVisibility(
        visible = extraKeysState.visible,
        enter = if (animationsEnabled) fadeIn(ChromeFadeIn) else EnterTransition.None,
        exit = if (animationsEnabled) fadeOut(ChromeFadeOut) else ExitTransition.None,
    ) {
        ExtraKeysBar(
            snippets = snippetChipsState.items,
            onInsertSnippet = callbacks::onInsertText,
            state = extraKeysState,
            keysVisible = extraKeysExpanded,
            initialText = savedTextInput,
            animationsEnabled = animationsEnabled,
            callbacks = callbacks,
            // The pager adopted a page change that is not the writing field (a swipe or collapse,
            // mirroring setExtraKeysTextInputVisible(false) in TermuxActivity): the keyboard should
            // now follow the terminal again.
            onLeaveWritingPage = { terminalView.requestFocus() },
            backgroundAlpha = chromeAlpha,
        )
    }
}

/**
 * While the sessions bar is collapsed, a small floating handle at the top corner restores it.
 * Hidden with the bar under the first-run overlay. It fades in only after the bar has finished
 * leaving, so a control does not pop into the corner while the bar is still on screen; expanding is
 * immediate, since the user just asked for the bar.
 *
 * [firstRunOverlayVisible] is read here rather than by the shell root, so a session list change does
 * not recompose the terminal and both bars.
 */
@Composable
internal fun BoxScope.ShellRestoreHandle(
    firstRunOverlayVisible: () -> Boolean,
    sessionsBarExpanded: Boolean,
    animationsEnabled: Boolean,
    atTop: Boolean,
    bottomInsetDp: Int = 0,
    onExpand: () -> Unit,
    chromeAlpha: Float,
    bellFlash: Boolean,
) {
    val hiddenByFirstRun = firstRunOverlayVisible()
    AnimatedVisibility(
        visible = !hiddenByFirstRun && !sessionsBarExpanded,
        enter = if (animationsEnabled) {
            fadeIn(tween(120, delayMillis = 120, easing = ShellEaseOut))
        } else {
            EnterTransition.None
        },
        exit = if (animationsEnabled) fadeOut(tween(80, easing = ShellEaseOut)) else ExitTransition.None,
        modifier = Modifier.align(if (atTop) Alignment.TopEnd else Alignment.BottomEnd),
    ) {
        SessionsRestoreHandle(
            // Ignore a click during the 80 ms exit: expanding then would put the bar behind the
            // first-run overlay.
            onExpand = { if (!hiddenByFirstRun) onExpand() },
            pointsUp = !atTop,
            backgroundAlpha = chromeAlpha,
            bellFlash = bellFlash,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp, end = 4.dp, bottom = (4 + bottomInsetDp).dp),
        )
    }
}
