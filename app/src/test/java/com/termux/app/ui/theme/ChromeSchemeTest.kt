package com.termux.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import com.termux.app.domain.customization.AppearanceMode
import com.termux.app.domain.customization.ColorMath
import com.termux.app.domain.customization.ChromePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChromeSchemeTest {

    private val palette = ChromePalette(
        background = 0xFF101010.toInt(),
        onBackground = 0xFFF0F0F0.toInt(),
        surface = 0xFF181818.toInt(),
        onSurface = 0xFFE0E0E0.toInt(),
        surfaceVariant = 0xFF202020.toInt(),
        onSurfaceVariant = 0xFFC0C0C0.toInt(),
        surfaceContainerLowest = 0xFF101010.toInt(),
        surfaceContainerLow = 0xFF141414.toInt(),
        surfaceContainer = 0xFF1A1A1A.toInt(),
        surfaceContainerHigh = 0xFF1C1C1C.toInt(),
        surfaceContainerHighest = 0xFF242424.toInt(),
        outlineVariant = 0xFF404040.toInt(),
        primary = 0xFF80A0FF.toInt(),
        onPrimary = 0xFF000000.toInt(),
        primaryContainer = 0xFF304080.toInt(),
        onPrimaryContainer = 0xFFFFFFFF.toInt(),
        secondary = 0xFFC080FF.toInt(),
        onSecondary = 0xFF000000.toInt(),
        secondaryContainer = 0xFF402060.toInt(),
        onSecondaryContainer = 0xFFFFFFFF.toInt(),
        tertiary = 0xFF80FFFF.toInt(),
        onTertiary = 0xFF000000.toInt(),
        error = 0xFFFF8080.toInt(),
        onError = 0xFF000000.toInt(),
        outline = 0xFF808080.toInt(),
    )

    @Test
    fun `every owned role maps into the ColorScheme`() {
        val scheme: ColorScheme = palette.toColorScheme(dark = true)
        assertEquals(palette.background, scheme.background.toArgb())
        assertEquals(palette.onBackground, scheme.onBackground.toArgb())
        assertEquals(palette.surface, scheme.surface.toArgb())
        assertEquals(palette.onSurface, scheme.onSurface.toArgb())
        assertEquals(palette.primary, scheme.primary.toArgb())
        assertEquals(palette.onPrimary, scheme.onPrimary.toArgb())
        assertEquals(palette.secondary, scheme.secondary.toArgb())
        assertEquals(palette.tertiary, scheme.tertiary.toArgb())
        assertEquals(palette.error, scheme.error.toArgb())
        assertEquals(palette.outline, scheme.outline.toArgb())
        assertRamp(scheme)
    }

    @Test
    fun `the light branch maps the same ramp`() {
        val scheme: ColorScheme = palette.toColorScheme(dark = false)

        assertRamp(scheme)
    }

    private fun assertRamp(scheme: ColorScheme) {
        assertEquals(palette.outlineVariant, scheme.outlineVariant.toArgb())
        assertEquals(palette.surfaceContainerLowest, scheme.surfaceContainerLowest.toArgb())
        assertEquals(palette.surfaceContainerLow, scheme.surfaceContainerLow.toArgb())
        assertEquals(palette.surfaceContainer, scheme.surfaceContainer.toArgb())
        assertEquals(palette.surfaceContainerHigh, scheme.surfaceContainerHigh.toArgb())
        assertEquals(palette.surfaceContainerHighest, scheme.surfaceContainerHighest.toArgb())
        assertEquals(palette.background, scheme.surfaceDim.toArgb())
        assertEquals(palette.surfaceContainerHighest, scheme.surfaceBright.toArgb())
    }

    @Test
    fun `inverse primary stays readable on the inverse surface`() {
        for (dark in listOf(true, false)) {
            val scheme = palette.toColorScheme(dark = dark)
            val ratio = ColorMath.contrastRatio(
                scheme.inversePrimary.toArgb(),
                scheme.inverseSurface.toArgb(),
            )
            assertTrue("dark=$dark inverse primary contrast=$ratio", ratio >= 4.5)
        }
    }

    @Test
    fun `resolve dark mode follows explicit choices and system`() {
        assertTrue(resolveDarkMode(AppearanceMode.DARK, systemDark = false))
        assertFalse(resolveDarkMode(AppearanceMode.LIGHT, systemDark = true))
        assertTrue(resolveDarkMode(AppearanceMode.SYSTEM, systemDark = true))
        assertFalse(resolveDarkMode(AppearanceMode.SYSTEM, systemDark = false))
    }
}
