package com.termux.app.ui.settings

import com.termux.R
import com.termux.app.domain.settings.PluginKind
import com.termux.app.domain.settings.SettingsDestination
import com.termux.app.domain.settings.SettingsTarget

/**
 * One row of the Settings screen, with its strings unresolved.
 *
 * The Compose screen resolves [titleRes]/[summaryRes]; the activity layer maps
 * [SettingsTarget.Destination] to intents.
 */
data class SettingsCatalogRow(
    val key: String,
    val titleRes: Int,
    val summaryRes: Int,
    val target: SettingsTarget?,
)

/** A titled group of settings rows. */
data class SettingsSection(
    val headerRes: Int,
    val rows: List<SettingsCatalogRow>,
)

/**
 * The single settings list, in display order.
 *
 * Companion rows are emitted only for the plugins in [plugins], which the caller derives from the
 * installed companion apps.
 */
fun settingsCatalog(plugins: Set<PluginKind>): List<SettingsSection> = listOf(
    SettingsSection(
        R.string.settings_section_appearance,
        listOf(
            row(
                "display",
                R.string.termux_display_preferences_title,
                R.string.termux_display_preferences_summary,
                SettingsDestination.APPEARANCE,
            ),
        ),
    ),
    SettingsSection(
        R.string.settings_section_input,
        listOf(
            row(
                "keyboard",
                R.string.termux_keyboard_preferences_title,
                R.string.termux_keyboard_preferences_summary,
                SettingsDestination.KEYBOARD,
            ),
            row(
                "snippets",
                R.string.termux_display_snippets_title,
                R.string.termux_display_snippets_summary,
                SettingsDestination.SNIPPETS,
            ),
        ),
    ),
    SettingsSection(
        R.string.settings_section_system,
        listOf(
            row(
                "termux_float",
                R.string.termux_float_preferences_title,
                R.string.termux_float_preferences_summary,
                SettingsDestination.FLOAT,
            ),
            row(
                "advanced",
                R.string.termux_advanced_preferences_title,
                R.string.termux_advanced_preferences_summary,
                SettingsDestination.ADVANCED,
            ),
        ),
    ),
    SettingsSection(
        R.string.settings_section_data,
        listOf(
            row(
                "backup",
                R.string.termux_backup_preferences_title,
                R.string.termux_backup_preferences_summary,
                SettingsDestination.BACKUP,
            ),
        ),
    ),
    SettingsSection(
        R.string.settings_section_companions,
        pluginRows(plugins),
    ),
    SettingsSection(
        R.string.settings_section_about,
        listOf(
            SettingsCatalogRow(
                "help",
                R.string.settings_help_title,
                R.string.settings_help_summary,
                SettingsTarget.Destination(SettingsDestination.HELP),
            ),
            SettingsCatalogRow(
                "about",
                R.string.about_preference_title,
                R.string.settings_about_summary,
                SettingsTarget.Destination(SettingsDestination.ABOUT),
            ),
            SettingsCatalogRow(
                "donate",
                R.string.donate_preference_title,
                R.string.settings_donate_summary,
                SettingsTarget.Destination(SettingsDestination.DONATE),
            ),
        ),
    ),
)

private fun pluginRows(plugins: Set<PluginKind>): List<SettingsCatalogRow> = buildList {
    if (PluginKind.API in plugins) {
        add(
            pluginRow(
                PluginKind.API,
                "termux_api",
                R.string.termux_api_preferences_title,
                R.string.termux_api_preferences_summary,
            ),
        )
    }
    if (PluginKind.TASKER in plugins) {
        add(
            pluginRow(
                PluginKind.TASKER,
                "termux_tasker",
                R.string.termux_tasker_preferences_title,
                R.string.termux_tasker_preferences_summary,
            ),
        )
    }
    if (PluginKind.WIDGET in plugins) {
        add(
            pluginRow(
                PluginKind.WIDGET,
                "termux_widget",
                R.string.termux_widget_preferences_title,
                R.string.termux_widget_preferences_summary,
            ),
        )
    }
}

private fun pluginRow(
    plugin: PluginKind,
    key: String,
    titleRes: Int,
    summaryRes: Int,
): SettingsCatalogRow = SettingsCatalogRow(
    key,
    titleRes,
    summaryRes,
    SettingsTarget.Plugin(plugin),
)

private fun row(
    key: String,
    titleRes: Int,
    summaryRes: Int,
    destination: SettingsDestination,
): SettingsCatalogRow = SettingsCatalogRow(
    key,
    titleRes,
    summaryRes,
    SettingsTarget.Destination(destination),
)
