package com.termux.app.domain.settings

/** Read/write access to one companion app's logging preference. */
interface PluginPreferences {
    fun getLogLevel(): Int
    fun setLogLevel(level: Int)
}
