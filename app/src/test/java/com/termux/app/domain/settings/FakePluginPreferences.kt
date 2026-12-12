package com.termux.app.domain.settings

/** In-memory plugin preferences for tests. */
class FakePluginPreferences(level: Int = LogLevels.DEFAULT) : PluginPreferences {

    var level: Int = level
        private set

    var written: Int? = null
        private set

    override fun getLogLevel(): Int = level

    override fun setLogLevel(level: Int) {
        this.level = level
        written = level
    }
}
