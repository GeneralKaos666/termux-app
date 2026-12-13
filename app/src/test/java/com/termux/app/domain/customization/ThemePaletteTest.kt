package com.termux.app.domain.customization

import com.termux.app.domain.appearance.ColorSchemePreset
import com.termux.app.domain.appearance.ColorSchemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePaletteTest {

    @Test
    fun `follow terminal dark uses the terminal background`() {
        val palette = ThemePalette.build(
            ChromeThemeSettings(source = ChromeThemeSource.FOLLOW_TERMINAL, mode = AppearanceMode.DARK),
            ColorSchemes.NORD.colors,
            dark = true,
        )
        assertEquals(ColorSchemes.NORD.colors.background, palette.background)
        assertTrue(ColorMath.contrastRatio(palette.onBackground, palette.background) >= 4.5)
    }

    @Test
    fun `forced light rebuilds neutrals from a dark terminal scheme`() {
        val palette = ThemePalette.build(
            ChromeThemeSettings(source = ChromeThemeSource.FOLLOW_TERMINAL, mode = AppearanceMode.LIGHT),
            ColorSchemes.NORD.colors,
            dark = false,
        )
        assertTrue(ColorMath.relativeLuminance(palette.background) > 0.5)
        assertTrue(ColorMath.contrastRatio(palette.onBackground, palette.background) >= 4.5)
    }

    @Test
    fun `low contrast accent and error are adjusted for body text`() {
        val palette = ThemePalette.build(
            ChromeThemeSettings(
                source = ChromeThemeSource.BUNDLED,
                accent = 0xFF000000.toInt(),
            ),
            ColorSchemes.TERMUX_DEFAULT.colors,
            dark = true,
        )
        assertTrue(ColorMath.contrastRatio(palette.primary, palette.background) >= 4.5)
        assertTrue(ColorMath.contrastRatio(palette.primary, palette.surfaceVariant) >= 4.5)
        assertTrue(ColorMath.contrastRatio(palette.error, palette.background) >= 4.5)
        assertTrue(ColorMath.contrastRatio(palette.error, palette.surfaceVariant) >= 4.5)
    }

    @Test
    fun `bundled palette uses the named preset background and ignores accent in follow mode`() {
        val palette = ThemePalette.build(
            ChromeThemeSettings(
                source = ChromeThemeSource.BUNDLED,
                presetName = ColorSchemes.DRACULA.name,
            ),
            ColorSchemes.NORD.colors,
            dark = true,
        )
        assertEquals(ColorSchemes.DRACULA.colors.background, palette.background)

        val follow = ThemePalette.build(
            ChromeThemeSettings(
                source = ChromeThemeSource.FOLLOW_TERMINAL,
                accent = 0xFFFF00FF.toInt(),
            ),
            ColorSchemes.NORD.colors,
            dark = true,
        )
        val followWithoutAccent = ThemePalette.build(
            ChromeThemeSettings(source = ChromeThemeSource.FOLLOW_TERMINAL),
            ColorSchemes.NORD.colors,
            dark = true,
        )
        // Follow mode ignores the accent; the contrast adjustment applies to both equally.
        assertEquals(followWithoutAccent.primary, follow.primary)
    }

    @Test
    fun `bundled palette resolves a user scheme by name`() {
        val custom = ColorSchemePreset("gruvbox/dark", ColorSchemes.GRUVBOX_DARK.colors)
        val palette = ThemePalette.build(
            ChromeThemeSettings(
                source = ChromeThemeSource.BUNDLED,
                presetName = custom.name,
            ),
            ColorSchemes.NORD.colors,
            dark = true,
            customPresets = listOf(custom),
        )
        assertEquals(ColorSchemes.GRUVBOX_DARK.colors.background, palette.background)
    }

    @Test
    fun `surface roles stay distinct from the background`() {
        val palette = ThemePalette.build(
            ChromeThemeSettings(source = ChromeThemeSource.FOLLOW_TERMINAL),
            ColorSchemes.TERMUX_DEFAULT.colors,
            dark = true,
        )
        assertTrue(palette.surface != palette.background)
        assertTrue(palette.surfaceVariant != palette.surface)
        assertTrue(ColorMath.contrastRatio(palette.onSurface, palette.surface) >= 4.5)
    }

    @Test
    fun `dark scheme has four lifted container tones and a divider tone`() {
        val palette = ThemePalette.build(
            ChromeThemeSettings(source = ChromeThemeSource.FOLLOW_TERMINAL),
            ColorSchemes.TERMUX_DEFAULT.colors,
            dark = true,
        )
        assertEquals(palette.background, palette.surfaceContainerLowest)
        val lifted = listOf(
            palette.surfaceContainerLow,
            palette.surfaceContainer,
            palette.surfaceContainerHigh,
            palette.surfaceContainerHighest,
        )
        assertEquals(lifted.size, lifted.toSet().size)
        lifted.forEach { assertTrue(it != palette.background) }
        assertTrue(ColorMath.contrastRatio(palette.onSurface, palette.surfaceContainerHighest) >= 4.5)
        val bg = ColorMath.relativeLuminance(palette.background)
        val divider = ColorMath.relativeLuminance(palette.outlineVariant)
        val outline = ColorMath.relativeLuminance(palette.outline)
        assertTrue(divider > bg && divider < outline)
        assertRampOrder(palette, dark = true)
    }

    @Test
    fun `light scheme keeps body text readable on the highest container`() {
        val palette = ThemePalette.build(
            ChromeThemeSettings(
                source = ChromeThemeSource.BUNDLED,
                presetName = ColorSchemes.SOLARIZED_LIGHT.name,
            ),
            ColorSchemes.NORD.colors,
            dark = false,
        )
        assertTrue(ColorMath.relativeLuminance(palette.background) > 0.5)
        assertTrue(ColorMath.contrastRatio(palette.onSurface, palette.surfaceContainerHighest) >= 4.5)
        assertTrue(ColorMath.contrastRatio(palette.onSurfaceVariant, palette.surfaceContainerHigh) >= 4.5)
        val lifted = listOf(
            palette.surfaceContainerLow,
            palette.surfaceContainer,
            palette.surfaceContainerHigh,
            palette.surfaceContainerHighest,
        )
        assertEquals(lifted.size, lifted.toSet().size)
        assertRampOrder(palette, dark = false)
    }

    @Test
    fun `custom preset keeps its background and a well-formed ramp`() {
        val custom = ColorSchemePreset("mine/light", ColorSchemes.SOLARIZED_LIGHT.colors)
        val palette = ThemePalette.build(
            ChromeThemeSettings(
                source = ChromeThemeSource.BUNDLED,
                presetName = custom.name,
            ),
            ColorSchemes.NORD.colors,
            dark = false,
            customPresets = listOf(custom),
        )
        assertEquals(ColorSchemes.SOLARIZED_LIGHT.colors.background, palette.background)
        assertRampOrder(palette, dark = false)
    }

    /** The ramp must step away from the background in one direction, darkest last for light. */
    private fun assertRampOrder(palette: ChromePalette, dark: Boolean) {
        val luminance = listOf(
            palette.surfaceContainerLowest,
            palette.surfaceContainerLow,
            palette.surfaceContainer,
            palette.surfaceContainerHigh,
            palette.surfaceContainerHighest,
            palette.outlineVariant,
        ).map { ColorMath.relativeLuminance(it) }
        val ordered = if (dark) {
            luminance.zipWithNext().all { (first, second) -> first < second }
        } else {
            luminance.zipWithNext().all { (first, second) -> first > second }
        }
        assertTrue("ramp $luminance is not ordered for dark=$dark", ordered)
    }

    @Test
    fun `ensure contrast reaches the floor even for a near-identical pair`() {
        val adjusted = ColorMath.ensureContrast(0xFF808080.toInt(), 0xFF7F7F7F.toInt(), 4.5)
        val ratio = ColorMath.contrastRatio(adjusted, 0xFF7F7F7F.toInt())
        assertTrue(ratio >= 4.5)
    }
}
