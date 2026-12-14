package com.termux.app.domain.sessions

import java.io.File
import java.io.IOException

/**
 * Reads the command running in the foreground of a shell from `/proc`, without JNI.
 *
 * The shell's `stat` carries the process group the terminal has in the foreground (`tpgid`), and
 * the group leader's `comm` is the command name. `/proc/<pid>/task/<pid>/children` is not available
 * on every Android kernel, so the group id is the only portable signal. Everything here is
 * best-effort: a denied or vanished entry means "no command label", never an error the tab shows.
 */
@JvmOverloads
fun readForegroundCommand(pid: Int, procRoot: File = File("/proc")): String? {
    if (pid < 1) return null
    return try {
        val shellStat = File(procRoot, "$pid/stat").readText()
        val tpgid = parseTpgid(shellStat) ?: return null
        // When nothing else runs, the shell's own group is the foreground group.
        if (tpgid < 1 || tpgid == pid) return null
        // The leader may exit between the two reads; a missing entry means "no label".
        val leaderStat = runCatching { File(procRoot, "$tpgid/stat").readText() }.getOrNull()
            ?: return null
        parseStatComm(leaderStat)
    } catch (e: IOException) {
        null
    } catch (e: SecurityException) {
        null
    }
}

/** The command name in a `/proc/<pid>/stat` line, between the first `(` and the last `)`. */
internal fun parseStatComm(stat: String): String? {
    val open = stat.indexOf('(')
    val close = stat.lastIndexOf(')')
    if (open < 0 || close <= open) return null
    return stat.substring(open + 1, close)
}

/**
 * The foreground process group id from a `/proc/<pid>/stat` line: the sixth whitespace field after
 * the closing parenthesis (state, ppid, pgrp, session, tty_nr, tpgid).
 */
internal fun parseTpgid(stat: String): Int? {
    val close = stat.lastIndexOf(')')
    if (close < 0) return null
    val fields = stat.substring(close + 1).trim().split(Regex("\\s+"))
    return fields.getOrNull(5)?.toIntOrNull()
}
