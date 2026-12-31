package com.termux.app.ui.statusindicator

import androidx.compose.ui.graphics.Color
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusIndicatorColorsTest {

    @Test
    fun `theme colors follow surface and on surface with full text alpha`() {
        val surface = Color(0xFF102030)
        val onSurface = Color(0xFFE0F0A0)

        val resolved = resolveStatusIndicatorColors(
            settings = StatusIndicatorSettings(),
            themeSurface = surface,
            themeOnSurface = onSurface,
        )

        assertEquals(surface.copy(alpha = 1f), resolved.background)
        assertEquals(onSurface.copy(alpha = 1f), resolved.text)
        assertEquals(1f, resolved.text.alpha, 0.0001f)
        assertNull(resolved.border)
    }

    @Test
    fun `custom colors override theme and opacity applies only to fill and border`() {
        val settings = StatusIndicatorSettings(
            backgroundArgb = 0xFF112233.toInt(),
            textArgb = 0xFF445566.toInt(),
            borderArgb = 0xFF778899.toInt(),
            opacityPercent = 50,
        )

        val resolved = resolveStatusIndicatorColors(
            settings = settings,
            themeSurface = Color.Red,
            themeOnSurface = Color.Blue,
        )

        assertEquals(Color(0xFF112233.toInt()).copy(alpha = 0.5f), resolved.background)
        assertEquals(Color(0xFF445566.toInt()).copy(alpha = 1f), resolved.text)
        assertEquals(Color(0xFF778899.toInt()).copy(alpha = 0.5f), resolved.border)
        assertEquals(0.5f, resolved.background.alpha, 0.01f)
        assertEquals(0.5f, resolved.border!!.alpha, 0.01f)
        assertEquals(1f, resolved.text.alpha, 0.01f)
    }

    @Test
    fun `theme border is used when border width is set without a custom border colour`() {
        val themeBorder = Color(0xFF778899)
        val resolved = resolveStatusIndicatorColors(
            settings = StatusIndicatorSettings(borderWidthDp = 2, opacityPercent = 50),
            themeSurface = Color.Red,
            themeOnSurface = Color.Blue,
            themeBorder = themeBorder,
        )

        assertEquals(themeBorder.copy(alpha = 0.5f), resolved.border)
    }

    @Test
    fun `low contrast text gets an accessible suggestion`() {
        val settings = StatusIndicatorSettings(
            backgroundArgb = 0xFFFFFFFF.toInt(),
            textArgb = 0xFFFFFFFF.toInt(),
        )

        val contrast = statusIndicatorContrast(settings, 0xFF000000.toInt(), 0xFFE0E0E0.toInt())

        assertEquals(1.0, contrast.baseRatio, 0.01)
        assertEquals(1.0, contrast.worstTransparentRatio, 0.01)
        assertTrue(
            com.termux.app.domain.customization.ColorMath.contrastRatio(
                contrast.suggestedTextArgb,
                settings.backgroundArgb!!,
            ) >= 4.5,
        )
    }

    @Test
    fun `translucent background warns about worst case contrast`() {
        val settings = StatusIndicatorSettings(
            backgroundArgb = 0xFF000000.toInt(),
            textArgb = 0xFFFFFFFF.toInt(),
            opacityPercent = 50,
        )

        val contrast = statusIndicatorContrast(settings, 0xFF000000.toInt(), 0xFFFFFFFF.toInt())

        assertTrue(contrast.baseRatio >= 4.5)
        assertTrue(contrast.worstTransparentRatio < 4.5)
    }

    @Test
    fun `null border stays null`() {
        val resolved = resolveStatusIndicatorColors(
            settings = StatusIndicatorSettings(
                backgroundArgb = 0xFF112233.toInt(),
                borderArgb = null,
            ),
            themeSurface = Color.Red,
            themeOnSurface = Color.Blue,
        )

        assertNull(resolved.border)
    }
}
