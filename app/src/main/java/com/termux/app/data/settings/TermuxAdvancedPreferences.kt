package com.termux.app.data.settings

import android.content.Context
import com.termux.app.domain.settings.AdvancedPreferences
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences

/** [AdvancedPreferences] backed by the app preferences; the keys match the retired XML screen. */
class TermuxAdvancedPreferences(
    context: Context,
    private val preferences: TermuxAppSharedPreferences,
) : AdvancedPreferences {

    private val appContext: Context = context.applicationContext

    override fun getLogLevel(): Int = preferences.getLogLevel()
    override fun setLogLevel(value: Int) = preferences.setLogLevel(appContext, value)
    override fun isTerminalViewKeyLoggingEnabled(): Boolean =
        preferences.isTerminalViewKeyLoggingEnabled()
    override fun setTerminalViewKeyLoggingEnabled(value: Boolean) =
        preferences.setTerminalViewKeyLoggingEnabled(value)
    override fun arePluginErrorNotificationsEnabled(): Boolean =
        preferences.arePluginErrorNotificationsEnabled(false)
    override fun setPluginErrorNotificationsEnabled(value: Boolean) =
        preferences.setPluginErrorNotificationsEnabled(value)
    override fun areCrashReportNotificationsEnabled(): Boolean =
        preferences.areCrashReportNotificationsEnabled(false)
    override fun setCrashReportNotificationsEnabled(value: Boolean) =
        preferences.setCrashReportNotificationsEnabled(value)
}
