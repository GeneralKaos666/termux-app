package com.termux.app.domain.help

/** A local manual page identity: the page name and one of sections 1 through 8. */
data class ManPageKey(
    val name: String,
    val section: Int,
)

/** A scanned or searched manual page on disk. */
data class ManPageEntry(
    val key: ManPageKey,
    val path: String,
    val description: String? = null,
)

/** A fixed executable and argument vector to run without a shell. */
data class HelpCommand(
    val executable: String,
    val args: List<String>,
)
