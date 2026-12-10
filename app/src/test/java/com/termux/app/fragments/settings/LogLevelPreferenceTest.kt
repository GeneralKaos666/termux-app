package com.termux.app.fragments.settings

import androidx.preference.ListPreference
import com.termux.shared.logger.Logger
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

/**
 * The four plugin debug screens stay XML and share this helper. It used to live on the retired
 * Termux debug fragment, so pin the values it writes into their `ListPreference`.
 */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class LogLevelPreferenceTest {

    @Test
    fun `fills all log levels and selects the stored one`() {
        val context = RuntimeEnvironment.getApplication()
        val result = LogLevelPreference.setLogLevelListPreferenceData(
            ListPreference(context),
            context,
            Logger.LOG_LEVEL_DEBUG,
        )

        assertEquals(listOf("0", "1", "2", "3"), result.entryValues.map { it.toString() })
        assertEquals(listOf("Off", "Normal (default)", "Debug", "Verbose"), result.entries.map { it.toString() })
        assertEquals(Logger.LOG_LEVEL_DEBUG.toString(), result.value)
    }
}
