package com.termux.app.ui.appearance

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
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
}
