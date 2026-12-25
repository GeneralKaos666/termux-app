package com.termux.app.ui.appearance

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.termux.R
import com.termux.app.domain.appearance.CursorStyle
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp", fontScale = 1.3f)
@ConscryptMode(ConscryptMode.Mode.OFF)
class CursorStyleOptionsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `cursor style labels cover the new shapes`() {
        assertEquals(
            R.string.appearance_cursor_style_hollow_block,
            cursorStyleLabel(CursorStyle.HOLLOW_BLOCK),
        )
        assertEquals(
            R.string.appearance_cursor_style_double_underline,
            cursorStyleLabel(CursorStyle.DOUBLE_UNDERLINE),
        )
        assertEquals(
            R.string.appearance_cursor_style_hollow_bar,
            cursorStyleLabel(CursorStyle.HOLLOW_BAR),
        )
    }

    @Test
    fun `cursor style row selects the new shapes`() {
        var selected: CursorStyle? = null
        compose.setContent {
            TermuxShellTheme {
                CursorStyleRow(style = null, onSelect = { selected = it })
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Hollow block").performClick()
        assertEquals(CursorStyle.HOLLOW_BLOCK, selected)

        compose.onNodeWithText("Double underline").performClick()
        assertEquals(CursorStyle.DOUBLE_UNDERLINE, selected)

        compose.onNodeWithText("Hollow bar").performClick()
        assertEquals(CursorStyle.HOLLOW_BAR, selected)
    }

    @Test
    fun `all cursor styles stay visible without horizontal scrolling at 360dp`() {
        compose.setContent {
            TermuxShellTheme {
                CursorStyleRow(style = null, onSelect = {})
            }
        }
        compose.waitForIdle()

        val root = compose.onRoot().getUnclippedBoundsInRoot()
        listOf(
            "Default",
            "Block",
            "Underline",
            "Bar",
            "Hollow block",
            "Double underline",
            "Hollow bar",
        ).forEach { label ->
            val bounds = compose.onNodeWithText(label).getUnclippedBoundsInRoot()
            assertTrue(
                "$label starts outside the 360dp viewport: $bounds",
                bounds.left >= root.left,
            )
            assertTrue(
                "$label ends outside the 360dp viewport: $bounds / $root",
                bounds.right <= root.right,
            )
        }
    }

    @Test
    fun `every cursor style chip draws a shape preview`() {
        compose.setContent {
            TermuxShellTheme {
                CursorStyleRow(style = null, onSelect = {})
            }
        }
        compose.waitForIdle()

        listOf(
            "default",
            "block",
            "underline",
            "bar",
            "hollow_block",
            "double_underline",
            "hollow_bar",
        ).forEach { option ->
            compose.onNodeWithTag("cursor_style_preview_$option", useUnmergedTree = true)
                .assertIsDisplayed()
        }
    }
}
