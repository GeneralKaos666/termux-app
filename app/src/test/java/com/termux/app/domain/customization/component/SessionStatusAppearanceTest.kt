package com.termux.app.domain.customization.component

import com.termux.app.domain.sessions.SessionStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionStatusAppearanceTest {

    @Test
    fun `default glyphs distinguish every session status`() {
        assertEquals(SessionStatusGlyph.RING, defaultSessionStatusGlyph(SessionStatus.IDLE))
        assertEquals(SessionStatusGlyph.DOT, defaultSessionStatusGlyph(SessionStatus.BUSY))
        assertEquals(SessionStatusGlyph.RING_DOT, defaultSessionStatusGlyph(SessionStatus.UNSEEN))
        assertEquals(SessionStatusGlyph.CHECK, defaultSessionStatusGlyph(SessionStatus.EXITED_SUCCESS))
        assertEquals(SessionStatusGlyph.CROSS, defaultSessionStatusGlyph(SessionStatus.EXITED_ERROR))
    }

    @Test
    fun `resolver falls back to theme colour and default glyph`() {
        val resolved = resolveSessionStatusIcon(
            status = SessionStatus.BUSY,
            customization = SessionStatusCustomization(),
            defaultColor = 0xFF112233.toInt(),
        )
        assertEquals(SessionStatusGlyph.DOT, resolved.glyph)
        assertEquals(0xFF112233.toInt(), resolved.color)
    }

    @Test
    fun `resolver applies per-status glyph and colour overrides`() {
        val resolved = resolveSessionStatusIcon(
            status = SessionStatus.EXITED_ERROR,
            customization = SessionStatusCustomization(
                error = SessionStatusAppearance(SessionStatusGlyph.SPARKLE, 0x00123456),
            ),
            defaultColor = 0xFF000000.toInt(),
        )
        assertEquals(SessionStatusGlyph.SPARKLE, resolved.glyph)
        assertEquals(0xFF123456.toInt(), resolved.color)
    }

    @Test
    fun `unseen override does not leak into busy`() {
        val customization = SessionStatusCustomization(
            unseen = SessionStatusAppearance(SessionStatusGlyph.BELL, 0xFFAA0000.toInt()),
        )
        val busy = resolveSessionStatusIcon(SessionStatus.BUSY, customization, 0xFF00AA00.toInt())
        val unseen = resolveSessionStatusIcon(SessionStatus.UNSEEN, customization, 0xFF00AA00.toInt())
        assertEquals(SessionStatusGlyph.DOT, busy.glyph)
        assertEquals(0xFF00AA00.toInt(), busy.color)
        assertEquals(SessionStatusGlyph.BELL, unseen.glyph)
        assertEquals(0xFFAA0000.toInt(), unseen.color)
    }
}
