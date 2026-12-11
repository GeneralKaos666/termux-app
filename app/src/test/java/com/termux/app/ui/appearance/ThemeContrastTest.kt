package com.termux.app.ui.appearance

import com.termux.app.domain.appearance.ColorSchemes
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
}
