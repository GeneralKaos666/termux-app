package com.termux.app.domain.customization.indicator

/** Eligibility rules for session lifecycle events that depend on session history. */
object SessionIndicatorRules {
    /** A created event is meaningful only when another session already existed. */
    fun shouldEmitCreated(hadSessionsBefore: Boolean): Boolean = hadSessionsBefore

    /** Only a background session that was not explicitly closed reports a natural exit. */
    fun shouldEmitExited(isCurrent: Boolean, explicitlyClosed: Boolean): Boolean =
        !isCurrent && !explicitlyClosed

    /**
     * Whether an activity may post [event] to the overlay. Visibility gates (session, activity,
     * splash, first-run overlay) are checked before the legacy property and settings trigger gate.
     */
    fun shouldPostIndicator(
        event: IndicatorEvent,
        settings: IndicatorSettings,
        legacyDisabled: Boolean,
        hasSession: Boolean,
        activityVisible: Boolean,
        splashVisible: Boolean,
        firstRunOverlayVisible: Boolean,
    ): Boolean = hasSession &&
        activityVisible &&
        !splashVisible &&
        !firstRunOverlayVisible &&
        shouldShowIndicator(event, settings, legacyDisabled)
}
