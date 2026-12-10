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

        preference.setValue(logLevel.toString())
        preference.setDefaultValue(Logger.DEFAULT_LOG_LEVEL)

        return preference
    }
}
