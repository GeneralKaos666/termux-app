package com.termux.app.fragments.settings

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import androidx.annotation.Keep
import androidx.preference.PreferenceDataStore
import androidx.preference.PreferenceManager
import com.termux.R
import com.termux.app.ui.settings.ThemedPreferenceFragment
import com.termux.shared.termux.settings.preferences.TermuxTaskerAppSharedPreferences

@Keep
class TermuxTaskerPreferencesFragment : ThemedPreferenceFragment() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val context = this.context ?: return

        val preferenceManager: PreferenceManager = preferenceManager

        setPreferencesFromResource(R.xml.termux_tasker_preferences, rootKey)
    }

}
