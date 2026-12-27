package com.termux.app.data.help

import com.termux.shared.termux.terminal.TermuxTerminalSessionClientBase
import com.termux.terminal.TerminalSession
import kotlinx.coroutines.CompletableDeferred

/** Client for one hidden Help command session: records the shell pid and completion status. */
class HelpSessionClient : TermuxTerminalSessionClientBase() {

    @Volatile
    var shellPid: Int = 0
        private set

    @Volatile
    var exitStatus: Int? = null
        private set

    val finished = CompletableDeferred<Unit>()

    override fun setTerminalShellPid(session: TerminalSession, pid: Int) {
        shellPid = pid
    }

    override fun onSessionFinished(finishedSession: TerminalSession) {
        exitStatus = runCatching { finishedSession.exitStatus }.getOrNull()
        finished.complete(Unit)
    }
}
