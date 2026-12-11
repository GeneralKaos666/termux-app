package com.termux.app.fragments.settings

import android.content.Context
import androidx.preference.ListPreference
import com.termux.shared.logger.Logger

/**
 * Fills a plugin screen's `ListPreference` with the shared log levels. The plugin fragments stay XML
 * and run in the companion apps; this helper used to live on the retired Termux debug fragment.
 */
object LogLevelPreference {

    @JvmStatic
    fun setLogLevelListPreferenceData(
        logLevelListPreference: ListPreference?,
        context: Context,
        logLevel: Int,
    ): ListPreference {
        val preference = logLevelListPreference ?: ListPreference(context)

        val logLevels: Array<CharSequence> = Logger.getLogLevelsArray()
        val logLevelLabels: Array<CharSequence> = Logger.getLogLevelLabelsArray(context, logLevels, true)

        preference.setEntryValues(logLevels)
        preference.setEntries(logLevelLabels)

        val level = if (Logger.isLogLevelValid(logLevel)) logLevel else Logger.DEFAULT_LOG_LEVEL
        preference.setValue(level.toString())
        // ListPreference casts its default to String when applying the initial value.
        preference.setDefaultValue(Logger.DEFAULT_LOG_LEVEL.toString())

        return preference
    }
}
