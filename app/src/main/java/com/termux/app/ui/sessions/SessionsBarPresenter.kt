package com.termux.app.ui.sessions

import com.termux.app.domain.sessions.SessionItem
import com.termux.app.domain.sessions.SessionSnapshot
import com.termux.app.domain.sessions.StarterCommand
import com.termux.app.domain.sessions.sessionItems
import com.termux.app.domain.sessions.starterChips

/** One session as the bar needs it: display fields plus the stable id and its optional subtitle. */
internal data class SessionRow(
    val snapshot: SessionSnapshot,
    val stableId: Int,
    val active: Boolean,
    val subtitle: String?,
)

internal data class SessionsBarModel(
    val starterCommands: List<StarterCommand>,
    val items: List<SessionItem>,
)

/**
 * Projects [rows] into the sessions-bar state.
 *
 * The stable ids travel with their rows, so reordering the list never moves one session's identity
 * onto another. Starter chips are offered only for the empty bar and only once the bootstrap is
 * installed. [unseen] holds the stable ids that produced output while they were not active.
 */
internal fun presentSessionsBar(
    rows: List<SessionRow>,
    bootstrapInstalled: Boolean,
    unseen: Set<Int>,
): SessionsBarModel {
    val snapshots = rows.map { it.snapshot }
    val ids = rows.map { it.stableId }
    val activeIndex = rows.indexOfFirst { it.active }
    val contexts = rows.mapNotNull { row -> row.subtitle?.let { row.stableId to it } }.toMap()
    return SessionsBarModel(
        starterCommands = if (rows.isEmpty()) starterChips(true, bootstrapInstalled) else emptyList(),
        items = sessionItems(snapshots, ids, activeIndex, contexts, unseen),
    )
}
