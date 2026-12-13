package com.termux.app.domain.customization

import org.junit.Assert.assertEquals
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
    fun `handles default to the circle shape and fully opaque`() {
        val layout = LayoutSettings()
        assertEquals(HandleShape.CIRCLE, layout.handleShape)
        assertEquals(0, layout.handleTransparencyPercent)
    }

    @Test
    fun `handle transparency sanitizes to the supported range`() {
        assertEquals(0, LayoutSettings(handleTransparencyPercent = -20).sanitized().handleTransparencyPercent)
        assertEquals(
            LayoutLimits.MAX_HANDLE_TRANSPARENCY_PERCENT,
            LayoutSettings(handleTransparencyPercent = 500).sanitized().handleTransparencyPercent,
        )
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
}
