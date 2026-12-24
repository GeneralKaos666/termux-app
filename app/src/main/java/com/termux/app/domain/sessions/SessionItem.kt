package com.termux.app.domain.sessions

/**
 * Immutable projection of a single terminal session for the top sessions bar.
 *
 * This is the Compose-facing model; it deliberately carries no Android or session-service
 * references so it can be built and diffed purely from primitive session fields.
 *
 * @property id Stable identity of the session for as long as it exists, assigned by the activity
 *   and never reused while it lives. This is deliberately not the service list index: selection
 *   callbacks carry it and the activity maps it back to the session, and list mutations cannot
 *   shift one session's identity onto another.
 * @property title Single-line label shown on the tab.
 * @property running Whether the session process is still running.
 * @property exitCode Exit code of the session process; only meaningful when [running] is false.
 * @property active Whether this session is currently attached to the terminal view.
 * @property busy True when a foreground command is running or the session emitted output recently.
 * @property subtitle Optional second line: working directory and foreground command, already
 *   shortened for the tab. Null means the tab shows its title alone.
 * @property unseenOutput True when the session produced output while it was not the active tab.
 */
data class SessionItem(
    val id: Int,
    val title: String,
    val running: Boolean,
    val exitCode: Int,
    val active: Boolean,
    val busy: Boolean = false,
    val subtitle: String? = null,
    val unseenOutput: Boolean = false,
)

/** Legacy status used while the session-tab renderer moves to [SessionStatus]. */
enum class SessionState { RUNNING, EXITED_SUCCESS, EXITED_ERROR }

/** Legacy state derivation kept for callers not yet migrated to [sessionStatus]. */
fun sessionState(running: Boolean, exitCode: Int): SessionState =
    when {
        running -> SessionState.RUNNING
        exitCode == 0 -> SessionState.EXITED_SUCCESS
        else -> SessionState.EXITED_ERROR
    }

/** Coarse state of a session, used to pick the tab's status icon, glyph and color. */
enum class SessionStatus { IDLE, BUSY, UNSEEN, EXITED_SUCCESS, EXITED_ERROR }

/**
 * Maps a session's lifecycle, recent activity and unseen-output flag to its [SessionStatus].
 * Exited states win over activity flags; among running sessions unseen output wins over busy.
 */
fun sessionStatus(running: Boolean, exitCode: Int, busy: Boolean, unseen: Boolean): SessionStatus =
    when {
        !running && exitCode != 0 -> SessionStatus.EXITED_ERROR
        !running -> SessionStatus.EXITED_SUCCESS
        unseen -> SessionStatus.UNSEEN
        busy -> SessionStatus.BUSY
        else -> SessionStatus.IDLE
    }

/**
 * Builds the single-line tab title for a session: the user-set name if present, otherwise the
 * terminal title, otherwise a numbered fallback. Flattened from the two-line title composition in
 * `TermuxSessionsListViewController` so it fits on one tab.
 *
 * The fallback number is derived from the session's stable [id] so that reordering a session with
 * no explicit name/terminal title does not rename it (the old behaviour incorrectly used the
 * list index).
 */
fun sessionTitle(id: Int, name: String?, terminalTitle: String?): String {
    name?.takeIf { it.isNotBlank() }?.let { return it }
    terminalTitle?.takeIf { it.isNotBlank() }?.let { return it }
    return "Session $id"
}

/** Convenience factory for a [SessionItem] from raw session fields. */
fun sessionItem(
    id: Int,
    name: String?,
    terminalTitle: String?,
    running: Boolean,
    exitCode: Int,
    active: Boolean,
): SessionItem = SessionItem(
    id = id,
    title = sessionTitle(id, name, terminalTitle),
    running = running,
    exitCode = exitCode,
    active = active,
)
