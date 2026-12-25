package com.termux.app.ui.appearance

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.termux.R
import com.termux.app.domain.appearance.CursorStyle
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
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

        compose.onNodeWithText("Hollow block").performScrollTo().performClick()
        assertEquals(CursorStyle.HOLLOW_BLOCK, selected)

        compose.onNodeWithText("Double underline").performScrollTo().performClick()
        assertEquals(CursorStyle.DOUBLE_UNDERLINE, selected)

        compose.onNodeWithText("Hollow bar").performScrollTo().performClick()
        assertEquals(CursorStyle.HOLLOW_BAR, selected)
    }
}
