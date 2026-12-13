package com.termux.app.ui.settings

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.termux.R
import com.termux.app.ui.theme.TermuxShellTheme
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
    }

    @Test
    fun `a switch row keeps its role inside a group`() {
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
}
