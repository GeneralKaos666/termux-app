package com.termux.app.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.app.domain.settings.PluginKind
import com.termux.app.domain.settings.SettingsEntry
import com.termux.app.domain.settings.filterSettings

/**
 * State for the single Settings screen.
 *
 * [searchEntries] is the resolved catalog plus the leaf controls, built by the activity because the
 * UI layer may not read the settings resources directly. [keyboardSummary] and [advancedSummary]
 * are live display-only summaries refreshed by the activity; search matching keeps using
 * [searchEntries].
 */
class SettingsState(
    val plugins: Set<PluginKind>,
    val showDonate: Boolean,
    private val searchEntries: List<SettingsEntry>,
    keyboardSummary: String? = null,
    advancedSummary: String? = null,
) {

    var keyboardSummary: String? by mutableStateOf(keyboardSummary)
        private set

    var advancedSummary: String? by mutableStateOf(advancedSummary)
        private set

    var floatSummary: String? by mutableStateOf(null)
        private set

    var floatAction: String? by mutableStateOf(null)
        private set

    /** Updates the displayed Keyboard, Advanced and Floating hub summaries. */
    internal fun updateSummaries(summaries: SettingsSummaries) {
        keyboardSummary = summaries.keyboard
        advancedSummary = summaries.advanced
        floatSummary = summaries.floatSummary
        floatAction = summaries.floatAction
    }

    /** The summary shown for a hub or search-result row, preferring a live override. */
    fun displaySummary(key: String, fallback: String): String = when (key) {
        "keyboard" -> keyboardSummary ?: fallback
        "advanced" -> advancedSummary ?: fallback
        "termux_float" -> floatSummary ?: fallback
        else -> fallback
    }

    /** The rows matching [query], with hidden rows removed. */
    fun matches(query: String): List<SettingsEntry> =
        filterSettings(searchEntries.filter(::isVisible), query)

    /** A row is rendered only when its feature is available. */
    fun isVisible(entry: SettingsEntry): Boolean = showDonate || entry.key != "donate"

    fun visibleRows(rows: List<SettingsCatalogRow>): List<SettingsCatalogRow> =
        rows.filter { showDonate || it.key != "donate" }
}
