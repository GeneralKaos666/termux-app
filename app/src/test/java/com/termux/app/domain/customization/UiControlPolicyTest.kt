package com.termux.app.domain.customization

import org.junit.Assert.assertEquals
import org.junit.Test

class UiControlPolicyTest {

    @Test
    fun `follow properties uses terminal margin values`() {
        val settings = LayoutSettings(marginMode = MarginMode.FOLLOW_PROPERTIES)
        assertEquals(4 to 2, resolveMargins(settings, propertiesHorizontal = 4, propertiesVertical = 2))
    }

    @Test
    fun `override uses app margins and nulls fall back to zero`() {
        assertEquals(
            12 to 8,
            resolveMargins(
                LayoutSettings(
                    marginMode = MarginMode.OVERRIDE,
                    marginHorizontalDp = 12,
                    marginVerticalDp = 8,
                ),
                4,
                2,
            ),
        )
        assertEquals(
            0 to 0,
            resolveMargins(LayoutSettings(marginMode = MarginMode.OVERRIDE), 4, 2),
        )
    }

    @Test
    fun `palette triggers select their input`() {
        assertEquals(false, paletteShortcutEnabled(PaletteTrigger.SESSION_BAR))
        assertEquals(true, paletteShortcutEnabled(PaletteTrigger.HARDWARE_SHORTCUT))
        assertEquals(true, paletteShortcutEnabled(PaletteTrigger.BOTH))

        assertEquals(true, paletteBarEnabled(PaletteTrigger.SESSION_BAR))
        assertEquals(false, paletteBarEnabled(PaletteTrigger.HARDWARE_SHORTCUT))
        assertEquals(true, paletteBarEnabled(PaletteTrigger.BOTH))
    }

    @Test
    fun `handle background alpha maps transparency to opacity`() {
        assertEquals(1f, handleBackgroundAlpha(0), 0.0001f)
        assertEquals(0.7f, handleBackgroundAlpha(30), 0.0001f)
        assertEquals(0.3f, handleBackgroundAlpha(LayoutLimits.MAX_HANDLE_TRANSPARENCY_PERCENT), 0.0001f)
        assertEquals(0.3f, handleBackgroundAlpha(100), 0.0001f)
    }

    @Test
    fun `bubble diameters increase and keep a 48dp floor`() {
        assertEquals(48, bubbleDiameterDp(BubbleSize.SMALL))
        assertEquals(56, bubbleDiameterDp(BubbleSize.MEDIUM))
        assertEquals(72, bubbleDiameterDp(BubbleSize.LARGE))
    }
}
