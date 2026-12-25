package com.termux.app.ui.appearance

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.termux.app.domain.customization.CornerStyle
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(qualifiers = "w400dp-h2400dp")
class LayoutSectionHandlesTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `layout preview keeps two key rows and shows page dots for one page`() {
        compose.setContent {
            TermuxShellTheme {
                LayoutPreview(
                    layout = LayoutSettings(extraKeysPages = 1),
                    showExtraKeysHandle = false,
                )
            }
        }

        compose.onNodeWithTag("layout_preview_key_row_0").assertExists()
        compose.onNodeWithTag("layout_preview_key_row_1").assertExists()
        compose.onNodeWithTag("layout_preview_page_dots").assertExists()
    }

    @Test
    fun `extra-keys chevron switch edits the staged visibility`() {
        var layout by mutableStateOf(LayoutSettings())
        var showHandle by mutableStateOf(true)
        compose.setContent {
            TermuxShellTheme {
                Column {
                    LayoutSection(
                        layout = layout,
                        onChange = { layout = it },
                        showExtraKeysHandle = showHandle,
                        onShowExtraKeysHandleChange = { showHandle = it },
                    )
                }
            }
        }

        compose.onNodeWithText("Extra keys").performClick()
        compose.onNodeWithTag("layout_extra_keys_handle").assertExists().performClick()

        assertFalse(showHandle)
    }

    @Test
    fun `corner style, radius, outline and transparency edit the layout`() {
        var layout by mutableStateOf(LayoutSettings())
        compose.setContent {
            TermuxShellTheme {
                Column {
                    LayoutSection(layout = layout, onChange = { layout = it })
                }
            }
        }

        compose.onNodeWithText("Corners and buttons").assertExists().performClick()
        compose.onNodeWithText("Cut").performClick()
        assertEquals(CornerStyle.CUT, layout.cornerStyle)
        compose.onNodeWithTag("layout_corner_radius").assertExists()
        compose.onNodeWithTag("layout_corner_transparency")
            .assertRangeInfoEquals(ProgressBarRangeInfo(0f, 0f..100f))

        layout = LayoutSettings(outlineColor = 0xFF00FF00.toInt())
        compose.onNodeWithText("#00ff00").assertExists()
        compose.onNodeWithText("Auto").performClick()
        assertNull(layout.outlineColor)
    }
}
