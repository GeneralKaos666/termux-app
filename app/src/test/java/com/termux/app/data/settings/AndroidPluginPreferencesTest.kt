package com.termux.app.data.settings

import com.termux.app.domain.settings.LogLevels
import com.termux.app.domain.settings.PluginKind
import com.termux.shared.logger.Logger
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.settings.preferences.TermuxPreferenceConstants
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AndroidPluginPreferencesTest {

    private val packages = listOf(
        Triple(PluginKind.API, TermuxConstants.TERMUX_API_PACKAGE_NAME, TermuxPreferenceConstants.TERMUX_API_APP.KEY_LOG_LEVEL),
        Triple(PluginKind.TASKER, TermuxConstants.TERMUX_TASKER_PACKAGE_NAME, TermuxPreferenceConstants.TERMUX_TASKER_APP.KEY_LOG_LEVEL),
        Triple(PluginKind.WIDGET, TermuxConstants.TERMUX_WIDGET_PACKAGE_NAME, TermuxPreferenceConstants.TERMUX_WIDGET_APP.KEY_LOG_LEVEL),
    )

    private fun contextWith(factory: (String) -> Pair<RecordingSharedPreferences, RecordingSharedPreferences>) =
        RecordingPackageContext(packages.associate { (_, packageName, _) -> packageName to factory(packageName) })

    @After
    fun resetLogger() {
        Logger.setLogLevel(null, Logger.DEFAULT_LOG_LEVEL)
    }

    @Test
    fun `plugin log levels are read from the multi-process store`() {
        val context = contextWith { packageName ->
            val key = packages.first { it.second == packageName }.third
            RecordingSharedPreferences(mapOf(key to LogLevels.NORMAL)) to
                RecordingSharedPreferences(mapOf(key to LogLevels.VERBOSE))
        }
        val plugins = AndroidPluginPreferences(context)

        for ((kind, packageName, _) in packages) {
            assertEquals(
                "$kind should read the multi-process value",
                LogLevels.VERBOSE,
                plugins.preferences(kind)!!.getLogLevel(),
            )
        }
    }

    @Test
    fun `changing a plugin log level does not change the main app logger`() {
        Logger.setLogLevel(null, LogLevels.NORMAL)
        val stores = packages.associate { (_, packageName, _) ->
            packageName to (RecordingSharedPreferences() to RecordingSharedPreferences())
        }
        val plugins = AndroidPluginPreferences(RecordingPackageContext(stores))

        plugins.preferences(PluginKind.API)!!.setLogLevel(LogLevels.DEBUG)

        assertEquals(
            "the plugin preference must not mutate the host process logger",
            LogLevels.NORMAL,
            Logger.getLogLevel(),
        )
    }

    @Test
    fun `plugin log level writes commit to the preference file`() {
        val stores = packages.associate { (_, packageName, _) ->
            packageName to (RecordingSharedPreferences() to RecordingSharedPreferences())
        }
        val plugins = AndroidPluginPreferences(RecordingPackageContext(stores))

        for ((kind, packageName, key) in packages) {
            plugins.preferences(kind)!!.setLogLevel(LogLevels.DEBUG)
            val privateStore = stores.getValue(packageName).first
            assertEquals("$kind should write the selected value", LogLevels.DEBUG, privateStore.values[key])
            assertTrue("$kind should commit the write for the plugin process", privateStore.commits > 0)
            assertEquals("$kind should not defer the write with apply()", 0, privateStore.applies)
        }
    }
}
