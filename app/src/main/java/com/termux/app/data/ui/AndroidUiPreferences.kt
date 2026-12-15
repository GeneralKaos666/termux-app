package com.termux.app.data.ui

import android.content.Context
import androidx.core.content.edit

/**
 * [UiPreferences] backed by the app-private `termux_ui` preferences file.
 *
 * A null value removes the key, so a cleared string returns the caller's default rather than an
 * empty string.
 */
class AndroidUiPreferences(context: Context) : UiPreferences {

    private val preferences =
        context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE)

    override fun getBoolean(key: String, def: Boolean): Boolean = preferences.getBoolean(key, def)

    override fun setBoolean(key: String, value: Boolean) {
        preferences.edit { putBoolean(key, value) }
    }

    override fun getString(key: String, def: String?): String? = preferences.getString(key, def)

    override fun setString(key: String, value: String?) {
        preferences.edit {
            if (value == null) remove(key) else putString(key, value)
        }
    }

    override fun getInt(key: String, def: Int): Int = preferences.getInt(key, def)

    override fun setInt(key: String, value: Int) {
        preferences.edit { putInt(key, value) }
    }

    private companion object {
        const val PREFERENCES_FILE = "termux_ui"
    }
}
