package com.termux.app.ui.appearance

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.termux.app.domain.customization.HandleShape
import com.termux.app.domain.customization.LayoutSettings
import com.termux.app.ui.theme.TermuxShellTheme
import org.junit.Assert.assertEquals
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
    fun `shape chips and a transparency slider edit the layout`() {
        var layout by mutableStateOf(LayoutSettings())
        compose.setContent {
            TermuxShellTheme {
                Column {
                    LayoutSection(layout = layout, onChange = { layout = it })
                }
            }
        }

        compose.onNodeWithText("Floating handles").assertExists()
        compose.onNodeWithText("Rounded").performClick()
        assertEquals(HandleShape.ROUNDED_SQUARE, layout.handleShape)
        compose.onNodeWithTag("layout_handle_transparency").assertExists()
    }
}
