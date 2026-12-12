package com.termux.app.data.settings

import android.content.Context
import com.termux.app.domain.settings.PluginKind
import com.termux.app.domain.settings.PluginPreferences
import com.termux.shared.termux.settings.preferences.TermuxAPIAppSharedPreferences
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
        override fun getLogLevel(): Int = preferences.getLogLevel(false)
        override fun setLogLevel(level: Int) = preferences.setLogLevel(context, level, false)
    }

    private class TaskerPreferences(
        private val context: Context,
        private val preferences: TermuxTaskerAppSharedPreferences,
    ) : PluginPreferences {
        override fun getLogLevel(): Int = preferences.getLogLevel(false)
        override fun setLogLevel(level: Int) = preferences.setLogLevel(context, level, false)
    }

    private class WidgetPreferences(
        private val context: Context,
        private val preferences: TermuxWidgetAppSharedPreferences,
    ) : PluginPreferences {
        override fun getLogLevel(): Int = preferences.getLogLevel(false)
        override fun setLogLevel(level: Int) = preferences.setLogLevel(context, level, false)
    }
}
