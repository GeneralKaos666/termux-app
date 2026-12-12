package com.termux.app.fragments.settings.termux_widget

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import androidx.annotation.Keep
import androidx.preference.ListPreference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceDataStore
import androidx.preference.PreferenceManager
import com.termux.R
import com.termux.app.ui.settings.ThemedPreferenceFragment
import com.termux.shared.termux.settings.preferences.TermuxWidgetAppSharedPreferences

@Keep
class DebuggingPreferencesFragment : ThemedPreferenceFragment() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val context = this.context ?: return

        val preferenceManager: PreferenceManager = preferenceManager
        preferenceManager.setPreferenceDataStore(DebuggingPreferencesDataStore.getInstance(context))

        setPreferencesFromResource(R.xml.termux_widget_debugging_preferences, rootKey)

        configureLoggingPreferences(context)
    }

    private fun configureLoggingPreferences(context: Context) {
        val loggingCategory = findPreference<PreferenceCategory>("logging") ?: return

        val logLevelListPreference = findPreference<ListPreference>("log_level")
        if (logLevelListPreference != null) {
            val preferences = TermuxWidgetAppSharedPreferences.build(context, true) ?: return

            com.termux.app.fragments.settings.LogLevelPreference
                .setLogLevelListPreferenceData(logLevelListPreference, context, preferences.getLogLevel(true))
            loggingCategory.addPreference(logLevelListPreference)
        }
    }
}

@SuppressLint("StaticFieldLeak")
class DebuggingPreferencesDataStore private constructor(context: Context) :
    com.termux.app.fragments.settings.LogLevelPreferenceDataStore(context) {

    private val mPreferences: TermuxWidgetAppSharedPreferences? =
        TermuxWidgetAppSharedPreferences.build(context, true)

    override fun readLogLevel(): Int =
        mPreferences?.getLogLevel(true) ?: com.termux.shared.logger.Logger.DEFAULT_LOG_LEVEL

    override fun writeLogLevel(level: Int) {
        mPreferences?.setLogLevel(context, level, true)
    }

    companion object {
        private var mInstance: DebuggingPreferencesDataStore? = null

        @JvmStatic
        @Synchronized
        fun getInstance(context: Context): DebuggingPreferencesDataStore {
            if (mInstance == null) {
                mInstance = DebuggingPreferencesDataStore(context.applicationContext)
            }
            return mInstance!!
        }
    }
}
