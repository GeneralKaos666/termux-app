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
import com.termux.app.domain.customization.indicator.IndicatorAnchor
import com.termux.app.domain.customization.indicator.IndicatorSettings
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
class IndicatorTabTest {

    @get:Rule
    val compose = createComposeRule()

    private fun setTab(
        initial: IndicatorSettings = IndicatorSettings(),
        legacyMasterOff: Boolean = false,
        onSettings: (IndicatorSettings) -> Unit = {},
    ) {
        var settings by mutableStateOf(initial)
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    IndicatorTab(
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
        var settings by mutableStateOf(IndicatorSettings(template = "[{index}]"))
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    IndicatorTab(settings = settings, onChange = { settings = it })
                }
            }
        }

        compose.onNodeWithTag(IndicatorTags.PREVIEW).assertIsDisplayed()
        compose.onNodeWithText("[1]").assertExists()

        settings = settings.copy(template = "[{index}] {name}")
        compose.waitForIdle()

        compose.onNodeWithText("[1] shell").assertExists()
    }

    @Test
    fun `token chip appends token to template`() {
        var settings by mutableStateOf(IndicatorSettings(template = "[{index}] "))
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    IndicatorTab(settings = settings, onChange = { settings = it })
                }
            }
        }

        compose.onNodeWithTag("indicator_show_icon").performScrollTo()
        compose.onNodeWithTag(IndicatorTags.TOKEN_PREFIX + "cwd").performScrollTo().performClick()

        assertEquals("[{index}] {cwd}", settings.template)
    }

    @Test
    fun `trigger toggles update settings`() {
        var settings by mutableStateOf(IndicatorSettings())
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    IndicatorTab(settings = settings, onChange = { settings = it })
                }
            }
        }

        assertFalse(settings.triggers.bell)
        compose.onNodeWithTag(IndicatorTags.TRIGGER_PREFIX + "bell").performScrollTo().performClick()

        assertTrue(settings.triggers.bell)
    }

    @Test
    fun `legacy master off shows notice and disables controls`() {
        setTab(legacyMasterOff = true)

        compose.onNodeWithTag(IndicatorTags.LEGACY_OFF).assertIsDisplayed()
        compose.onNodeWithTag(IndicatorTags.SHOW).assertIsNotEnabled()
        compose.onNodeWithTag(IndicatorTags.TRIGGER_PREFIX + "bell").assertIsNotEnabled()
    }

    @Test
    fun `anchor picker selects bottom end`() {
        var settings by mutableStateOf(IndicatorSettings())
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    IndicatorTab(settings = settings, onChange = { settings = it })
                }
            }
        }

        compose.onNodeWithTag(IndicatorTags.ANCHOR_PREFIX + "bottom_end")
            .performScrollTo()
            .performClick()

        assertEquals(IndicatorAnchor.BOTTOM_END, settings.anchor)
    }

    @Test
    fun `enabling show on an initially disabled preview renders the preview`() {
        var settings by mutableStateOf(IndicatorSettings(enabled = false))
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    IndicatorTab(settings = settings, onChange = { settings = it })
                }
            }
        }

        compose.onNodeWithText("[1] shell").assertDoesNotExist()
        compose.onNodeWithTag(IndicatorTags.SHOW).performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("[1] shell").assertExists()
    }

    @Test
    fun `border follow theme clears a custom border colour`() {
        var settings by mutableStateOf(IndicatorSettings(borderArgb = 0xFF112233.toInt()))
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    IndicatorTab(settings = settings, onChange = { settings = it })
                }
            }
        }

        compose.onNodeWithTag(IndicatorTags.ANIMATE).performScrollTo()
        compose.onNodeWithTag(IndicatorTags.BORDER_FOLLOW).performClick()

        assertEquals(null, settings.borderArgb)
    }

    @Test
    fun `reset asks confirmation and restores defaults`() {
        var settings by mutableStateOf(
            IndicatorSettings(template = "custom", anchor = IndicatorAnchor.BOTTOM_END, enabled = false),
        )
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    IndicatorTab(settings = settings, onChange = { settings = it })
                }
            }
        }

        compose.onNodeWithTag(IndicatorTags.RESET).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Reset indicator?").assertExists()
        compose.onNodeWithText("Reset").performClick()
        compose.waitForIdle()

        assertEquals(IndicatorSettings(), settings)
    }

    @Test
    fun `custom background picker confirms custom color`() {
        var settings by mutableStateOf(IndicatorSettings())
        compose.setContent {
            TermuxShellTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    IndicatorTab(settings = settings, onChange = { settings = it })
                }
            }
        }

        compose.onNodeWithTag(IndicatorTags.BORDER_COLOR).performScrollTo()
        compose.onNodeWithTag(IndicatorTags.BACKGROUND_CUSTOM).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("OK").assertExists().performClick()
        compose.waitForIdle()

        assertNotNull(settings.backgroundArgb)
    }
}
