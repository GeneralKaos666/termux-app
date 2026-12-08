package com.termux.app.ui

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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

/** First-run overlay, intro splash, search dialog, palette and link action sheet. */
@Composable
internal fun ShellOverlays(
    firstRunOverlayVisible: Boolean,
    firstRunState: FirstRunState,
    shellChromeState: ShellChromeState,
    searchSession: SearchSession?,
    terminalView: View,
    paletteState: PaletteState,
    linkActionState: LinkActionState,
    callbacks: ShellHostCallbacks,
) {
    // First-run onboarding covers the whole shell until the first session exists.
    if (firstRunOverlayVisible) {
        FirstRunOverlay(
            installing = firstRunState.installing,
            stage = firstRunState.stage,
            failed = firstRunState.failed,
            onInstall = callbacks::onFirstRunInstall,
            onSkip = callbacks::onFirstRunSkip,
        )
    }

    IntroSplash(
        visible = shellChromeState.splashVisible,
        onDone = shellChromeState::dismissSplash,
    )

    if (searchSession != null && searchSession.state.visible) {
        Dialog(
            onDismissRequest = {
                searchSession.close()
                terminalView.isFocusable = true
                terminalView.isFocusableInTouchMode = true
                terminalView.requestFocus()
            },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                SearchBar(
                    state = searchSession.state,
                    onQueryChange = searchSession::updateQuery,
                    onToggleCase = { searchSession.setIgnoreCase(!searchSession.state.ignoreCase) },
                    onToggleRegex = { searchSession.setUseRegex(!searchSession.state.useRegex) },
                    onToggleWord = { searchSession.setWholeWord(!searchSession.state.wholeWord) },
                    onPrevious = searchSession::previous,
                    onNext = searchSession::next,
                    onClose = {
                        searchSession.close()
                        terminalView.isFocusable = true
                        terminalView.isFocusableInTouchMode = true
                        terminalView.requestFocus()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                )
            }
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
