package com.termux.app.ui

import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.termux.app.ui.keys.ExtraKeysBar
import com.termux.app.ui.keys.ExtraKeysState
import com.termux.app.ui.sessions.SessionsBar
import com.termux.app.ui.sessions.SessionsState
import com.termux.app.ui.snippets.SnippetChipsState
import com.termux.app.ui.theme.LocalAppCustomization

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
    modifier: Modifier = Modifier,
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
    val onSessionBarAction = remember(callbacks) { callbacks::onSessionBarAction }
    ChromeVisibility(
        visible = expanded,
        animationsEnabled = animationsEnabled,
        modifier = modifier,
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
            onSessionBarAction = onSessionBarAction,
            backgroundAlpha = chromeAlpha,
            starterCommands = sessionsState.starterCommands,
            bellFlash = bellFlash,
            density = layout.sessionBarDensity,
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
    modifier: Modifier = Modifier,
    onToggleKeys: () -> Unit = {},
    onKeysHeightChanged: (Int) -> Unit = {},
) {
    ChromeVisibility(
        visible = extraKeysState.visible,
        animationsEnabled = animationsEnabled,
        modifier = modifier,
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
            showKeysHeader = extraKeysState.handleVisible,
            onHideKeys = onToggleKeys,
            onKeysHeightChanged = onKeysHeightChanged,
        )
    }
}

@Composable
private fun ChromeVisibility(
    visible: Boolean,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = if (animationsEnabled) fadeIn(ChromeFadeIn) else EnterTransition.None,
        exit = if (animationsEnabled) fadeOut(ChromeFadeOut) else ExitTransition.None,
        modifier = modifier,
    ) {
        content()
    }
}

