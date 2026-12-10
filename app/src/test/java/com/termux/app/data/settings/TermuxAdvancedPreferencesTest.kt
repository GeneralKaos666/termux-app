package com.termux.app.data.settings

import com.termux.app.domain.settings.LogLevels
import com.termux.shared.logger.Logger
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

/** The Compose bridge still writes the persisted advanced keys the XML screen owned. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxAdvancedPreferencesTest {

    private val context get() = RuntimeEnvironment.getApplication()

    private fun preferences(): TermuxAdvancedPreferences =
        TermuxAdvancedPreferences(context, TermuxAppSharedPreferences.build(context, true)!!)

    @After
    fun reset() {
        preferences().apply {
            setLogLevel(Logger.DEFAULT_LOG_LEVEL)
            setTerminalViewKeyLoggingEnabled(false)
            setPluginErrorNotificationsEnabled(true)
            setCrashReportNotificationsEnabled(true)
        }
    }

    @Test
    fun `advanced values round-trip through the app preferences`() {
        preferences().apply {
            setLogLevel(LogLevels.DEBUG)
            setTerminalViewKeyLoggingEnabled(true)
            setPluginErrorNotificationsEnabled(false)
            setCrashReportNotificationsEnabled(false)
        }

        val reloaded = preferences()
        assertEquals(LogLevels.DEBUG, reloaded.getLogLevel())
        assertTrue(reloaded.isTerminalViewKeyLoggingEnabled())
        assertFalse(reloaded.arePluginErrorNotificationsEnabled())
        assertFalse(reloaded.areCrashReportNotificationsEnabled())
    }
}
