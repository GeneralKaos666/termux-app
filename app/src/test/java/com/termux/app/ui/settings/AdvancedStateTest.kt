package com.termux.app.ui.settings

import com.termux.app.domain.settings.LogLevels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvancedStateTest {

    @Test
    fun `initial values come from the preferences`() {
        val state = AdvancedState(
            FakeAdvancedPreferences(
                storedLogLevel = LogLevels.VERBOSE,
                keyLogging = true,
                pluginErrors = false,
                crashReports = false,
            ),
        )

        assertEquals(LogLevels.VERBOSE, state.logLevel)
        assertTrue(state.terminalViewKeyLoggingEnabled)
        assertFalse(state.pluginErrorNotificationsEnabled)
        assertFalse(state.crashReportNotificationsEnabled)
    }

    @Test
    fun `an unknown stored log level falls back to the default`() {
        val state = AdvancedState(FakeAdvancedPreferences(storedLogLevel = 99))

        assertEquals(LogLevels.DEFAULT, state.logLevel)
    }

    @Test
    fun `every setter persists immediately`() {
        val preferences = FakeAdvancedPreferences()
        val state = AdvancedState(preferences)

        state.chooseLogLevel(LogLevels.DEBUG)
        state.updateTerminalViewKeyLoggingEnabled(true)
        state.updatePluginErrorNotificationsEnabled(false)
        state.updateCrashReportNotificationsEnabled(false)

        assertEquals(LogLevels.DEBUG, preferences.storedLogLevel)
        assertTrue(preferences.keyLogging)
        assertFalse(preferences.pluginErrors)
        assertFalse(preferences.crashReports)
    }

    @Test
    fun `an unsupported log level is ignored`() {
        val preferences = FakeAdvancedPreferences(storedLogLevel = LogLevels.NORMAL)
        val state = AdvancedState(preferences)

        state.chooseLogLevel(42)

        assertEquals(LogLevels.NORMAL, state.logLevel)
        assertEquals(LogLevels.NORMAL, preferences.storedLogLevel)
    }
}
