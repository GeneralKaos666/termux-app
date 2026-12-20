package com.termux.app.data.settings

import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import com.termux.shared.termux.settings.preferences.TermuxPreferenceConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxAppSharedPreferencesMultiProcessTest {

    private fun stores(): Pair<RecordingPackageContext, Pair<RecordingSharedPreferences, RecordingSharedPreferences>> {
        val privateStore = RecordingSharedPreferences()
        val multiProcessStore = RecordingSharedPreferences()
        val context = RecordingPackageContext(
            mapOf(TermuxConstants.TERMUX_PACKAGE_NAME to (privateStore to multiProcessStore)),
        )
        return context to (privateStore to multiProcessStore)
    }

    @Test
    fun `plugin error notification toggle commits to the multi-process file`() {
        val (context, stores) = stores()
        val preferences = TermuxAppSharedPreferences.build(context)!!
        val key = TermuxPreferenceConstants.TERMUX_APP.KEY_PLUGIN_ERROR_NOTIFICATIONS_ENABLED

        preferences.setPluginErrorNotificationsEnabled(false)

        assertEquals(false, stores.first.values[key])
        assertTrue("plugin notification setting must be committed", stores.first.commits > 0)
        assertEquals("plugin notification setting must not use apply()", 0, stores.first.applies)
    }

    @Test
    fun `crash report notification toggle commits to the multi-process file`() {
        val (context, stores) = stores()
        val preferences = TermuxAppSharedPreferences.build(context)!!
        val key = TermuxPreferenceConstants.TERMUX_APP.KEY_CRASH_REPORT_NOTIFICATIONS_ENABLED

        preferences.setCrashReportNotificationsEnabled(false)

        assertEquals(false, stores.first.values[key])
        assertTrue("crash notification setting must be committed", stores.first.commits > 0)
        assertEquals("crash notification setting must not use apply()", 0, stores.first.applies)
    }
}
