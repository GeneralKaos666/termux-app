package com.termux.app.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import com.termux.app.domain.settings.AdvancedPreferences
import com.termux.app.domain.settings.LogLevels

/**
 * State for the Compose advanced settings screen. Every setter writes through immediately, because
 * the screen it replaces had no Apply button.
 */
class AdvancedState(private val preferences: AdvancedPreferences) {

    // A stale/out-of-range stored value is shown as the default; the next explicit pick corrects
    // storage, so opening the screen does not silently rewrite a preference.
    var logLevel: Int by mutableIntStateOf(
        preferences.getLogLevel().takeIf { it in LogLevels.VALUES } ?: LogLevels.DEFAULT,
    )
        private set

    var terminalViewKeyLoggingEnabled: Boolean by mutableStateOf(
        preferences.isTerminalViewKeyLoggingEnabled(),
    )
        private set

    var pluginErrorNotificationsEnabled: Boolean by mutableStateOf(
        preferences.arePluginErrorNotificationsEnabled(),
    )
        private set

    var crashReportNotificationsEnabled: Boolean by mutableStateOf(
        preferences.areCrashReportNotificationsEnabled(),
    )
        private set

    fun chooseLogLevel(value: Int) {
        if (value !in LogLevels.VALUES) return
        logLevel = value
        preferences.setLogLevel(value)
    }

    fun updateTerminalViewKeyLoggingEnabled(enabled: Boolean) {
        terminalViewKeyLoggingEnabled = enabled
        preferences.setTerminalViewKeyLoggingEnabled(enabled)
    }

    fun updatePluginErrorNotificationsEnabled(enabled: Boolean) {
        pluginErrorNotificationsEnabled = enabled
        preferences.setPluginErrorNotificationsEnabled(enabled)
    }

    fun updateCrashReportNotificationsEnabled(enabled: Boolean) {
        crashReportNotificationsEnabled = enabled
        preferences.setCrashReportNotificationsEnabled(enabled)
    }
}
