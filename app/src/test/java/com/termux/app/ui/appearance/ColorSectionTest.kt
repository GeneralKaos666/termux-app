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
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.appearance.colorLabel
import com.termux.app.domain.appearance.colorToHex
import org.junit.Assert.assertEquals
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
    fun `ansi palette groups normal and bright with selected colour details`() {
        val colors = ColorSchemes.TERMUX_DEFAULT.colors
        compose.setContent {
            AnsiSwatches(
                colors = colors,
                selectedIndex = 1,
                onSelect = {},
            )
        }

        compose.onNodeWithText("Normal").assertExists()
        compose.onNodeWithText("Bright").assertExists()
        compose.onNodeWithText("${colorLabel(1)} · ${colorToHex(colors.ansi[1])}").assertExists()
    }

    @Test
    fun `palette dialog inspects a swatch and returns the chosen colour`() {
        var picked: Int? = null
        compose.setContent {
            Palette256Dialog(
                colors = ColorSchemes.TERMUX_DEFAULT.colors,
                selectedIndex = null,
                onDismiss = {},
                onSelect = { picked = it },
            )
        }

        val swatch = compose.onNodeWithTag("palette_swatch_17")
        assertTrue(
            "256-colour palette swatch must keep a 48dp touch target",
            swatch.getUnclippedBoundsInRoot().width >= 48.dp,
        )
        swatch.performClick()
        compose.onNodeWithText(colorLabel(17)).assertExists()
        compose.onNodeWithText("Edit colour").performClick()
        assertEquals(17, picked)
    }

    @Test
    fun `ansi swatches keep 8dp gaps between adjacent targets`() {
        compose.setContent {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                AnsiSwatches(
                    colors = ColorSchemes.TERMUX_DEFAULT.colors,
                    selectedIndex = null,
                    onSelect = {},
                )
            }
        }

        val first = compose.onNodeWithTag("ansi_swatch_0").getUnclippedBoundsInRoot()
        val second = compose.onNodeWithTag("ansi_swatch_1").getUnclippedBoundsInRoot()
        val gap = second.left - first.right
        assertTrue("ANSI swatch gap was $gap, expected at least 8dp", gap.value >= 7.9f)
    }

    @Test
    fun `palette dialog swatches keep 8dp gaps between adjacent targets`() {
        compose.setContent {
            Palette256Dialog(
                colors = ColorSchemes.TERMUX_DEFAULT.colors,
                selectedIndex = null,
                onDismiss = {},
                onSelect = {},
            )
        }

        val first = compose.onNodeWithTag("palette_swatch_16").getUnclippedBoundsInRoot()
        val second = compose.onNodeWithTag("palette_swatch_17").getUnclippedBoundsInRoot()
        val gap = second.left - first.right
        assertTrue("256-colour swatch gap was $gap, expected at least 8dp", gap.value >= 7.9f)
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
