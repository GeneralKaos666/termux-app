package com.termux.app.ui.appearance

import com.termux.app.domain.appearance.ColorSchemes
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ChromeThemeSettings
import com.termux.app.domain.customization.ChromeThemeSource
import com.termux.app.domain.customization.ColorMath
import com.termux.app.domain.customization.ThemePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {

    @Test
    fun `black on white is the maximum contrast ratio`() {
        assertEquals(21.0, contrastRatio(0xff000000.toInt(), 0xffffffff.toInt()), 0.01)
    }

    @Test
    fun `a colour against itself has ratio one`() {
        assertEquals(1.0, contrastRatio(0xff336699.toInt(), 0xff336699.toInt()), 0.01)
    }

    @Test
    fun `solarized light meets WCAG AA for body text`() {
        val colors = ColorSchemes.SOLARIZED_LIGHT.colors
        assertFalse(hasLowContrast(colors))
        assertTrue(contrastRatio(colors.foreground, colors.background) >= 4.5)
    }

    @Test
    fun `the default dark scheme is not flagged`() {
        assertFalse(hasLowContrast(ColorSchemes.TERMUX_DEFAULT.colors))
    }

    @Test
    fun `outline token meets the 3 to 1 boundary target against surface and background`() {
        ColorSchemes.presets.forEach { preset ->
            listOf(true, false).forEach { dark ->
                val palette = ThemePalette.build(
                    ChromeThemeSettings(
                        source = ChromeThemeSource.BUNDLED,
                        presetName = preset.name,
                        mode = if (dark) AppearanceMode.DARK else AppearanceMode.LIGHT,
                    ),
                    ColorSchemes.TERMUX_DEFAULT.colors,
                    dark = dark,
                )
                val againstSurface = ColorMath.contrastRatio(palette.outline, palette.surface)
                val againstBackground = ColorMath.contrastRatio(palette.outline, palette.background)
                assertTrue(
                    "${preset.name} dark=$dark outline/surface=$againstSurface",
                    againstSurface >= 3.0,
                )
                assertTrue(
                    "${preset.name} dark=$dark outline/background=$againstBackground",
                    againstBackground >= 3.0,
                )
            }
        }
    }
}
