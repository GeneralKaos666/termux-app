package com.termux.app.data.backup

import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Wraps a hidden session's client so its finish is reported exactly once, even when the client
 * reports it twice.
 *
 * Kotlin interface delegation does not forward Java default methods, so the callbacks that
 * [TerminalSessionClient] gives default bodies must be overridden and delegated explicitly.
 */
class HiddenSessionClient(
    private val delegate: TerminalSessionClient,
    private val onFinish: (TerminalSession) -> Unit,
) : TerminalSessionClient by delegate {

    private val finishReported = AtomicBoolean(false)

    /** True once [onSessionFinished] ran, so a session that already ended is not tracked. */
    val reportedFinished: Boolean get() = finishReported.get()

    override fun setTerminalShellPid(session: TerminalSession, pid: Int) {
        delegate.setTerminalShellPid(session, pid)
    }

    override fun onPasteTextFromClipboard(session: TerminalSession?) {
        delegate.onPasteTextFromClipboard(session)
    }

    override fun onTerminalCursorStateChange(state: Boolean) {
        delegate.onTerminalCursorStateChange(state)
    }

    override fun getTerminalCursorStyle(): Int? = delegate.terminalCursorStyle

    override fun onSessionFinished(finishedSession: TerminalSession) {
        try {
            delegate.onSessionFinished(finishedSession)
        } finally {
            if (finishReported.compareAndSet(false, true)) onFinish(finishedSession)
        }
    }
}
