package com.termux.app.data.help

import com.termux.shared.termux.TermuxConstants
import java.io.File

/** Fixed locations and timeouts shared by the Help index and manpage session flows. */
object HelpDefaults {

    /** Termux prefix root used for fixed command builder paths. */
    val prefixDir: File = File(TermuxConstants.TERMUX_PREFIX_DIR_PATH)

    /** Root scanned for installed manual pages: `$PREFIX/share/man/man1` through `man8`. */
    val manDir: File = File(TermuxConstants.TERMUX_SHARE_PREFIX_DIR_PATH, "man")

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

    /** The only online destination, opened from the explicit overflow action. */
    val wikiUrl: String = TermuxConstants.TERMUX_WIKI_URL
}
