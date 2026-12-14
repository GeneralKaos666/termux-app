package com.termux.app.domain.sessions

/**
 * Keeps the last foreground-command read per process for a short while. The tab bar refreshes on
 * every session change, and each read walks `/proc`; the label does not need to be fresher than a
 * second. The clock is injected by the caller so the domain layer stays free of Android APIs.
 */
internal class ForegroundCommandCache(
    private val ttlMillis: Long = 1000L,
    private val clock: () -> Long,
    private val read: (Int) -> String? = { readForegroundCommand(it) },
) {
    private var pid = -1
    private var value: String? = null
    private var readAt = Long.MIN_VALUE

    @Synchronized
    fun command(pid: Int): String? {
        val now = clock()
        if (pid == this.pid && now - readAt < ttlMillis) return value
        val fresh = read(pid)
        this.pid = pid
        value = fresh
        readAt = now
        return fresh
    }
}

/** How old a shown foreground label may get before the tab bar reads it again. */
internal const val FOREGROUND_LABEL_REFRESH_MS = 2000L

/**
 * Whether the tab bar must read the foreground command again. A session's pid never changes, so
 * the pid alone cannot decide: without an age check the label would stick to the command that was
 * running the first time the session became active.
 */
internal fun shouldReadForegroundLabel(
    cached: Pair<Int, String?>?,
    pid: Int,
    readAtMillis: Long?,
    nowMillis: Long,
    refreshMillis: Long = FOREGROUND_LABEL_REFRESH_MS,
): Boolean {
    if (pid <= 0) return false
    if (cached == null || cached.first != pid) return true
    if (readAtMillis == null) return true
    return nowMillis - readAtMillis >= refreshMillis
}
