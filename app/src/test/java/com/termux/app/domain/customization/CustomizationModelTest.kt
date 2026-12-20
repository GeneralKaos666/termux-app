package com.termux.app.domain.customization

import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CustomizationModelTest {
    @Test
    fun `defaults are follow-terminal dark with two extra-key pages`() {
        val customization = AppCustomization()
        assertEquals(ChromeThemeSource.FOLLOW_TERMINAL, customization.chrome.source)
        assertEquals(AppearanceMode.DARK, customization.chrome.mode)
        assertEquals(100, customization.layout.extraKeysScalePercent)
        assertEquals(2, customization.layout.extraKeysPages)
    }

    @Test
    fun `corners default to fully rounded, opaque and theme outlined`() {
        val layout = LayoutSettings()
        assertEquals(CornerStyle.ROUNDED, layout.cornerStyle)
        assertEquals(LayoutLimits.MAX_CORNER_RADIUS_DP, layout.cornerRadiusDp)
        assertNull(layout.outlineColor)
        assertEquals(0, layout.cornerTransparencyPercent)
    }

    @Test
    fun `corner transparency and radius sanitize to the supported ranges`() {
        assertEquals(
            0,
            LayoutSettings(cornerTransparencyPercent = -20).sanitized().cornerTransparencyPercent,
        )
        assertEquals(
            LayoutLimits.MAX_CORNER_TRANSPARENCY_PERCENT,
            LayoutSettings(cornerTransparencyPercent = 500).sanitized().cornerTransparencyPercent,
        )
        assertEquals(0, LayoutSettings(cornerRadiusDp = -5).sanitized().cornerRadiusDp)
        assertEquals(
            LayoutLimits.MAX_CORNER_RADIUS_DP,
            LayoutSettings(cornerRadiusDp = 500).sanitized().cornerRadiusDp,
        )
    }

    @Test
    fun `outline colour sanitizes to opaque`() {
        assertEquals(
            0xFF123456.toInt(),
            LayoutSettings(outlineColor = 0x00123456).sanitized().outlineColor,
        )
        assertNull(LayoutSettings(outlineColor = null).sanitized().outlineColor)
    }

    @Test
    fun `layout sanitizes out-of-range values`() {
        val layout = LayoutSettings(
            extraKeysScalePercent = 500,
            extraKeysPages = 9,
            marginHorizontalDp = 999,
        ).sanitized()
        assertEquals(LayoutLimits.MAX_EXTRA_KEYS_SCALE, layout.extraKeysScalePercent)
        assertEquals(2, layout.extraKeysPages)
        assertEquals(LayoutLimits.MAX_MARGIN_DP, layout.marginHorizontalDp)
    }

    @Test
    fun `sanitized customization keeps default status indicator settings`() {
        assertEquals(StatusIndicatorSettings(), AppCustomization().sanitized().statusIndicator)
    }
}
