package com.termux.app.domain.help

/** A typed action attached to a Help guide block and dispatched by the Activity. */
sealed interface HelpAction {
    data object CopyDiagnostics : HelpAction

    data class OpenSettings(val target: HelpSettingsTarget) : HelpAction
}

/** Existing app settings screens and tabs that Help actions can open. */
enum class HelpSettingsTarget {
    SETTINGS,
    KEYBOARD,
    ADVANCED,
    BACKUP_RESTORE,
    SNIPPETS,
    APPEARANCE,
    APPEARANCE_TERMINAL,
    APPEARANCE_INTERFACE,
    APPEARANCE_LAYOUT,
    APPEARANCE_STATUS_INDICATOR,
    APPEARANCE_BAR_KEYS,
    APPEARANCE_SESSION_BAR,
    APPEARANCE_EXTRA_KEYS,
}
