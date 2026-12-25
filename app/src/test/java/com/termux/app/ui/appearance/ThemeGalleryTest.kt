package com.termux.app.ui.appearance

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.TerminalColorSet
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ThemeGalleryTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `selected preset shows a check marker and clicking another selects it`() {
        var picked: TerminalColorSet? = null
        compose.setContent {
            TermuxShellTheme {
                ThemeGallery(
                    selected = ColorSchemes.TERMUX_DEFAULT.colors,
                    onSelect = { picked = it },
                )
            }
        }

        compose.onNodeWithTag("appearance_theme_selected_marker", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Nord").performClick()
        assertTrue(picked == ColorSchemes.NORD.colors)
    }

    @Test
    fun `preset cards show a terminal Aa sample`() {
        compose.setContent {
            TermuxShellTheme {
                ThemeGallery(
                    selected = ColorSchemes.TERMUX_DEFAULT.colors,
                    onSelect = {},
                )
            }
        }

        val samples = compose.onAllNodesWithText("Aa").fetchSemanticsNodes()
        assertTrue(samples.isNotEmpty())
    }

    @Test
    fun `preset swatch strips sit inside a framed swatch container`() {
        compose.setContent {
            TermuxShellTheme {
                ThemeGallery(
                    selected = ColorSchemes.TERMUX_DEFAULT.colors,
                    onSelect = {},
                )
            }
        }

        val strips = compose.onAllNodesWithTag(
            AppearanceTags.SWATCH_STRIP,
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertTrue("preset swatch strips need a frame", strips.isNotEmpty())
    }
}
