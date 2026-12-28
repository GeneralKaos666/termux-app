package com.termux.app.data.help

import com.termux.shared.termux.TermuxConstants
import java.io.File

/** Fixed locations and timeouts shared by the Help index and manpage session flows. */
object HelpDefaults {

    /** Termux prefix root used for fixed command builder paths. */
    val prefixDir: File = File(TermuxConstants.TERMUX_PREFIX_DIR_PATH)

    /** Fixed `mandoc` executable path. */
    val mandocPath: File = File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "mandoc")

    /** Fixed `apropos` executable path. */
    val aproposPath: File = File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "apropos")

    /** Private cache subdirectory for captured command output. */
    const val cacheSubdir: String = "help"

    /** Upper bound for the fixed `apropos .` description query. */
    const val aproposTimeoutMs: Long = 10_000L

    /** Upper bound for rendering one manual page with `mandoc`. */
    const val renderTimeoutMs: Long = 10_000L

    /** Upper bound for reconnecting the terminal service before showing a retry state. */
    const val connectTimeoutMs: Long = 6_000L

    /** The only online destination, opened from the explicit overflow action. */
    val wikiUrl: String = TermuxConstants.TERMUX_WIKI_URL
}
