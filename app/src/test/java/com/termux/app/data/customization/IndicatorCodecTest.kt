package com.termux.app.data.customization

import com.termux.app.domain.customization.indicator.IndicatorAnchor
import com.termux.app.domain.customization.indicator.IndicatorSettings
import com.termux.app.domain.customization.indicator.IndicatorTriggers
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class IndicatorCodecTest {

    @Test
    fun `missing or malformed json falls back to defaults`() {
        assertEquals(IndicatorSettings(), IndicatorCodec.decode(null))
        assertEquals(IndicatorSettings(), IndicatorCodec.decode("not-json"))
        assertEquals(IndicatorSettings(), IndicatorCodec.decode("{}"))
    }

    @Test
    fun `encode and decode roundtrip every field`() {
        val settings = IndicatorSettings(
            enabled = false,
            template = "{name}: {title}",
            triggers = IndicatorTriggers(
                switch = false,
                created = true,
                closed = true,
                exited = false,
                titleChanged = false,
                bell = true,
            ),
            anchor = IndicatorAnchor.BOTTOM_END,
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
            multiline = false,
        )
        assertEquals(settings, IndicatorCodec.decode(IndicatorCodec.encode(settings)))
    }

    @Test
    fun `decode clamps invalid ranges and forces opaque colors`() {
        val decoded = IndicatorCodec.decode(
            """{"opacity_percent":999,"duration_ms":1,"background_argb":255,"anchor":"nope"}""",
        )
        assertEquals(100, decoded.opacityPercent)
        assertEquals(500, decoded.durationMs)
        assertEquals(0xFF0000FF.toInt(), decoded.backgroundArgb)
        assertEquals(IndicatorAnchor.TOP_CENTER, decoded.anchor)
    }
}
