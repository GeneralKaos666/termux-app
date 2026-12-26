package com.termux.app.ui.settings

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertFalse
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.domain.settings.LogLevels
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class SettingsComponentsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a link row without a summary still clicks`() {
        var clicked = false
        compose.setContent {
            TermuxShellTheme {
                SettingsGroup {
                    SettingsLinkRow(title = "Keyboard", onClick = { clicked = true }, testTag = "row")
                }
            }
        }

        compose.onNodeWithTag("row").assertHasClickAction().performClick()
        assertTrue(clicked)

        compose.onNodeWithTag("row").assertHeightIsAtLeast(56.dp)
        compose.onNodeWithTag("row_chevron", useUnmergedTree = true).assertExists()
        val row = compose.onNodeWithTag("row").getUnclippedBoundsInRoot()
        val chevron = compose.onNodeWithTag("row_chevron", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(
            (row.top.value + row.bottom.value) / 2f,
            (chevron.top.value + chevron.bottom.value) / 2f,
            0.5f,
        )
    }

    @Test
    fun `a switch row toggles when clicked`() {
        var checked = false
        compose.setContent {
            TermuxShellTheme {
                SettingsGroup {
                    SettingsSwitchRow(
                        title = R.string.termux_soft_keyboard_enabled_title,
                        summary = R.string.termux_soft_keyboard_enabled_off,
                        checked = false,
                        tag = "switch",
                        onChange = { checked = it },
                    )
                }
            }
        }

        compose.onNodeWithTag("switch").assertIsOff().performClick()
        assertTrue(checked)
    }

    @Test
    fun `a disabled switch row ignores clicks`() {
        var checked = false
        compose.setContent {
            TermuxShellTheme {
                SettingsGroup {
                    SettingsSwitchRow(
                        title = R.string.termux_soft_keyboard_enabled_title,
                        summary = R.string.termux_soft_keyboard_enabled_off,
                        checked = false,
                        tag = "disabled_switch",
                        enabled = false,
                        onChange = { checked = it },
                    )
                }
            }
        }

        compose.onNodeWithTag("disabled_switch").assertIsNotEnabled().performClick()
        assertFalse(checked)
    }

    @Test
    fun `a link row with a trailing action replaces the chevron`() {
        var clicked = false
        compose.setContent {
            TermuxShellTheme {
                SettingsGroup {
                    SettingsLinkRow(
                        title = "Floating terminal",
                        summary = "Open or close the floating terminal window.",
                        onClick = { clicked = true },
                        testTag = "action_row",
                        trailingAction = "Toggle",
                    )
                }
            }
        }

        compose.onNodeWithTag("action_row").assertHasClickAction().performClick()
        assertTrue(clicked)
        compose.onNodeWithTag("action_row_action", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("action_row_chevron", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `settings intro and notice render their copy`() {
        compose.setContent {
            TermuxShellTheme {
                androidx.compose.foundation.layout.Column {
                    SettingsScreenIntro("Intro copy")
                    SettingsNotice("Termux:API is not installed.")
                }
            }
        }

        compose.onNodeWithText("Intro copy").assertExists()
        compose.onNodeWithText("Termux:API is not installed.").assertExists()
    }

    @Test
    fun `log level row matches shared row height and horizontal inset`() {
        compose.setContent {
            TermuxShellTheme {
                SettingsGroup {
                    LogLevelRow(
                        value = LogLevels.DEFAULT,
                        label = { "Default" },
                        onClick = {},
                        rowTestTag = "log_row",
                    )
                }
            }
        }

        val row = compose.onNodeWithTag("log_row").assertHeightIsAtLeast(56.dp)
            .getUnclippedBoundsInRoot()
        val title = compose.onNodeWithText("Log level", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val chevron = compose.onNodeWithTag("log_row_chevron", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue("title left inset=${title.left - row.left}", title.left - row.left >= 12.dp)
        assertTrue("chevron end inset=${row.right - chevron.right}", row.right - chevron.right >= 12.dp)
    }
}
