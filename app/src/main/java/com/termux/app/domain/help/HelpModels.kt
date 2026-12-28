package com.termux.app.domain.help

/** Stable topic identifiers carried by Help intents and internal guide links. */
enum class HelpTopicId(val wire: String) {
    GETTING_STARTED("getting-started"),
    SESSIONS_AND_FLOAT("sessions-and-float"),
    KEYBOARD("keyboard"),
    TERMINAL_CONTROLS("terminal-controls"),
    APPEARANCE("appearance"),
    SNIPPETS_AND_COMMAND_PALETTE("snippets-and-command-palette"),
    BACKUP_RESTORE("backup-restore"),
    ADVANCED_NOTIFICATIONS("advanced-notifications"),
    COMPANION_APPS("companion-apps"),
    TROUBLESHOOTING_STARTUP("troubleshooting-startup"),
    TROUBLESHOOTING_INPUT_DISPLAY("troubleshooting-input-display"),
    TROUBLESHOOTING_BACKUP("troubleshooting-backup"),
    TROUBLESHOOTING_COMPANIONS_SERVICE("troubleshooting-companions-service"),
    TROUBLESHOOTING_MANPAGES("troubleshooting-manpages"),
    ;

    val isTroubleshooting: Boolean
        get() = name.startsWith("TROUBLESHOOTING_")

    companion object {
        fun fromWire(value: String?): HelpTopicId? =
            entries.firstOrNull { it.wire == value }
    }
}

/** A structured block inside an offline guide article. */
sealed interface HelpBlock {
    data class Heading(val text: String) : HelpBlock

    data class Paragraph(val text: String) : HelpBlock

    data class Bullets(val items: List<String>) : HelpBlock

    data class Code(val text: String) : HelpBlock

    data class Note(val text: String) : HelpBlock

    data class RelatedTopics(val topics: List<HelpTopicId>) : HelpBlock

    data class ExternalLink(val label: String, val url: String) : HelpBlock

    data class Action(
        val label: String,
        val summary: String = "",
        val action: HelpAction,
    ) : HelpBlock
}

/** One searchable, offline guide article. */
data class HelpTopic(
    val id: HelpTopicId,
    val title: String,
    val summary: String,
    val keywords: List<String>,
    val blocks: List<HelpBlock>,
)

/** Companion apps recognized by the Termux plugin surface. */
enum class HelpCompanion {
    API,
    X11,
    WIDGET,
    BOOT,
    STYLING,
    FLOAT,
    TASKER,
}

/** Local install status for one companion app, resolved outside the UI layer. */
data class HelpCompanionStatus(
    val companion: HelpCompanion,
    val installed: Boolean,
)

/** Presentation state shared by the companion guide UI and copied diagnostics. */
enum class HelpCompanionState {
    INSTALLED,
    NOT_INSTALLED,
    BUILT_IN,
    REPLACED,
}

fun HelpCompanionStatus.presentationState(): HelpCompanionState = when {
    installed -> HelpCompanionState.INSTALLED
    companion == HelpCompanion.FLOAT -> HelpCompanionState.BUILT_IN
    companion == HelpCompanion.STYLING -> HelpCompanionState.REPLACED
    else -> HelpCompanionState.NOT_INSTALLED
}
