package com.termux.app.domain.appearance

import com.termux.app.domain.customization.ColorMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewPresetsTest {

    @Test
    fun `new presets are bundled and uniquely named`() {
        val expected = listOf("Catppuccin Latte", "Tokyo Night Storm", "Rosé Pine Moon", "Gruvbox Light Hard")
        expected.forEach { name ->
            assertEquals(name, ColorSchemes.byName(name)?.name)
        }
        assertEquals(ColorSchemes.presets.size, ColorSchemes.presets.map { it.name }.distinct().size)
    }

    @Test
    fun `every preset meets the body contrast floor`() {
        ColorSchemes.presets.forEach { preset ->
            assertTrue(preset.name, ColorMath.contrastRatio(preset.colors.foreground, preset.colors.background) >= 4.5)
        }
    }
}
