package com.termux.app.domain.customization.indicator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IndicatorSettingsTest {
    @Test
    fun `defaults match the approved model`() {
        val settings = IndicatorSettings()
        assertTrue(settings.enabled)
        assertEquals("[{index}] {name}", settings.template)
        assertEquals(IndicatorTriggers(), settings.triggers)
        assertEquals(IndicatorAnchor.TOP_CENTER, settings.anchor)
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
        assertTrue(settings.multiline)
    }

    @Test
    fun `sanitized clamps every numeric range and template length`() {
        val low = IndicatorSettings(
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
        assertEquals(IndicatorLimits.MAX_TEMPLATE_LENGTH, low.template.length)
        assertEquals(IndicatorLimits.MAX_OFFSET_DP, low.offsetXdp)
        assertEquals(IndicatorLimits.MIN_OFFSET_DP, low.offsetYdp)
        assertEquals(IndicatorLimits.MIN_MAX_WIDTH_PERCENT, low.maxWidthPercent)
        assertEquals(IndicatorLimits.MIN_TEXT_SIZE_SP, low.textSizeSp)
        assertEquals(IndicatorLimits.MIN_PADDING_DP, low.paddingHorizontalDp)
        assertEquals(IndicatorLimits.MAX_PADDING_DP, low.paddingVerticalDp)
        assertEquals(IndicatorLimits.MIN_OPACITY_PERCENT, low.opacityPercent)
        assertEquals(IndicatorLimits.MIN_CORNER_RADIUS_DP, low.cornerRadiusDp)
        assertEquals(IndicatorLimits.MAX_BORDER_WIDTH_DP, low.borderWidthDp)
        assertEquals(IndicatorLimits.MIN_DURATION_MS, low.durationMs)

        val high = IndicatorSettings(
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
        assertEquals(IndicatorLimits.MAX_MAX_WIDTH_PERCENT, high.maxWidthPercent)
        assertEquals(IndicatorLimits.MAX_TEXT_SIZE_SP, high.textSizeSp)
        assertEquals(IndicatorLimits.MAX_PADDING_DP, high.paddingHorizontalDp)
        assertEquals(IndicatorLimits.MAX_PADDING_DP, high.paddingVerticalDp)
        assertEquals(IndicatorLimits.MAX_OPACITY_PERCENT, high.opacityPercent)
        assertEquals(IndicatorLimits.MAX_CORNER_RADIUS_DP, high.cornerRadiusDp)
        assertEquals(IndicatorLimits.MAX_DURATION_MS, high.durationMs)
        assertEquals(IndicatorLimits.MIN_OFFSET_DP, high.offsetXdp)
        assertEquals(IndicatorLimits.MAX_OFFSET_DP, high.offsetYdp)
    }

    @Test
    fun `sanitized forces custom colors opaque while keeping null theme colors`() {
        val settings = IndicatorSettings(
            backgroundArgb = 0x00112233,
            textArgb = 0x00445566,
            borderArgb = 0x00778899,
        ).sanitized()
        assertEquals(0xFF112233.toInt(), settings.backgroundArgb)
        assertEquals(0xFF445566.toInt(), settings.textArgb)
        assertEquals(0xFF778899.toInt(), settings.borderArgb)

        val themed = IndicatorSettings().sanitized()
        assertNull(themed.backgroundArgb)
        assertNull(themed.textArgb)
        assertNull(themed.borderArgb)
    }

    @Test
    fun `allows maps each event trigger flag`() {
        val defaults = IndicatorTriggers()
        assertTrue(defaults.allows(IndicatorEvent.SWITCH))
        assertFalse(defaults.allows(IndicatorEvent.CREATED))
        assertFalse(defaults.allows(IndicatorEvent.CLOSED))
        assertTrue(defaults.allows(IndicatorEvent.EXITED))
        assertTrue(defaults.allows(IndicatorEvent.TITLE_CHANGED))
        assertFalse(defaults.allows(IndicatorEvent.BELL))

        val allOff = IndicatorTriggers(
            switch = false,
            created = false,
            closed = false,
            exited = false,
            titleChanged = false,
            bell = false,
        )
        IndicatorEvent.entries.forEach { assertFalse(allOff.allows(it)) }

        val allOn = IndicatorTriggers(
            switch = true,
            created = true,
            closed = true,
            exited = true,
            titleChanged = true,
            bell = true,
        )
        IndicatorEvent.entries.forEach { assertTrue(allOn.allows(it)) }
    }

    @Test
    fun `shouldShowIndicator requires enabled event trigger and no legacy master off`() {
        val settings = IndicatorSettings()
        assertTrue(shouldShowIndicator(IndicatorEvent.SWITCH, settings, legacyDisabled = false))
        assertFalse(shouldShowIndicator(IndicatorEvent.SWITCH, settings, legacyDisabled = true))
        assertFalse(shouldShowIndicator(IndicatorEvent.BELL, settings, legacyDisabled = false))
        assertFalse(
            shouldShowIndicator(
                IndicatorEvent.SWITCH,
                settings.copy(enabled = false),
                legacyDisabled = false,
            ),
        )
        assertTrue(
            shouldShowIndicator(
                IndicatorEvent.BELL,
                settings.copy(triggers = settings.triggers.copy(bell = true)),
                legacyDisabled = false,
            ),
        )
    }
}
