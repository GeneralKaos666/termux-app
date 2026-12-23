package com.termux.app.data.customization

import com.termux.app.domain.customization.statusindicator.StatusIndicatorAnchor
import com.termux.app.domain.customization.statusindicator.StatusIndicatorEventGlyphSet
import com.termux.app.domain.customization.statusindicator.StatusIndicatorIconGlyph
import com.termux.app.domain.customization.statusindicator.StatusIndicatorSettings
import com.termux.app.domain.customization.statusindicator.StatusIndicatorTriggers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class StatusIndicatorCodecTest {

    @Test
    fun `missing or malformed json falls back to defaults`() {
        assertEquals(StatusIndicatorSettings(), StatusIndicatorCodec.decode(null))
        assertEquals(StatusIndicatorSettings(), StatusIndicatorCodec.decode("not-json"))
        assertEquals(StatusIndicatorSettings(), StatusIndicatorCodec.decode("{}"))
    }

    @Test
    fun `encoded settings include default glyph choices`() {
        val encoded = StatusIndicatorCodec.encode(StatusIndicatorSettings())
        assertTrue(encoded.contains("\"icon_glyph\":\"terminal\""))
        assertTrue(encoded.contains("\"event_glyph_set\":\"standard\""))
    }

    @Test
    fun `encode and decode roundtrip every field`() {
        val settings = StatusIndicatorSettings(
            enabled = false,
            template = "{name}: {title}",
            triggers = StatusIndicatorTriggers(
                switch = false,
                created = true,
                closed = true,
                exited = false,
                titleChanged = false,
                bell = true,
            ),
            anchor = StatusIndicatorAnchor.BOTTOM_END,
            offsetXdp = -12,
            offsetYdp = 34,
            maxWidthPercent = 75,
            textSizeSp = 18,
            paddingHorizontalDp = 20,
            paddingVerticalDp = 12,
            backgroundArgb = 0xFF112233.toInt(),
            textArgb = 0xFFAABBCC.toInt(),
            opacityPercent = 70,
            cornerRadiusDp = 10,
            borderWidthDp = 2,
            borderArgb = 0xFF445566.toInt(),
            shadow = false,
            durationMs = 3500,
            animate = false,
            showIcon = false,
            showEventGlyph = false,
            iconGlyph = StatusIndicatorIconGlyph.SPARKLE,
            eventGlyphSet = StatusIndicatorEventGlyphSet.ALTERNATE,
            multiline = false,
        )
        assertEquals(settings, StatusIndicatorCodec.decode(StatusIndicatorCodec.encode(settings)))
    }

    @Test
    fun `unknown glyph choices decode to defaults`() {
        val decoded = StatusIndicatorCodec.decode(
            """{"icon_glyph":"nope","event_glyph_set":"nope"}""",
        )
        assertEquals(StatusIndicatorIconGlyph.TERMINAL, decoded.iconGlyph)
        assertEquals(StatusIndicatorEventGlyphSet.STANDARD, decoded.eventGlyphSet)
    }

    @Test
    fun `decode clamps invalid ranges and forces opaque colors`() {
        val decoded = StatusIndicatorCodec.decode(
            """{"opacity_percent":999,"duration_ms":1,"background_argb":255,"anchor":"nope"}""",
        )
        assertEquals(100, decoded.opacityPercent)
        assertEquals(500, decoded.durationMs)
        assertEquals(0xFF0000FF.toInt(), decoded.backgroundArgb)
        assertEquals(StatusIndicatorAnchor.TOP_CENTER, decoded.anchor)
    }
}
