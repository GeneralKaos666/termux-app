package com.termux.app.ui.settings

import com.termux.app.domain.settings.FakePluginPreferences
import com.termux.app.domain.settings.LogLevels
import com.termux.app.domain.settings.PluginKind
import org.junit.Assert.assertEquals
import org.junit.Test

/** The plugin screen state, including the "companion app missing" path. */
class PluginSettingsStateTest {

    @Test
    fun `a null preferences object reports the default level and ignores writes`() {
        val state = PluginSettingsState(PluginKind.API, null)

        assertEquals(LogLevels.DEFAULT, state.logLevel)

        state.chooseLogLevel(LogLevels.VALUES.last())

        assertEquals(LogLevels.DEFAULT, state.logLevel)
    }

    @Test
    fun `choosing a level writes through`() {
        val preferences = FakePluginPreferences(level = LogLevels.DEFAULT)
        val state = PluginSettingsState(PluginKind.API, preferences)

        state.chooseLogLevel(LogLevels.VALUES.last())

        assertEquals(LogLevels.VALUES.last(), state.logLevel)
        assertEquals(LogLevels.VALUES.last(), preferences.written)
    }
}
