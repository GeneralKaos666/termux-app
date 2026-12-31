package com.termux.app.ui.appearance

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.termux.app.domain.customization.statusindicator.StatusIndicatorAnchor
import com.termux.app.domain.customization.statusindicator.StatusIndicatorEventGlyphSet
import com.termux.app.domain.customization.statusindicator.StatusIndicatorIconGlyph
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
                StatusIndicatorTab(
                    settings = settings,
                    onChange = {
                        settings = it
                        onSettings(it)
                    },
                    legacyMasterOff = legacyMasterOff,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    @Test
    fun `preview renders staged template`() {
        var settings by mutableStateOf(StatusIndicatorSettings(template = "[{index}]"))
        compose.setContent {
            TermuxShellTheme {
                StatusIndicatorTab(
                    settings = settings,
                    onChange = { settings = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        compose.onNodeWithTag(StatusIndicatorTags.PREVIEW).assertIsDisplayed()
        compose.onNodeWithText("[1]").assertExists()

        settings = settings.copy(template = "[{index}] {name}")
        compose.waitForIdle()

        compose.onNodeWithText("[1] shell").assertExists()
    }

    @Test
    fun `sections start collapsed with summaries and mark changed sections`() {
        setTab(initial = StatusIndicatorSettings(offsetXdp = 4))
        compose.onNodeWithText("When it appears").assertIsDisplayed()
        compose.onNodeWithText("3 events enabled").assertExists()
        compose.onNodeWithText("Content").assertExists()
        compose.onNodeWithText("[{index}] {name}").assertExists()
        compose.onNodeWithText("Position").assertExists()
        compose.onNodeWithText("Top centre · X 4 · Y 0 dp").assertExists()
        compose.onNodeWithText("Look").assertExists()
        compose.onNodeWithText("14 sp · 100% opacity · radius 24 dp").assertExists()
        compose.onNodeWithTag(StatusIndicatorTags.TEMPLATE).assertDoesNotExist()
    }

    @Test
    fun `changed section shows a changed badge when it differs from applied`() {
        var settings by mutableStateOf(StatusIndicatorSettings(offsetXdp = 4))
        compose.setContent {
            TermuxShellTheme {
                StatusIndicatorTab(
                    settings = settings,
                    onChange = { settings = it },
                    applied = StatusIndicatorSettings(),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        compose.onNodeWithText("Changed").assertExists()
    }

    @Test
    fun `token chip appends token to template`() {
        var settings by mutableStateOf(StatusIndicatorSettings(template = "[{index}] "))
        compose.setContent {
            TermuxShellTheme {
                StatusIndicatorTab(
                    settings = settings,
                    onChange = { settings = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        compose.onNodeWithText("Content").performScrollTo().performClick()
        compose.onNodeWithTag(StatusIndicatorTags.TOKEN_PREFIX + "cwd")
            .performScrollTo()
            .performClick()

        assertEquals("[{index}] {cwd}", settings.template)
    }

    @Test
    fun `content section picks icon glyph and event glyph set`() {
        var settings by mutableStateOf(StatusIndicatorSettings())
        compose.setContent {
            TermuxShellTheme {
                StatusIndicatorTab(
                    settings = settings,
                    onChange = { settings = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        compose.onNodeWithText("Content").performScrollTo().performClick()
        compose.onNodeWithTag(StatusIndicatorTags.ICON_GLYPH_PREFIX + "sparkle")
            .performScrollTo()
            .performClick()
        compose.onNodeWithTag(StatusIndicatorTags.EVENT_GLYPH_SET_PREFIX + "alternate")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        assertEquals(StatusIndicatorIconGlyph.SPARKLE, settings.iconGlyph)
        assertEquals(StatusIndicatorEventGlyphSet.ALTERNATE, settings.eventGlyphSet)
    }

    @Test
    fun `changing icon glyph marks the content section changed`() {
        assertChanged(StatusIndicatorSettings(iconGlyph = StatusIndicatorIconGlyph.SPARKLE))
    }

    @Test
    fun `changing event glyph set marks the content section changed`() {
        assertChanged(StatusIndicatorSettings(eventGlyphSet = StatusIndicatorEventGlyphSet.ALTERNATE))
    }

    private fun assertChanged(settings: StatusIndicatorSettings) {
        compose.setContent {
            TermuxShellTheme {
                StatusIndicatorTab(
                    settings = settings,
                    onChange = {},
                    applied = StatusIndicatorSettings(),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        compose.onNodeWithText("Changed").assertExists()
    }

    @Test
    fun `trigger panel groups events behind sub-sections`() {
        var settings by mutableStateOf(StatusIndicatorSettings())
        compose.setContent {
            TermuxShellTheme {
                StatusIndicatorTab(
                    settings = settings,
                    onChange = { settings = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        assertFalse(settings.triggers.bell)
        compose.onNodeWithText("When it appears").performClick()
        compose.onNodeWithTag(StatusIndicatorTags.TRIGGER_PREFIX + "bell").assertDoesNotExist()
        compose.onNodeWithTag(StatusIndicatorTags.TRIGGER_PREFIX + "switch").assertDoesNotExist()
        compose.onNodeWithText("Session changes").assertExists()
        compose.onNodeWithText("Background activity").assertExists()

        compose.onNodeWithText("Session changes").performScrollTo().performClick()
        compose.onNodeWithTag(StatusIndicatorTags.TRIGGER_PREFIX + "created")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertTrue(settings.triggers.created)
        compose.onNodeWithTag(StatusIndicatorTags.TRIGGER_PREFIX + "bell").assertDoesNotExist()

        compose.onNodeWithText("Background activity").performScrollTo().performClick()
        compose.onNodeWithTag(StatusIndicatorTags.TRIGGER_PREFIX + "bell")
            .performScrollTo()
            .performClick()
        compose.waitForIdle()

        assertTrue(settings.triggers.bell)
        compose.onNodeWithTag(StatusIndicatorTags.TRIGGER_PREFIX + "title_changed").assertExists()
    }

    @Test
    fun `legacy master off shows notice and disables controls`() {
        setTab(legacyMasterOff = true)

        compose.onNodeWithTag(StatusIndicatorTags.LEGACY_OFF).assertIsDisplayed()
        compose.onNodeWithText("When it appears").performClick()
        compose.onNodeWithTag(StatusIndicatorTags.SHOW).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Background activity").performScrollTo().performClick()
        compose.onNodeWithTag(StatusIndicatorTags.TRIGGER_PREFIX + "bell")
            .performScrollTo()
            .assertIsNotEnabled()
    }

    @Test
    fun `anchor picker keeps the grid behind disclosure and selects bottom end`() {
        var settings by mutableStateOf(StatusIndicatorSettings())
        compose.setContent {
            TermuxShellTheme {
                StatusIndicatorTab(
                    settings = settings,
                    onChange = { settings = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        compose.onNodeWithText("Position").performClick()
        compose.onNodeWithTag(StatusIndicatorTags.ANCHOR_PREFIX + "bottom_end").assertDoesNotExist()
        compose.onNodeWithText("Anchor").performScrollTo().performClick()
        StatusIndicatorAnchor.entries.forEach { anchor ->
            compose.onNodeWithTag(StatusIndicatorTags.ANCHOR_PREFIX + anchor.name.lowercase())
                .assertExists()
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
                StatusIndicatorTab(
                    settings = settings,
                    onChange = { settings = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        compose.onNodeWithText("[1] shell").assertDoesNotExist()
        compose.onNodeWithText("When it appears").performClick()
        compose.onNodeWithTag(StatusIndicatorTags.SHOW).performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("[1] shell").assertExists()
    }

    @Test
    fun `border follow theme clears a custom border colour`() {
        var settings by mutableStateOf(StatusIndicatorSettings(borderArgb = 0xFF112233.toInt()))
        compose.setContent {
            TermuxShellTheme {
                StatusIndicatorTab(
                    settings = settings,
                    onChange = { settings = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        compose.onNodeWithText("Look").performScrollTo().performClick()
        compose.onNodeWithTag(StatusIndicatorTags.BORDER_FOLLOW)
            .performScrollTo()
            .performClick()

        assertEquals(null, settings.borderArgb)
    }

    @Test
    fun `reset asks confirmation and restores defaults`() {
        var settings by mutableStateOf(
            StatusIndicatorSettings(template = "custom", anchor = StatusIndicatorAnchor.BOTTOM_END, enabled = false),
        )
        compose.setContent {
            TermuxShellTheme {
                StatusIndicatorTab(
                    settings = settings,
                    onChange = { settings = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        compose.onNodeWithTag(StatusIndicatorTags.RESET).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Restore status indicator defaults?").assertExists()
        compose.onNodeWithText("Restore").performClick()
        compose.waitForIdle()

        assertEquals(StatusIndicatorSettings(), settings)
    }

    @Test
    fun `look section groups size colour and timing controls`() {
        setTab()
        compose.onNodeWithText("Look").performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Size").assertExists()
        compose.onNodeWithText("Shape & padding").assertExists()
        compose.onNodeWithText("Border & shadow").assertExists()
        compose.onNodeWithText("Colour").assertExists()
        compose.onNodeWithText("Timing").assertExists()
        compose.onNodeWithText("Size & shape").assertDoesNotExist()
        compose.onNodeWithTag(StatusIndicatorTags.MAX_WIDTH).performScrollTo().assertExists()
        compose.onNodeWithTag(StatusIndicatorTags.TEXT_SIZE).performScrollTo().assertExists()
        compose.onNodeWithTag(StatusIndicatorTags.PADDING_H).performScrollTo().assertExists()
        compose.onNodeWithTag(StatusIndicatorTags.PADDING_V).performScrollTo().assertExists()
        compose.onNodeWithTag(StatusIndicatorTags.CORNER_RADIUS).performScrollTo().assertExists()
        compose.onNodeWithTag(StatusIndicatorTags.BORDER_WIDTH).performScrollTo().assertExists()
        compose.onNodeWithTag(StatusIndicatorTags.SHADOW).performScrollTo().assertExists()
        compose.onNodeWithTag(StatusIndicatorTags.BACKGROUND_FOLLOW).performScrollTo().assertExists()
        compose.onNodeWithTag(StatusIndicatorTags.DURATION).performScrollTo().assertExists()
    }

    @Test
    fun `low contrast custom colours warn and offer an accessible text colour`() {
        var settings by mutableStateOf(
            StatusIndicatorSettings(
                backgroundArgb = 0xFFFFFFFF.toInt(),
                textArgb = 0xFFFFFFFF.toInt(),
            ),
        )
        compose.setContent {
            TermuxShellTheme {
                StatusIndicatorTab(
                    settings = settings,
                    onChange = { settings = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        compose.onNodeWithText("Look").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(StatusIndicatorTags.CONTRAST_WARNING).performScrollTo().assertExists()
        compose.onNodeWithTag(StatusIndicatorTags.CONTRAST_FIX).performScrollTo().performClick()
        compose.waitForIdle()

        val fixed = requireNotNull(settings.textArgb)
        assertTrue(
            com.termux.app.domain.customization.ColorMath.contrastRatio(
                fixed,
                requireNotNull(settings.backgroundArgb),
            ) >= 4.5,
        )
    }

    @Test
    fun `translucent fill warns when text can lose worst case contrast`() {
        setTab(
            initial = StatusIndicatorSettings(
                backgroundArgb = 0xFF000000.toInt(),
                textArgb = 0xFFFFFFFF.toInt(),
                opacityPercent = 50,
            ),
        )
        compose.onNodeWithText("Look").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(StatusIndicatorTags.CONTRAST_OPACITY_WARNING)
            .performScrollTo()
            .assertExists()
    }

    @Test
    fun `custom background picker confirms custom color`() {
        var settings by mutableStateOf(StatusIndicatorSettings())
        compose.setContent {
            TermuxShellTheme {
                StatusIndicatorTab(
                    settings = settings,
                    onChange = { settings = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        compose.onNodeWithText("Look").performScrollTo().performClick()
        compose.onNodeWithTag(StatusIndicatorTags.BACKGROUND_CUSTOM)
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onNodeWithText("OK").assertExists().performClick()
        compose.waitForIdle()

        assertNotNull(settings.backgroundArgb)
    }
}
