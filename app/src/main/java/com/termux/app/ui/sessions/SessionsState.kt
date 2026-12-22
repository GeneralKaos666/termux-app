package com.termux.app.ui.sessions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.app.domain.sessions.SessionItem
import com.termux.app.domain.sessions.StarterCommand

/**
 * Compose-observable snapshot of the sessions shown in the sessions bar.
 *
 * Owned by the Java [TermuxActivity], which rebuilds and assigns [sessions] whenever
 * the service session list changes (see `TermuxActivity.refreshSessionsBar()`). The property
 * setter is intentionally public so Java can assign it directly; Compose recomposes on assignment.
 */
class SessionsState {
    var sessions: List<SessionItem> by mutableStateOf(emptyList())

    /** Start-here chips for the empty bar; empty once a session exists or before bootstrap. */
    var starterCommands: List<StarterCommand> by mutableStateOf(emptyList())

    /** Whether the bootstrap prefix is installed; false shows the persistent install banner. */
    var bootstrapInstalled: Boolean by mutableStateOf(true)

    /**
     * Marks [id] as having unseen output on its [SessionItem]; the caller skips the call when the
     * flag is already set. The item is the single source of the flag.
     */
    fun markUnseen(id: Int) {
        if (sessions.none { it.id == id && !it.unseenOutput }) return
        sessions = sessions.map { if (it.id == id) it.copy(unseenOutput = true) else it }
    }

    /** Clears the flag on [id] once the user selects the tab. */
    fun markSelected(id: Int) {
        sessions = sessions.map { if (it.id == id) it.copy(unseenOutput = false) else it }
    }
}
