package com.termux.app.domain.customization.statusindicator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusIndicatorSettingsTest {
    @Test
    fun `defaults match the approved model`() {
        val settings = StatusIndicatorSettings()
        assertTrue(settings.enabled)
        assertEquals("[{index}] {name}", settings.template)
        assertEquals(StatusIndicatorTriggers(), settings.triggers)
        assertEquals(StatusIndicatorAnchor.TOP_CENTER, settings.anchor)
        assertEquals(0, settings.offsetXdp)
        assertEquals(0, settings.offsetYdp)
        assertEquals(90, settings.maxWidthPercent)
        assertEquals(14, settings.textSizeSp)
        assertEquals(16, settings.paddingHorizontalDp)
        assertEquals(8, settings.paddingVerticalDp)
        assertNull(settings.backgroundArgb)
        assertNull(settings.textArgb)
        assertEquals(100, settings.opacityPercent)
        assertEquals(24, settings.cornerRadiusDp)
        assertEquals(0, settings.borderWidthDp)
        assertNull(settings.borderArgb)
        assertTrue(settings.shadow)
        assertEquals(2000, settings.durationMs)
        assertTrue(settings.animate)
        assertTrue(settings.showIcon)
        assertTrue(settings.showEventGlyph)
        assertEquals(StatusIndicatorIconGlyph.TERMINAL, settings.iconGlyph)
        assertEquals(StatusIndicatorEventGlyphSet.STANDARD, settings.eventGlyphSet)
        assertTrue(settings.multiline)
    }

    @Test
    fun `sanitized clamps every numeric range and template length`() {
        val low = StatusIndicatorSettings(
            template = "x".repeat(300),
            offsetXdp = 999,
            offsetYdp = -999,
            maxWidthPercent = 1,
            textSizeSp = 1,
            paddingHorizontalDp = 1,
            paddingVerticalDp = 999,
            opacityPercent = 1,
            cornerRadiusDp = -1,
            borderWidthDp = 999,
            durationMs = 1,
        ).sanitized()
        assertEquals(StatusIndicatorLimits.MAX_TEMPLATE_LENGTH, low.template.length)
        assertEquals(StatusIndicatorLimits.MAX_OFFSET_DP, low.offsetXdp)
        assertEquals(StatusIndicatorLimits.MIN_OFFSET_DP, low.offsetYdp)
        assertEquals(StatusIndicatorLimits.MIN_MAX_WIDTH_PERCENT, low.maxWidthPercent)
        assertEquals(StatusIndicatorLimits.MIN_TEXT_SIZE_SP, low.textSizeSp)
        assertEquals(StatusIndicatorLimits.MIN_PADDING_DP, low.paddingHorizontalDp)
        assertEquals(StatusIndicatorLimits.MAX_PADDING_DP, low.paddingVerticalDp)
        assertEquals(StatusIndicatorLimits.MIN_OPACITY_PERCENT, low.opacityPercent)
        assertEquals(StatusIndicatorLimits.MIN_CORNER_RADIUS_DP, low.cornerRadiusDp)
        assertEquals(StatusIndicatorLimits.MAX_BORDER_WIDTH_DP, low.borderWidthDp)
        assertEquals(StatusIndicatorLimits.MIN_DURATION_MS, low.durationMs)

        val high = StatusIndicatorSettings(
            maxWidthPercent = 999,
            textSizeSp = 999,
            paddingHorizontalDp = 999,
            paddingVerticalDp = 999,
            opacityPercent = 999,
            cornerRadiusDp = 999,
            durationMs = 999999,
            offsetXdp = -999,
            offsetYdp = 999,
        ).sanitized()
        assertEquals(StatusIndicatorLimits.MAX_MAX_WIDTH_PERCENT, high.maxWidthPercent)
        assertEquals(StatusIndicatorLimits.MAX_TEXT_SIZE_SP, high.textSizeSp)
        assertEquals(StatusIndicatorLimits.MAX_PADDING_DP, high.paddingHorizontalDp)
        assertEquals(StatusIndicatorLimits.MAX_PADDING_DP, high.paddingVerticalDp)
        assertEquals(StatusIndicatorLimits.MAX_OPACITY_PERCENT, high.opacityPercent)
        assertEquals(StatusIndicatorLimits.MAX_CORNER_RADIUS_DP, high.cornerRadiusDp)
        assertEquals(StatusIndicatorLimits.MAX_DURATION_MS, high.durationMs)
        assertEquals(StatusIndicatorLimits.MIN_OFFSET_DP, high.offsetXdp)
        assertEquals(StatusIndicatorLimits.MAX_OFFSET_DP, high.offsetYdp)
    }

    @Test
    fun `sanitized forces custom colors opaque while keeping null theme colors`() {
        val settings = StatusIndicatorSettings(
            backgroundArgb = 0x00112233,
            textArgb = 0x00445566,
            borderArgb = 0x00778899,
        ).sanitized()
        assertEquals(0xFF112233.toInt(), settings.backgroundArgb)
        assertEquals(0xFF445566.toInt(), settings.textArgb)
        assertEquals(0xFF778899.toInt(), settings.borderArgb)

        val themed = StatusIndicatorSettings().sanitized()
        assertNull(themed.backgroundArgb)
        assertNull(themed.textArgb)
        assertNull(themed.borderArgb)
    }

    @Test
    fun `allows maps each event trigger flag`() {
        val defaults = StatusIndicatorTriggers()
        assertTrue(defaults.allows(StatusIndicatorEvent.SWITCH))
        assertFalse(defaults.allows(StatusIndicatorEvent.CREATED))
        assertFalse(defaults.allows(StatusIndicatorEvent.CLOSED))
        assertTrue(defaults.allows(StatusIndicatorEvent.EXITED))
        assertTrue(defaults.allows(StatusIndicatorEvent.TITLE_CHANGED))
        assertFalse(defaults.allows(StatusIndicatorEvent.BELL))

        val allOff = StatusIndicatorTriggers(
            switch = false,
            created = false,
            closed = false,
            exited = false,
            titleChanged = false,
            bell = false,
        )
        StatusIndicatorEvent.entries.forEach { assertFalse(allOff.allows(it)) }

        val allOn = StatusIndicatorTriggers(
            switch = true,
            created = true,
            closed = true,
            exited = true,
            titleChanged = true,
            bell = true,
        )
        StatusIndicatorEvent.entries.forEach { assertTrue(allOn.allows(it)) }
    }

    @Test
    fun `shouldShowStatusIndicator requires enabled event trigger and no legacy master off`() {
        val settings = StatusIndicatorSettings()
        assertTrue(shouldShowStatusIndicator(StatusIndicatorEvent.SWITCH, settings, legacyDisabled = false))
        assertFalse(shouldShowStatusIndicator(StatusIndicatorEvent.SWITCH, settings, legacyDisabled = true))
        assertFalse(shouldShowStatusIndicator(StatusIndicatorEvent.BELL, settings, legacyDisabled = false))
        assertFalse(
            shouldShowStatusIndicator(
                StatusIndicatorEvent.SWITCH,
                settings.copy(enabled = false),
                legacyDisabled = false,
            ),
        )
        assertTrue(
            shouldShowStatusIndicator(
                StatusIndicatorEvent.BELL,
                settings.copy(triggers = settings.triggers.copy(bell = true)),
                legacyDisabled = false,
            ),
        )
    }
}
