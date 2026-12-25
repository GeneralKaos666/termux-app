package com.termux.app.data.settings

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import com.termux.shared.termux.settings.preferences.TermuxPreferenceConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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

    @Suppress("DEPRECATION")
    @Test
    fun `fresh preferences open the multi-process store before the private store`() {
        val openedModes = mutableListOf<Int>()
        val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getApplicationContext(): Context = this

            override fun createPackageContext(packageName: String, flags: Int): Context =
                object : ContextWrapper(RuntimeEnvironment.getApplication()) {
                    override fun getApplicationContext(): Context = this

                    override fun getPackageName(): String = packageName

                    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
                        openedModes += mode
                        return RecordingSharedPreferences()
                    }
                }
        }

        TermuxAppSharedPreferences.build(context)

        assertEquals(
            "the multi-process open must come first so a fresh preference file is not loaded twice",
            listOf(Context.MODE_PRIVATE or Context.MODE_MULTI_PROCESS, Context.MODE_PRIVATE),
            openedModes,
        )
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
