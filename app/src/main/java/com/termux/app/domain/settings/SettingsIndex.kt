package com.termux.app.domain.settings

/** A Termux companion app whose settings live behind a plugin row. */
enum class PluginKind { API, TASKER, WIDGET }

/** An app screen a settings row opens. The activity is resolved by the composition root. */
enum class SettingsDestination {
    APPEARANCE,
    SNIPPETS,
    KEYBOARD,
    ADVANCED,
    BACKUP,
    FLOAT,
    STUDIO_SESSION_BAR,
    STUDIO_EXTRA_KEYS,
    HELP,
    ABOUT,
    DONATE,
}

/** Where a settings row leads when it is opened. */
sealed interface SettingsTarget {
    /** An activity that owns the setting, such as the Display screen. */
    data class Activity(val type: Class<*>) : SettingsTarget

    /** One of the app's own screens, resolved to an activity by the composition root. */
    data class Destination(val kind: SettingsDestination) : SettingsTarget

    /** A companion app's settings screen. */
    data class Plugin(val kind: PluginKind) : SettingsTarget
}

/**
 * One searchable settings row.
 *
 * @property key the preference key, which identifies the row.
 * @property title the row's title, as shown in the settings list.
 * @property summary the row's summary, or an empty string when it has none.
 * @property target what opening the row does, or `null` for a row that is not clickable.
 */
data class SettingsEntry(
    val key: String,
    val title: String,
    val summary: String,
    val target: SettingsTarget? = null,
    /** Extra search aliases that are matched but never shown in the UI. */
    val keywords: List<String> = emptyList(),
)

/**
 * The entries matching [query], in the input order.
 *
 * Matching is case-insensitive and looks at the title and the summary: the title is what the user
 * remembers, the summary is what names the setting when the title is vague. A blank query returns
 * every entry, which is what the search screen shows before the user types.
 */
fun filterSettings(entries: List<SettingsEntry>, query: String): List<SettingsEntry> {
    val needle = query.trim()
    if (needle.isEmpty()) return entries
    return entries.filter { entry ->
        entry.title.contains(needle, ignoreCase = true) ||
            entry.summary.contains(needle, ignoreCase = true) ||
            entry.keywords.any { it.contains(needle, ignoreCase = true) }
    }.distinctBy { it.title to it.target }
}
