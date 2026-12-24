package com.termux.app.domain.customization.component

/** Which side of the trail the session-bar control sits on. */
enum class SessionBarSlot {
    LEADING,
    TRAILING,
}

/** Bundled icon catalogue for session-bar controls. */
enum class SessionBarIcon {
    COLLAPSE,
    PLUS,
    TERMINAL,
    PROMPT,
    PLAY,
    STOP,
    FOLDER,
    KEYBOARD,
    SETTINGS,
    SNIPPET,
    MORE,
    COPY,
    PASTE,
    SEARCH,
    REFRESH,
    HOME,
    STAR,
    BELL,
    LINK,
    LOCK,
    DOWNLOAD,
    UPLOAD,
    ARROW_BACK,
}

/** Action a session-bar control performs against the active session. */
sealed interface SessionBarAction {
    data object Collapse : SessionBarAction
    data object NewSession : SessionBarAction
    data object NewFloat : SessionBarAction
    data object OpenPalette : SessionBarAction
    data class SendText(val text: String, val submit: Boolean) : SessionBarAction
    data class RunCommand(val command: String) : SessionBarAction
    data class InsertSnippet(val snippetId: String, val submit: Boolean) : SessionBarAction
}

/** One configurable session-bar control. */
data class SessionBarControl(
    val id: String,
    val action: SessionBarAction,
    val slot: SessionBarSlot,
    val enabled: Boolean = true,
    val label: String? = null,
    val icon: SessionBarIcon? = null,
    val style: PartStyle? = null,
)

/** Style overrides for the session-bar parts. */
data class SessionBarStyle(
    val bar: PartStyle = PartStyle(),
    val tabActive: PartStyle = PartStyle(),
    val tabInactive: PartStyle = PartStyle(),
    val indicator: PartStyle = PartStyle(),
    val collapse: PartStyle = PartStyle(),
    val newSession: PartStyle = PartStyle(),
    val actionButton: PartStyle = PartStyle(),
)

/** Bundled glyph choices for the session-tab status icon. */
enum class SessionStatusGlyph {
    DOT,
    RING,
    RING_DOT,
    SQUARE,
    DIAMOND,
    TERMINAL,
    PROMPT,
    PLAY,
    PAUSE,
    BELL,
    SPARKLE,
    CHECK,
    CROSS,
}

/** User overrides for one status icon; null follows the semantic default. */
data class SessionStatusAppearance(
    val glyph: SessionStatusGlyph? = null,
    val color: Int? = null,
)

/** Per-state status-icon overrides for the session tabs. */
data class SessionStatusCustomization(
    val idle: SessionStatusAppearance = SessionStatusAppearance(),
    val busy: SessionStatusAppearance = SessionStatusAppearance(),
    val unseen: SessionStatusAppearance = SessionStatusAppearance(),
    val exited: SessionStatusAppearance = SessionStatusAppearance(),
    val error: SessionStatusAppearance = SessionStatusAppearance(),
)

/** Stable ids of the seeded built-in controls, shared by the composer and tag mapping. */
object SessionBarBuiltInIds {
    const val COLLAPSE = "builtin.collapse"
    const val NEW_SESSION = "builtin.new-session"
    const val NEW_FLOAT = "builtin.float"
    const val OPEN_PALETTE = "builtin.palette"
}

/** Session-bar style, contents and per-state tab status icons; null controls mean the legacy seed. */
data class SessionBarCustomization(
    val style: SessionBarStyle = SessionBarStyle(),
    val controls: List<SessionBarControl>? = null,
    val status: SessionStatusCustomization = SessionStatusCustomization(),
)

/** Built-in control layout used before a saved layout exists. */
fun defaultSessionBarControls(): List<SessionBarControl> = listOf(
    SessionBarControl(SessionBarBuiltInIds.COLLAPSE, SessionBarAction.Collapse, SessionBarSlot.LEADING),
    SessionBarControl(SessionBarBuiltInIds.NEW_SESSION, SessionBarAction.NewSession, SessionBarSlot.TRAILING),
    SessionBarControl(SessionBarBuiltInIds.NEW_FLOAT, SessionBarAction.NewFloat, SessionBarSlot.TRAILING),
    SessionBarControl(SessionBarBuiltInIds.OPEN_PALETTE, SessionBarAction.OpenPalette, SessionBarSlot.TRAILING),
)
