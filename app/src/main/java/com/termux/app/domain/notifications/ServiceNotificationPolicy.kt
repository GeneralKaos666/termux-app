package com.termux.app.domain.notifications

/**
 * Whether the foreground service should stop: only when nothing is keeping it alive.
 *
 * [hiddenSessionsRunning] counts sessions that are deliberately kept out of the visible session
 * list, like the backup session. A negative value is treated as none, so a stray extra decrement
 * cannot keep the service alive forever.
 */
fun shouldStopService(
    wakeLockHeld: Boolean,
    sessionCount: Int,
    taskCount: Int,
    floatRunning: Boolean,
    hiddenSessionsRunning: Int,
): Boolean = !wakeLockHeld && sessionCount <= 0 && taskCount <= 0 && !floatRunning &&
    hiddenSessionsRunning <= 0
