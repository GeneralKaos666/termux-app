package com.termux.app.termux

import com.termux.app.domain.pkg.PackageProgress
import com.termux.app.domain.pkg.PackageProgressParser
import com.termux.terminal.TerminalSession

/**
 * One package-progress parser per terminal session.
 *
 * The parser is attached to the session's output tap, so a run is followed even while its tab is in
 * the background; the UI only publishes the snapshot of the session the user is looking at. The
 * parser is pure state, so detaching a closed session drops its run.
 */
class PackageProgressRegistry {

    private val parsers = HashMap<TerminalSession, PackageProgressParser>()

    /** Starts following [session]'s output. Idempotent. */
    fun attach(session: TerminalSession) {
        if (parsers.containsKey(session)) return
        val parser = PackageProgressParser()
        parsers[session] = parser
        session.setOutputTap { buffer, length -> parser.feed(buffer, length) }
    }

    /** Stops following [session] and forgets its run. */
    fun detach(session: TerminalSession) {
        session.setOutputTap(null)
        parsers.remove(session)
    }

    /** The latest run of [session], or null when it has none (or is not tracked). */
    fun snapshot(session: TerminalSession?): PackageProgress? =
        session?.let { parsers[it]?.snapshot() }

    /** Drops every session, for a service teardown. */
    fun clear() {
        parsers.clear()
    }
}
