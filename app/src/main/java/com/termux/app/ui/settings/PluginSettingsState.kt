package com.termux.app.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import com.termux.app.domain.settings.LogLevels
import com.termux.app.domain.settings.PluginKind
import com.termux.app.domain.settings.PluginPreferences

/**
 * State for one companion app's settings screen.
 *
 * A null [preferences] means the companion app is missing: the row still renders, but choosing a
 * level changes nothing and the stored value falls back to the default.
 */
class PluginSettingsState(
    val kind: PluginKind,
    private val preferences: PluginPreferences?,
) {

    /** False when the companion app is missing; the row must not open the picker. */
    val enabled: Boolean = preferences != null

    var logLevel: Int by mutableIntStateOf(
        preferences?.getLogLevel()?.takeIf { it in LogLevels.VALUES } ?: LogLevels.DEFAULT,
    )
        private set

    fun chooseLogLevel(value: Int) {
        if (value !in LogLevels.VALUES) return
        val available = preferences ?: return
        logLevel = value
        available.setLogLevel(value)
    }
}
