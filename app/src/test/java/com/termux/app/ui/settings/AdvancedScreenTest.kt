package com.termux.app.ui.settings

import android.os.Looper
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.termux.app.domain.settings.LogLevels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import com.termux.shared.logger.Logger
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AdvancedScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun screen(
        preferences: FakeAdvancedPreferences = FakeAdvancedPreferences(),
        onBack: () -> Unit = {},
    ): AdvancedState {
        val state = AdvancedState(preferences)
        compose.setContent {
            AdvancedScreen(state = state, onBack = onBack)
        }
        return state
    }

    @Test
    fun `the default log level is labelled as default`() {
        screen()

        val defaultLabel = Logger.getLogLevelLabel(
            RuntimeEnvironment.getApplication(),
            LogLevels.DEFAULT,
            true,
        )
        compose.onNodeWithText(defaultLabel).assertExists()
    }

    @Test
    fun `the screen shows every advanced control`() {
        screen()

        listOf(
            AdvancedTags.LOG_LEVEL,
            AdvancedTags.KEY_LOGGING,
            AdvancedTags.PLUGIN_ERRORS,
            AdvancedTags.CRASH_REPORTS,
        ).forEach { compose.onNodeWithTag(it).assertExists() }
    }

    @Test
    fun `the back button invokes its callback`() {
        var wentBack = false
        screen(onBack = { wentBack = true })

        compose.onNodeWithTag(AdvancedTags.BACK).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(wentBack)
    }

    @Test
    fun `toggling terminal view key logging persists it`() {
        val preferences = FakeAdvancedPreferences()
        screen(preferences)

        compose.onNodeWithTag(AdvancedTags.KEY_LOGGING).assertIsOff()
        compose.onNodeWithTag(AdvancedTags.KEY_LOGGING).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(preferences.keyLogging)
        compose.onNodeWithTag(AdvancedTags.KEY_LOGGING).assertIsOn()
    }

    @Test
    fun `choosing a log level persists it`() {
        val preferences = FakeAdvancedPreferences()
        val state = screen(preferences)

        compose.onNodeWithTag(AdvancedTags.LOG_LEVEL).performClick()
        compose.onNodeWithTag(AdvancedTags.logLevelOption(LogLevels.DEBUG)).performClick()
        compose.onNodeWithText("OK").performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(LogLevels.DEBUG, preferences.storedLogLevel)
        assertEquals(LogLevels.DEBUG, state.logLevel)
    }

    @Test
    fun `toggling a notification switch persists it`() {
        val preferences = FakeAdvancedPreferences()
        screen(preferences)

        compose.onNodeWithTag(AdvancedTags.CRASH_REPORTS).performScrollTo().performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(preferences.crashReports)
        compose.onNodeWithTag(AdvancedTags.CRASH_REPORTS).assertIsOff()
    }

    @Test
    fun `backup row is gone from advanced`() {
        screen()

        compose.onNodeWithText("Backup & restore").assertDoesNotExist()
    }

    @Test
    fun `log level row shows a chevron affordance`() {
        screen()

        compose.onNodeWithTag("${AdvancedTags.LOG_LEVEL}_chevron", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `advanced screen shows clearer intro and toggle copy`() {
        screen()

        compose.onNodeWithText("Diagnostics, logging and notifications for the Termux app.").assertExists()
        compose.onNodeWithText("Log level").assertExists()
        compose.onNodeWithText("Terminal view key logging").assertExists()
        compose.onNodeWithText("Logging off. Keys are not written to logcat. (Default)").assertExists()
        compose.onNodeWithText("Plugin error notifications").assertExists()
        compose.onNodeWithText("Show flashes and notifications when a companion app reports an error. (Default)").assertExists()
        compose.onNodeWithText("Crash report notifications").assertExists()
        compose.onNodeWithText("Notify when Termux or a companion app crashes. (Default)").assertExists()
    }
}
