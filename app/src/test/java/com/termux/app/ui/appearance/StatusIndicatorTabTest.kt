package com.termux.app.ui.appearance

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.termux.app.domain.customization.statusindicator.StatusIndicatorAnchor
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class StatusIndicatorTabTest {

    @get:Rule
    val compose = createComposeRule()

    private fun setTab(
        initial: StatusIndicatorSettings = StatusIndicatorSettings(),
        legacyMasterOff: Boolean = false,
        onSettings: (StatusIndicatorSettings) -> Unit = {},
    ) {
        var settings by mutableStateOf(initial)
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    StatusIndicatorTab(
                        settings = settings,
                        onChange = {
                            settings = it
                            onSettings(it)
                        },
                        legacyMasterOff = legacyMasterOff,
                    )
                }
            }
        }
    }

    @Test
    fun `preview renders staged template`() {
        var settings by mutableStateOf(StatusIndicatorSettings(template = "[{index}]"))
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    StatusIndicatorTab(settings = settings, onChange = { settings = it })
                }
            }
        }

        compose.onNodeWithTag(StatusIndicatorTags.PREVIEW).assertIsDisplayed()
        compose.onNodeWithText("[1]").assertExists()

        settings = settings.copy(template = "[{index}] {name}")
        compose.waitForIdle()

        compose.onNodeWithText("[1] shell").assertExists()
    }

    @Test
    fun `token chip appends token to template`() {
        var settings by mutableStateOf(StatusIndicatorSettings(template = "[{index}] "))
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    StatusIndicatorTab(settings = settings, onChange = { settings = it })
                }
            }
        }

        compose.onNodeWithTag("status_indicator_show_icon").performScrollTo()
        compose.onNodeWithTag(StatusIndicatorTags.TOKEN_PREFIX + "cwd").performScrollTo().performClick()

        assertEquals("[{index}] {cwd}", settings.template)
    }

    @Test
    fun `trigger toggles update settings`() {
        var settings by mutableStateOf(StatusIndicatorSettings())
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    StatusIndicatorTab(settings = settings, onChange = { settings = it })
                }
            }
        }

        assertFalse(settings.triggers.bell)
        compose.onNodeWithTag(StatusIndicatorTags.TRIGGER_PREFIX + "bell").performScrollTo().performClick()

        assertTrue(settings.triggers.bell)
    }

    @Test
    fun `legacy master off shows notice and disables controls`() {
        setTab(legacyMasterOff = true)

        compose.onNodeWithTag(StatusIndicatorTags.LEGACY_OFF).assertIsDisplayed()
        compose.onNodeWithTag(StatusIndicatorTags.SHOW).assertIsNotEnabled()
        compose.onNodeWithTag(StatusIndicatorTags.TRIGGER_PREFIX + "bell").assertIsNotEnabled()
    }

    @Test
    fun `anchor picker selects bottom end`() {
        var settings by mutableStateOf(StatusIndicatorSettings())
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    StatusIndicatorTab(settings = settings, onChange = { settings = it })
                }
            }
        }

        compose.onNodeWithTag(StatusIndicatorTags.ANCHOR_PREFIX + "bottom_end")
            .performScrollTo()
            .performClick()

        assertEquals(StatusIndicatorAnchor.BOTTOM_END, settings.anchor)
    }

    @Test
    fun `enabling show on an initially disabled preview renders the preview`() {
        var settings by mutableStateOf(StatusIndicatorSettings(enabled = false))
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    StatusIndicatorTab(settings = settings, onChange = { settings = it })
                }
            }
        }

        compose.onNodeWithText("[1] shell").assertDoesNotExist()
        compose.onNodeWithTag(StatusIndicatorTags.SHOW).performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("[1] shell").assertExists()
    }

    @Test
    fun `border follow theme clears a custom border colour`() {
        var settings by mutableStateOf(StatusIndicatorSettings(borderArgb = 0xFF112233.toInt()))
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    StatusIndicatorTab(settings = settings, onChange = { settings = it })
                }
            }
        }

        compose.onNodeWithTag(StatusIndicatorTags.ANIMATE).performScrollTo()
        compose.onNodeWithTag(StatusIndicatorTags.BORDER_FOLLOW).performClick()

        assertEquals(null, settings.borderArgb)
    }

    @Test
    fun `reset asks confirmation and restores defaults`() {
        var settings by mutableStateOf(
            StatusIndicatorSettings(template = "custom", anchor = StatusIndicatorAnchor.BOTTOM_END, enabled = false),
        )
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    StatusIndicatorTab(settings = settings, onChange = { settings = it })
                }
            }
        }

        compose.onNodeWithTag(StatusIndicatorTags.RESET).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Reset status indicator?").assertExists()
        compose.onNodeWithText("Reset").performClick()
        compose.waitForIdle()

        assertEquals(StatusIndicatorSettings(), settings)
    }

    @Test
    fun `custom background picker confirms custom color`() {
        var settings by mutableStateOf(StatusIndicatorSettings())
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    StatusIndicatorTab(settings = settings, onChange = { settings = it })
                }
            }
        }

        compose.onNodeWithTag(StatusIndicatorTags.BORDER_COLOR).performScrollTo()
        compose.onNodeWithTag(StatusIndicatorTags.BACKGROUND_CUSTOM).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("OK").assertExists().performClick()
        compose.waitForIdle()

        assertNotNull(settings.backgroundArgb)
    }
}
