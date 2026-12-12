package com.termux.app.ui.settings

import com.termux.app.domain.settings.PluginKind
import com.termux.app.domain.settings.SettingsCatalogRow
import com.termux.app.domain.settings.SettingsEntry
import com.termux.app.domain.settings.filterSettings

/**
 * State for the single Settings screen.
 *
 * [searchEntries] is the resolved catalog plus the leaf controls, built by the activity because the
 * UI layer may not read the settings resources directly.
 */
class SettingsState(
    val plugins: Set<PluginKind>,
    val showDonate: Boolean,
    private val searchEntries: List<SettingsEntry>,
) {

    /** The rows matching [query], with hidden rows removed. */
    fun matches(query: String): List<SettingsEntry> =
        filterSettings(searchEntries.filter(::isVisible), query)

    /** A row is rendered only when its feature is available. */
    fun isVisible(entry: SettingsEntry): Boolean = showDonate || entry.key != "donate"

    fun visibleRows(rows: List<SettingsCatalogRow>): List<SettingsCatalogRow> =
        rows.filter { showDonate || it.key != "donate" }
}
