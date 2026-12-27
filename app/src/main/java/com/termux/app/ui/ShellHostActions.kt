package com.termux.app.ui

import com.termux.app.domain.customization.component.SessionBarAction
import com.termux.app.domain.palette.PaletteAction
import com.termux.app.domain.terminal.LinkAction
import com.termux.shared.termux.extrakeys.ExtraKeysView
import com.termux.terminal.TerminalSession

/**
 * [ShellHostCallbacks] implementation for the activity. The host supplies the activity operations
 * so this class holds the callback logic without exposing the activity's private state.
 */
class ShellHostActions(private val host: Host) : ShellHostCallbacks {
    interface Host {
        fun closeSearchIfOpen()
        fun selectSession(id: Int)
        fun renameSession(id: Int)
        fun closeSession(id: Int)
        fun moveSession(id: Int, toIndex: Int)
        fun addNewSession(): TerminalSession?
        fun showNewFloatSession()
        fun currentSession(): TerminalSession?
        fun postDelayed(delayMs: Long, action: Runnable)
        fun writeToSession(session: TerminalSession, text: String)
        fun openPalette()
        fun handleSessionBarAction(action: SessionBarAction)
        fun openAppearance()
        fun openSettings()
        fun toggleKeys()
        fun pasteFromClipboard()
        fun openSearch()
        fun onExtraKeysViewCreated(page: Int, view: ExtraKeysView)
        fun onExtraKeysViewReleased(page: Int)
        fun sendExtraKeysText(session: TerminalSession, text: String)
        fun runSnackbarUndo()
        fun openUrl(url: String)
        fun copyUrl(url: String)
        fun shareUrl(url: String)
        fun startFirstRunInstall()
        fun skipFirstRun()
        fun cancelFirstRunInstall()
    }

    override fun onSessionSelected(id: Int) {
        host.closeSearchIfOpen()
        host.selectSession(id)
    }

    override fun onSessionRename(id: Int) = host.renameSession(id)

    override fun onSessionClose(id: Int) = host.closeSession(id)

    override fun onSessionMoved(id: Int, toIndex: Int) = host.moveSession(id, toIndex)

    override fun onNewSession() {
        host.addNewSession()
    }

    override fun onNewFloatSession() = host.showNewFloatSession()

    override fun onStarterCommand(command: String) {
        val session = host.addNewSession() ?: return
        // The shell process starts asynchronously. Retry briefly instead of dropping the command
        // when the first check lands before `isRunning()` flips.
        var attempts = 0
        val write = object : Runnable {
            override fun run() {
                if (host.currentSession() !== session) return
                if (session.isRunning()) {
                    host.writeToSession(session, command + "\r")
                } else if (++attempts <= STARTER_COMMAND_ATTEMPTS) {
                    host.postDelayed(STARTER_COMMAND_RETRY_MS, this)
                }
            }
        }
        host.postDelayed(STARTER_COMMAND_RETRY_MS, write)
    }

    override fun onInsertText(text: String) {
        // Insert only: the user decides when to run it.
        host.currentSession()?.let { host.writeToSession(it, text) }
    }

    override fun onOpenPalette() = host.openPalette()

    override fun onSessionBarAction(action: SessionBarAction) = host.handleSessionBarAction(action)

    override fun onPaletteAction(action: PaletteAction, payload: String?) {
        when (action) {
            PaletteAction.NEW_SESSION -> host.addNewSession()
            PaletteAction.NEW_FLOAT_SESSION -> host.showNewFloatSession()
            PaletteAction.JUMP_SESSION -> if (payload != null) host.selectSession(Integer.parseInt(payload))
            PaletteAction.OPEN_APPEARANCE -> host.openAppearance()
            PaletteAction.OPEN_SETTINGS -> host.openSettings()
            PaletteAction.TOGGLE_KEYS -> host.toggleKeys()
            PaletteAction.PASTE -> host.pasteFromClipboard()
            PaletteAction.RUN_SNIPPET ->
                // Insert the command only: the user decides when to press Enter.
                if (payload != null) host.currentSession()?.let { host.writeToSession(it, payload) }
            PaletteAction.FIND_IN_TERMINAL -> host.openSearch()
        }
    }

    override fun onExtraKeysViewCreated(page: Int, view: ExtraKeysView) =
        host.onExtraKeysViewCreated(page, view)

    override fun onExtraKeysViewReleased(page: Int) = host.onExtraKeysViewReleased(page)

    override fun onExtraKeysTextSend(text: String) {
        val session = host.currentSession() ?: return
        host.sendExtraKeysText(session, text)
    }

    override fun onSnackbarUndo() = host.runSnackbarUndo()

    override fun onLinkAction(action: LinkAction, url: String) {
        when (action) {
            LinkAction.OPEN -> host.openUrl(url)
            LinkAction.COPY -> host.copyUrl(url)
            LinkAction.SHARE -> host.shareUrl(url)
        }
    }

    override fun onFirstRunInstall() = host.startFirstRunInstall()

    override fun onFirstRunSkip() = host.skipFirstRun()

    override fun onFirstRunCancel() = host.cancelFirstRunInstall()

    override fun onInstallBasePackages() = host.startFirstRunInstall()

    private companion object {
        /** 20 × 100 ms gives a cold shell two seconds to report that it is running. */
        const val STARTER_COMMAND_ATTEMPTS = 20
        const val STARTER_COMMAND_RETRY_MS = 100L
    }
}
