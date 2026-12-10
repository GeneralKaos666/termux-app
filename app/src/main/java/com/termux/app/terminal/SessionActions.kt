package com.termux.app.terminal

/**
 * The decisions `TermuxActivity` makes when a session row is tapped, closed or dragged.
 *
 * The activity still owns the dialogs, the snackbar and the service calls; only the yes/no part
 * lives here so it can be tested without an activity.
 */
object SessionActions {

    /**
     * Whether closing a session must ask first. A running process would be killed, so it is
     * confirmed; an already finished session is closed straight away.
     */
    fun needsCloseConfirmation(isRunning: Boolean): Boolean = isRunning

    /**
     * The index to move a session to, or `null` when the move would do nothing.
     *
     * A session that the service no longer knows has `fromIndex < 0`, and a drop on its own row
     * has `fromIndex == toIndex`; both are no-ops rather than an error.
     */
    fun moveTarget(fromIndex: Int, toIndex: Int): Int? =
        if (fromIndex < 0 || fromIndex == toIndex) null else toIndex
}
