package com.termux.app.data.settings

import android.content.Context
import com.termux.app.domain.settings.PluginKind
import com.termux.app.domain.settings.PluginPreferences
import com.termux.shared.logger.Logger
import com.termux.shared.settings.preferences.AppSharedPreferences
import com.termux.shared.settings.preferences.SharedPreferenceUtils
import com.termux.shared.termux.settings.preferences.TermuxAPIAppSharedPreferences
import com.termux.shared.termux.settings.preferences.TermuxPreferenceConstants
import com.termux.shared.termux.settings.preferences.TermuxTaskerAppSharedPreferences
import com.termux.shared.termux.settings.preferences.TermuxWidgetAppSharedPreferences

/**
 * Maps [PluginKind] to the companion app preference wrappers.
 *
 * A kind is available only when its companion app is installed; the wrappers return null when the
 * app's package is missing, so the Settings screen hides the row and an open plugin screen renders
 * a disabled control instead of crashing.
 */
class AndroidPluginPreferences(context: Context) {

    private val appContext = context.applicationContext

    private val api = TermuxAPIAppSharedPreferences.build(appContext, false)
    private val tasker = TermuxTaskerAppSharedPreferences.build(appContext, false)
    private val widget = TermuxWidgetAppSharedPreferences.build(appContext, false)

    fun available(): Set<PluginKind> = buildSet {
        if (api != null) add(PluginKind.API)
        if (tasker != null) add(PluginKind.TASKER)
        if (widget != null) add(PluginKind.WIDGET)
    }

    fun preferences(kind: PluginKind): PluginPreferences? = when (kind) {
        PluginKind.API -> api?.let { ApiPreferences(appContext, it) }
        PluginKind.TASKER -> tasker?.let { TaskerPreferences(appContext, it) }
        PluginKind.WIDGET -> widget?.let { WidgetPreferences(appContext, it) }
    }

    private class ApiPreferences(
        private val context: Context,
        private val preferences: TermuxAPIAppSharedPreferences,
    ) : PluginPreferences {
        override fun getLogLevel(): Int = preferences.getLogLevel(true)
        override fun setLogLevel(level: Int) = persistPluginLogLevel(
            preferences,
            TermuxPreferenceConstants.TERMUX_API_APP.KEY_LOG_LEVEL,
            level,
        )
    }

    private class TaskerPreferences(
        private val context: Context,
        private val preferences: TermuxTaskerAppSharedPreferences,
    ) : PluginPreferences {
        override fun getLogLevel(): Int = preferences.getLogLevel(true)
        override fun setLogLevel(level: Int) = persistPluginLogLevel(
            preferences,
            TermuxPreferenceConstants.TERMUX_TASKER_APP.KEY_LOG_LEVEL,
            level,
        )
    }

    private class WidgetPreferences(
        private val context: Context,
        private val preferences: TermuxWidgetAppSharedPreferences,
    ) : PluginPreferences {
        override fun getLogLevel(): Int = preferences.getLogLevel(true)
        override fun setLogLevel(level: Int) = persistPluginLogLevel(
            preferences,
            TermuxPreferenceConstants.TERMUX_WIDGET_APP.KEY_LOG_LEVEL,
            level,
        )
    }

    private companion object {
        /**
         * Writes the companion's preference without going through the wrapper's `setLogLevel`,
         * whose `Logger.setLogLevel` mutates this host process's static log level and shows a
         * main-app toast. The companion process reads the committed file on its own.
         */
        fun persistPluginLogLevel(preferences: AppSharedPreferences, key: String, level: Int) {
            val normalized = if (Logger.isLogLevelValid(level)) level else Logger.DEFAULT_LOG_LEVEL
            SharedPreferenceUtils.setInt(preferences.sharedPreferences, key, normalized, true)
        }
    }
}
