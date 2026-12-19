package com.termux.app.domain.customization.indicator

/** Eligibility rules for session lifecycle events that depend on session history. */
object SessionIndicatorRules {
    /** A created event is meaningful only when another session already existed. */
    fun shouldEmitCreated(hadSessionsBefore: Boolean): Boolean = hadSessionsBefore

    /** Only a background session that was not explicitly closed reports a natural exit. */
    fun shouldEmitExited(isCurrent: Boolean, explicitlyClosed: Boolean): Boolean =
        !isCurrent && !explicitlyClosed
}
