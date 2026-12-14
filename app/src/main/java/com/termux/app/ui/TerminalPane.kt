package com.termux.app.ui

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.termux.app.ui.terminal.PackageProgressBar
import com.termux.app.ui.terminal.PackageProgressState
import com.termux.app.ui.terminal.TerminalActionsMenu
import com.termux.app.ui.terminal.TerminalActionsState

/** The weighted terminal area: the embedded view and the snackbar host. */
@Composable
internal fun TerminalPane(
    modifier: Modifier,
    terminalView: View,
    snackbarHostState: SnackbarHostState,
    shellChromeState: ShellChromeState,
    actionsState: TerminalActionsState,
    packageProgressState: PackageProgressState,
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

        // Inside the terminal area, not over the whole shell: a snackbar must not cover the
        // extra-keys bar (or the writing field) while the user is typing. The package progress
        // strip shares the slot and sits above the snackbar; it is an overlay, so showing it never
        // resizes the terminal.
        Column(
            modifier = Modifier.align(Alignment.BottomCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PackageProgressBar(packageProgressState, modifier = Modifier.padding(bottom = 4.dp))
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}
