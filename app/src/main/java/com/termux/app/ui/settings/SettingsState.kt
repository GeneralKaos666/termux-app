package com.termux.app.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

    var query: String by mutableStateOf("")

    /** The rows matching the current query, with hidden rows removed. */
    fun matches(): List<SettingsEntry> =
        filterSettings(searchEntries.filter(::isVisible), query)

    /** A row is rendered only when its feature is available. */
    fun isVisible(entry: SettingsEntry): Boolean = showDonate || entry.key != "donate"

    fun visibleRows(rows: List<SettingsCatalogRow>): List<SettingsCatalogRow> =
        rows.filter { showDonate || it.key != "donate" }
}
