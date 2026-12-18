package com.termux.app.ui.appearance

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.termux.app.domain.appearance.ColorSchemes
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp")
@ConscryptMode(ConscryptMode.Mode.OFF)
class ColorSectionTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `ansi swatches meet the 48dp target and expose selection`() {
        compose.setContent {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                AnsiSwatches(
                    colors = ColorSchemes.TERMUX_DEFAULT.colors,
                    selectedIndex = 1,
                    onSelect = {},
                )
            }
        }

        val node = compose.onNodeWithTag("ansi_swatch_1")
        assertTrue(node.getUnclippedBoundsInRoot().width >= 48.dp)
        node.assertIsSelected()
    }

    @Test
    fun `ansi palette shows the edit hint`() {
        compose.setContent {
            AnsiSwatches(
                colors = ColorSchemes.TERMUX_DEFAULT.colors,
                selectedIndex = null,
                onSelect = {},
            )
        }

        compose.onNodeWithText("Tap a swatch to edit it").assertExists()
    }

    @Test
    fun `color row is a 48dp button with a chevron and click callback`() {
        var clicked = false
        compose.setContent {
            ColorRow(
                label = "Background",
                color = 0xff112233.toInt(),
                onClick = { clicked = true },
                chevronTag = "test_color_chevron",
            )
        }

        val row = compose.onNodeWithText("Background")
        assertTrue(row.getUnclippedBoundsInRoot().height >= 48.dp)
        row.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        compose.onNodeWithTag("test_color_chevron", useUnmergedTree = true).assertExists()
        row.performClick()
        assertTrue(clicked)
    }
}
