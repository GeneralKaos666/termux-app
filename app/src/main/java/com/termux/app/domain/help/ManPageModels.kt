package com.termux.app.domain.help

/** A local manual page identity: the page name and one of sections 1 through 8. */
data class ManPageKey(
    val name: String,
    val section: Int,
)
