package com.termux.app.ui.settings

import com.termux.app.domain.settings.AdvancedPreferences
import com.termux.app.domain.settings.LogLevels

/** In-memory [AdvancedPreferences] shared by the state and screen tests. */
internal class FakeAdvancedPreferences(
    var storedLogLevel: Int = LogLevels.NORMAL,
    var keyLogging: Boolean = false,
    var pluginErrors: Boolean = true,
    var crashReports: Boolean = true,
) : AdvancedPreferences {
    override fun getLogLevel(): Int = storedLogLevel
    override fun setLogLevel(value: Int) { storedLogLevel = value }
    override fun isTerminalViewKeyLoggingEnabled(): Boolean = keyLogging
    override fun setTerminalViewKeyLoggingEnabled(value: Boolean) { keyLogging = value }
    override fun arePluginErrorNotificationsEnabled(): Boolean = pluginErrors
    override fun setPluginErrorNotificationsEnabled(value: Boolean) { pluginErrors = value }
    override fun areCrashReportNotificationsEnabled(): Boolean = crashReports
    override fun setCrashReportNotificationsEnabled(value: Boolean) { crashReports = value }
}
