package com.termux.app.domain.customization.statusindicator

/** Eligibility rules for session lifecycle events that depend on session history. */
object StatusIndicatorRules {
    /** A created event is meaningful only when another session already existed. */
    fun shouldEmitCreated(hadSessionsBefore: Boolean): Boolean = hadSessionsBefore

    /** Only a background session that was not explicitly closed reports a natural exit. */
    fun shouldEmitExited(isCurrent: Boolean, explicitlyClosed: Boolean): Boolean =
        !isCurrent && !explicitlyClosed

    /**
     * Whether an activity may post [event] to the overlay. Visibility gates (session, activity,
     * splash, first-run overlay) are checked before the legacy property and settings trigger gate.
     */
    fun shouldPostStatusIndicator(
        event: StatusIndicatorEvent,
        settings: StatusIndicatorSettings,
        legacyDisabled: Boolean,
        hasSession: Boolean,
        activityVisible: Boolean,
        splashVisible: Boolean,
        firstRunOverlayVisible: Boolean,
    ): Boolean = hasSession &&
        activityVisible &&
        !splashVisible &&
        !firstRunOverlayVisible &&
        shouldShowStatusIndicator(event, settings, legacyDisabled)
}
