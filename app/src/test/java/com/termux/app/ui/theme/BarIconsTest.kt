package com.termux.app.ui.theme

import com.termux.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** System-bar icon appearance follows the bar actually drawn, including translucent bars. */
class BarIconsTest {

    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val transparent = 0

    @Test
    fun `opaque black bars keep light icons`() {
        assertTrue(barIconsShouldBeLight(black, white))
    }

    @Test
    fun `opaque light bars get dark icons`() {
        assertFalse(barIconsShouldBeLight(white, black))
    }

    @Test
    fun `mid luminance bars use whichever icon colour has higher contrast`() {
        // Luminance around 0.4: black icons are much more readable than white ones.
        assertFalse(barIconsShouldBeLight(0xFF808080.toInt(), white))
        assertEquals(
            R.style.TermuxSelectionToolbarOverlayLight,
            selectionToolbarStyleRes(0xFF808080.toInt()),
        )
    }

    @Test
    fun `a translucent bar follows the content behind it`() {
        assertTrue("light icons over a dark shell", barIconsShouldBeLight(transparent, black))
        assertFalse("dark icons over a light shell", barIconsShouldBeLight(transparent, white))
    }

    @Test
    fun `opaque secondary bars follow the resolved scheme background`() {
        assertEquals(white, secondaryBarColor(black, white))
        assertEquals(black, secondaryBarColor(white, black))
    }

    @Test
    fun `translucent bars are left untouched`() {
        assertEquals(transparent, secondaryBarColor(transparent, white))
    }
}
