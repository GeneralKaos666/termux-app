package com.termux.app.terminal

import com.termux.app.domain.customization.statusindicator.StatusIndicatorEvent
import com.termux.app.domain.customization.statusindicator.StatusIndicatorRules
import com.termux.terminal.TerminalSession

/**
 * Routes terminal session callbacks to the session status indicator and tracks explicitly closed
 * sessions. The activity's [com.termux.app.TermuxActivity.showStatusIndicator] applies the
 * activity-level visibility, legacy-property and settings gates.
 */
internal class StatusIndicatorRouter(
    private val show: (StatusIndicatorEvent, TerminalSession?) -> Unit,
) {
    private val explicitlyClosedHandles: MutableSet<String> = HashSet()

    /** A session switch reports the session that became current. */
    fun onSwitch(currentSession: TerminalSession?) {
        show(StatusIndicatorEvent.SWITCH, currentSession)
    }

    /** Only background sessions report title changes. */
    fun onTitleChanged(updatedSession: TerminalSession, currentSession: TerminalSession?) {
        if (updatedSession !== currentSession) {
            show(StatusIndicatorEvent.TITLE_CHANGED, updatedSession)
        }
    }

    /**
     * Reports a natural background exit unless the user explicitly closed the session. Returns
     * whether the session was explicitly closed so the caller can remove it even if it is current.
     */
    fun onSessionFinished(
        finishedSession: TerminalSession,
        index: Int,
        isCurrent: Boolean,
    ): Boolean {
        val explicitlyClosed = explicitlyClosedHandles.remove(finishedSession.mHandle)
        if (index >= 0 &&
            StatusIndicatorRules.shouldEmitExited(isCurrent, explicitlyClosed)
        ) {
            show(StatusIndicatorEvent.EXITED, finishedSession)
        }
        return explicitlyClosed
    }

    /** An explicit close emits CLOSED and records a running session for later exit suppression. */
    fun onClosed(session: TerminalSession, willExitLater: Boolean) {
        show(StatusIndicatorEvent.CLOSED, session)
        if (willExitLater) explicitlyClosedHandles.add(session.mHandle)
    }

    /** New sessions report CREATED only when the activity already had a session before. */
    fun onCreated(hadSessionsBefore: Boolean, newSession: TerminalSession) {
        if (StatusIndicatorRules.shouldEmitCreated(hadSessionsBefore)) {
            show(StatusIndicatorEvent.CREATED, newSession)
        }
    }

    /** A visual bell reports the current session, which may not exist yet. */
    fun onBell(currentSession: TerminalSession?) {
        show(StatusIndicatorEvent.BELL, currentSession)
    }
}
