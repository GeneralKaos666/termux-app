package com.termux.app.fragments.settings

import android.content.Context
import androidx.preference.PreferenceDataStore

/**
 * Shared [PreferenceDataStore] for the plugin debug screens: only `log_level` is backed by the
 * shared preferences; every other key falls back to the caller's default.
 *
 * The plugin apps keep their own preference classes, so the read/write pair stays abstract.
 */
abstract class LogLevelPreferenceDataStore(protected val context: Context) : PreferenceDataStore() {

    protected abstract fun readLogLevel(): Int

    protected abstract fun writeLogLevel(level: Int)

    override fun getString(key: String?, defValue: String?): String? =
        if (key == KEY_LOG_LEVEL) readLogLevel().toString() else defValue

    override fun putString(key: String?, value: String?) {
        if (key == KEY_LOG_LEVEL) value?.toIntOrNull()?.let(::writeLogLevel)
    }

    companion object {
        const val KEY_LOG_LEVEL = "log_level"
    }
}
