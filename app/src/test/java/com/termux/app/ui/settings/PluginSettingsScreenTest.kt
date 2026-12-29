package com.termux.app.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.termux.app.ui.theme.TermuxShellTheme
import com.termux.R
import com.termux.app.domain.settings.FakePluginPreferences
import com.termux.app.domain.settings.LogLevels
import com.termux.app.domain.settings.PluginKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class PluginSettingsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun screen(
        kind: PluginKind = PluginKind.API,
        preferences: FakePluginPreferences? = FakePluginPreferences(),
    ): FakePluginPreferences? {
        compose.setContent {
            PluginSettingsScreen(
                state = PluginSettingsState(kind, preferences),
                onBack = {},
            )
        }
        return preferences
    }

    @Test
    fun `plugin screen shows the title, level row and back`() {
        screen()

        val title = RuntimeEnvironment.getApplication().getString(R.string.termux_api_preferences_title)

        compose.onNodeWithText(title).assertIsDisplayed()
        compose.onNodeWithTag(PluginSettingsTags.LOG_LEVEL).assertIsDisplayed()
        compose.onNodeWithTag(PluginSettingsTags.BACK).assertIsDisplayed()
    }

    @Test
    fun `ok commits the picked level`() {
        val preferences = screen()!!

        compose.onNodeWithTag(PluginSettingsTags.LOG_LEVEL).performClick()
        compose.onNodeWithTag(PluginSettingsTags.option(LogLevels.VALUES.last())).performClick()
        compose.onNodeWithText("OK").performClick()

        assertEquals(LogLevels.VALUES.last(), preferences.written)
    }

    @Test
    fun `missing companion app disables the level row`() {
        compose.setContent {
            PluginSettingsScreen(PluginSettingsState(PluginKind.API, null), onBack = {})
        }

        compose.onNodeWithTag(PluginSettingsTags.LOG_LEVEL).performClick()

        compose.onNodeWithTag(PluginSettingsTags.option(LogLevels.VALUES.last())).assertDoesNotExist()
    }

    @Test
    fun `cancel keeps the old level`() {
        val preferences = screen()!!

        compose.onNodeWithTag(PluginSettingsTags.LOG_LEVEL).performClick()
        compose.onNodeWithTag(PluginSettingsTags.option(LogLevels.VALUES.last())).performClick()
        compose.onNodeWithText("Cancel").performClick()

        assertNull(preferences.written)
    }

    @Test
    fun `log level row shows a chevron affordance`() {
        screen()

        compose.onNodeWithTag("${PluginSettingsTags.LOG_LEVEL}_chevron", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `available companion shows logging intro`() {
        screen()

        compose.onNodeWithText("Logging for Termux:API.").assertExists()
    }

    @Test
    fun `missing companion shows notice and blocks the picker`() {
        compose.setContent {
            PluginSettingsScreen(PluginSettingsState(PluginKind.API, null), onBack = {})
        }

        compose.onNodeWithText(
            "Termux:API is not installed. Install the companion app to change its log level.",
        ).assertExists()
        compose.onNodeWithText("Companion app not installed").assertExists()
        compose.onNodeWithTag(PluginSettingsTags.LOG_LEVEL).performClick()
        compose.onNodeWithTag(PluginSettingsTags.option(LogLevels.VALUES.last())).assertDoesNotExist()
    }

    @Test
    fun `help action opens the companion apps topic`() {
        var help = false
        compose.setContent {
            TermuxShellTheme {
                PluginSettingsScreen(
                    state = PluginSettingsState(PluginKind.API, FakePluginPreferences()),
                    onBack = {},
                    onHelp = { help = true },
                )
            }
        }

        compose.onNodeWithContentDescription("Help").performClick()
        assertEquals(true, help)
    }
}
