package com.termux.app.ui.appearance

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AppearanceControlLabelsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `font size, blink and colour picker sliders have accessible names`() {
        compose.setContent {
            Column {
                FontSizeRow(size = 14, range = 10..30, onChange = {})
                BlinkRow(rate = 500, onChange = {})
                ColorPickerDialog(
                    initialColor = 0xFF112233.toInt(),
                    title = "Accent",
                    onDismiss = {},
                    onConfirm = {},
                )
            }
        }

        compose.onNodeWithContentDescription("Font size").assertExists()
        compose.onNodeWithContentDescription("Cursor blink rate").assertExists()
        compose.onNodeWithContentDescription("Saturation").assertExists()
        compose.onNodeWithContentDescription("Brightness").assertExists()
        compose.onNodeWithContentDescription("Hue").assertExists()
    }
}
