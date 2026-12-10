package com.termux.app.settings

import com.termux.app.domain.settings.LogLevels
import com.termux.shared.logger.Logger
import com.termux.shared.termux.settings.preferences.TermuxPreferenceConstants.TERMUX_APP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Advanced screen moved from XML to Compose; its stored values must not have moved with it.
 * These are the same frozen keys the retired `termux_debugging_preferences.xml` declared.
 */
class AdvancedPreferenceKeysTest {

    @Test
    fun `the advanced keys keep their names`() {
        assertEquals("log_level", TERMUX_APP.KEY_LOG_LEVEL)
        assertEquals(
            "terminal_view_key_logging_enabled",
            TERMUX_APP.KEY_TERMINAL_VIEW_KEY_LOGGING_ENABLED,
        )
        assertEquals(
            "plugin_error_notifications_enabled",
            TERMUX_APP.KEY_PLUGIN_ERROR_NOTIFICATIONS_ENABLED,
        )
        assertEquals(
            "crash_report_notifications_enabled",
            TERMUX_APP.KEY_CRASH_REPORT_NOTIFICATIONS_ENABLED,
        )
    }

    @Test
    fun `log level values match the logger`() {
        assertEquals(
            listOf(
                Logger.LOG_LEVEL_OFF,
                Logger.LOG_LEVEL_NORMAL,
                Logger.LOG_LEVEL_DEBUG,
                Logger.LOG_LEVEL_VERBOSE,
            ),
            LogLevels.VALUES,
        )
        assertEquals(Logger.DEFAULT_LOG_LEVEL, LogLevels.DEFAULT)
    }

    @Test
    fun `the notification defaults stay on`() {
        assertTrue(TERMUX_APP.DEFAULT_VALUE_PLUGIN_ERROR_NOTIFICATIONS_ENABLED)
        assertTrue(TERMUX_APP.DEFAULT_VALUE_CRASH_REPORT_NOTIFICATIONS_ENABLED)
    }
}
