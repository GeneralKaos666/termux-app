package com.termux.app.ui

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.termux.app.domain.palette.PaletteEntry
import com.termux.app.ui.firstrun.FirstRunOverlay
import com.termux.app.ui.firstrun.FirstRunState
import com.termux.app.ui.palette.CommandPalette
import com.termux.app.ui.palette.PaletteState
import com.termux.app.ui.search.SearchBar
import com.termux.app.ui.search.SearchSession
import com.termux.app.ui.splash.IntroSplash
import com.termux.app.ui.terminal.LinkActionSheet
import com.termux.app.ui.terminal.LinkActionState
import com.termux.app.ui.theme.AnimatedShellDialog
import com.termux.app.ui.theme.FullscreenShellDialogProperties

/**
 * First-run overlay, intro splash, search dialog, palette and link action sheet.
 *
 * [firstRunOverlayVisible] is read here rather than by the shell root, so a session list change does
 * not recompose the terminal and both bars.
 */
@Composable
internal fun ShellOverlays(
    firstRunOverlayVisible: () -> Boolean,
    firstRunHasSessions: () -> Boolean,
    firstRunState: FirstRunState,
    shellChromeState: ShellChromeState,
    searchSession: SearchSession?,
    terminalView: View,
    paletteState: PaletteState,
    linkActionState: LinkActionState,
    callbacks: ShellHostCallbacks,
) {
    val firstRunVisible = firstRunOverlayVisible()
    LaunchedEffect(firstRunVisible) {
        if (firstRunVisible) shellChromeState.dismissSplash()
    }
    // First-run onboarding covers the whole shell; the missing-bootstrap banner can open it again
    // while a session already exists.
    AnimatedShellDialog(
        visible = firstRunVisible,
        // Back and outside dismissal follow the same explicit exit as the Skip/Close button.
        onDismissRequest = callbacks::onFirstRunSkip,
        properties = FullscreenShellDialogProperties,
    ) {
        FirstRunOverlay(
            installing = firstRunState.installing,
            stage = firstRunState.stage,
            failed = firstRunState.failed,
            failureReason = firstRunState.failureReason,
            hasSession = firstRunHasSessions(),
            onInstall = callbacks::onFirstRunInstall,
            onSkip = callbacks::onFirstRunSkip,
            onCancelInstall = callbacks::onFirstRunCancel,
        )
    }

    // The onboarding panel already covers the shell; running the intro underneath would only burn
    // its 560 ms unseen.
    IntroSplash(
        visible = shellChromeState.splashVisible && !firstRunVisible,
        onDone = shellChromeState::dismissSplash,
    )

    val searchVisible = searchSession?.state?.visible == true
    val closeSearch = {
        searchSession?.close()
        restoreTerminalFocusAfterSearch(terminalView)
        Unit
    }
    AnimatedShellDialog(
        visible = searchVisible,
        onDismissRequest = closeSearch,
        properties = FullscreenShellDialogProperties,
    ) {
        val session = searchSession ?: return@AnimatedShellDialog
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            SearchBar(
                state = session.state,
                onQueryChange = session::updateQuery,
                onToggleCase = { session.setIgnoreCase(!session.state.ignoreCase) },
                onToggleRegex = { session.setUseRegex(!session.state.useRegex) },
                onToggleWord = { session.setWholeWord(!session.state.wholeWord) },
                onPrevious = session::previous,
                onNext = session::next,
                onClose = { closeSearch() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
            )
        }
    }

    CommandPalette(
        state = paletteState,
        onChoose = { entry: PaletteEntry ->
            paletteState.close()
            callbacks.onPaletteAction(entry.action, entry.payload)
        },
        onDismiss = paletteState::close,
    )

    LinkActionSheet(
        state = linkActionState,
        onAction = { action, url ->
            linkActionState.dismiss()
            callbacks.onLinkAction(action, url)
        },
        onDismiss = linkActionState::dismiss,
    )
}
