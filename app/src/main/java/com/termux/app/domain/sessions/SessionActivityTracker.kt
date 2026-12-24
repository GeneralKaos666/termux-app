package com.termux.app.domain.sessions

/**
 * Tracks which sessions produced terminal output recently.
 *
 * The activity feeds every session-output callback into this tracker, including the active tab,
 * so the status icon can distinguish a quiet prompt from a session that is emitting output. The
 * clock and window are injected so the domain layer has no Android dependency.
 */
class SessionActivityTracker(
    private val windowMillis: Long = DEFAULT_ACTIVITY_WINDOW_MS,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val lastOutputAt = HashMap<Int, Long>()

    /**
     * Records output for [id]. Returns true when the session was inactive before this event, so a
     * caller can skip redundant session-bar refreshes for chatty output.
     */
    fun recordOutput(id: Int): Boolean {
        val now = clock()
        val wasActive = isActive(id, now)
        lastOutputAt[id] = now
        return !wasActive
    }

    /** Whether [id] produced output within the activity window. */
    fun isActive(id: Int, now: Long = clock()): Boolean {
        val at = lastOutputAt[id] ?: return false
        val age = now - at
        return age in 0..windowMillis
    }

    /** Forgets a session that no longer exists. */
    fun remove(id: Int) {
        lastOutputAt.remove(id)
    }

    companion object {
        const val DEFAULT_ACTIVITY_WINDOW_MS = 2_000L
    }
}
