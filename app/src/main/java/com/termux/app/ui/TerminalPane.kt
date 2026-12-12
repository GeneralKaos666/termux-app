package com.termux.app.ui

import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.termux.app.ui.keys.ExtraKeysHandle
import com.termux.app.ui.keys.ExtraKeysState
import com.termux.app.ui.terminal.TerminalActionsMenu
import com.termux.app.ui.terminal.TerminalActionsState
import com.termux.app.ui.theme.LocalShellAnimationsEnabled
import com.termux.app.ui.theme.ShellEaseOut
import com.termux.app.ui.theme.ShellMotion

/** The weighted terminal area: the embedded view, the extra-keys handle and the snackbar host. */
@Composable
internal fun TerminalPane(
    modifier: Modifier,
    terminalView: View,
    extraKeysState: ExtraKeysState,
    extraKeysExpanded: Boolean,
    onToggleKeys: () -> Unit,
    snackbarHostState: SnackbarHostState,
    chromeAlpha: Float,
    shellChromeState: ShellChromeState,
    actionsState: TerminalActionsState,
) {
    // The terminal view is painted transparent (its default background is the window decor colour
    // behind the Compose host), so the background picture drawn behind the whole shell shows
    // through it.
    Box(
        modifier = modifier
            // Terminal margin, not shell margin: the bars stay flush with the screen edges, and
            // the decor background (the terminal background colour) is only exposed around the
            // terminal itself, where it belongs.
            .padding(
                horizontal = shellChromeState.terminalMarginHorizontalDp.dp,
                vertical = shellChromeState.terminalMarginVerticalDp.dp,
            ),
    ) {
        AndroidView(factory = { terminalView })

        // Anchored inside the terminal area, so the More menu opens over the terminal instead of
        // the platform's unthemed context-menu window.
        TerminalActionsMenu(actionsState)

        // The extra-keys collapse handle floats over the terminal at the bottom-end corner instead
        // of inside the bar, so it never covers the last key of the grid; collapsed, it sits at the
        // bottom edge like SessionsRestoreHandle.
        val animationsEnabled = LocalShellAnimationsEnabled.current
        AnimatedVisibility(
            visible = extraKeysState.visible,
            enter = if (animationsEnabled) {
                fadeIn(tween(ShellMotion.SHORT_MS, easing = ShellEaseOut))
            } else {
                EnterTransition.None
            },
            exit = if (animationsEnabled) {
                fadeOut(tween(ShellMotion.SHORT_MS, easing = ShellEaseOut))
            } else {
                ExitTransition.None
            },
            modifier = Modifier.align(Alignment.BottomEnd),
        ) {
            ExtraKeysHandle(
                keysVisible = extraKeysExpanded,
                onToggle = onToggleKeys,
                backgroundAlpha = chromeAlpha,
                modifier = Modifier.padding(4.dp),
            )
        }

        // Inside the terminal area, not over the whole shell: a snackbar must not cover the
        // extra-keys bar (or the writing field) while the user is typing.
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}
