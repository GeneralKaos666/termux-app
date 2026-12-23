package com.termux.app.ui.statusindicator

import com.termux.app.domain.customization.statusindicator.StatusIndicatorEvent
import com.termux.app.domain.customization.statusindicator.StatusIndicatorEventGlyphSet
import com.termux.app.domain.customization.statusindicator.StatusIndicatorIconGlyph
import com.termux.app.ui.ShellIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

class StatusIndicatorGlyphTest {

    @Test
    fun `every icon glyph choice maps to a distinct vector`() {
        val names = StatusIndicatorIconGlyph.entries.map { StatusIndicatorGlyphs.forIcon(it).name }
        assertEquals(StatusIndicatorIconGlyph.entries.size, names.toSet().size)
    }

    @Test
    fun `bell glyphs share the canonical shell vector`() {
        assertSame(ShellIcons.Bell, StatusIndicatorGlyphs.forIcon(StatusIndicatorIconGlyph.BELL))
        assertSame(
            ShellIcons.Bell,
            StatusIndicatorGlyphs.forEvent(StatusIndicatorEvent.BELL, StatusIndicatorEventGlyphSet.STANDARD),
        )
    }

    @Test
    fun `alternate event glyph set changes every event glyph`() {
        StatusIndicatorEvent.entries.forEach { event ->
            assertNotEquals(
                StatusIndicatorGlyphs.forEvent(event, StatusIndicatorEventGlyphSet.STANDARD).name,
                StatusIndicatorGlyphs.forEvent(event, StatusIndicatorEventGlyphSet.ALTERNATE).name,
            )
        }
    }
}
