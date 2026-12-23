package com.termux.app.domain.keys

import com.termux.shared.termux.extrakeys.ExtraKeysConstants
import com.termux.shared.termux.extrakeys.ExtraKeysInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * The chrome keys of the default second page (`PASTE`, `KEYBOARD`, `SCROLL`, `SETTINGS`) are drawn
 * by the shared key grid from the display map, so each must map to an icon glyph. A missing entry
 * falls back to the bare key name, which wraps inside a key ("SETTIN GS") instead of showing an
 * icon.
 */
class ExtraKeyDisplayTest {

    private val chromeKeys = listOf("PASTE", "KEYBOARD", "SCROLL", "SETTINGS")

    @Test
    fun `every chrome key maps to a single glyph`() {
        val display = ExtraKeysConstants.EXTRA_KEY_DISPLAY_MAPS.DEFAULT_CHAR_DISPLAY
        for (key in chromeKeys) {
            val glyph = requireNotNull(display[key]) { "$key has no display glyph" }
            assertNotEquals("$key has no display glyph", key, glyph)
            assertEquals("$key should map to one character", 1, glyph.codePointCount(0, glyph.length))
        }
    }

    @Test
    fun `settings maps to the gear glyph`() {
        assertEquals(
            "\u2699",
            ExtraKeysConstants.EXTRA_KEY_DISPLAY_MAPS.DEFAULT_CHAR_DISPLAY["SETTINGS"],
        )
    }

    @Test
    fun `symbols set includes extended stock unicode glyphs`() {
        val symbols = ExtraKeysInfo.getCharDisplayMapForStyle("symbols")
        assertEquals("\u21E7", symbols["SHIFT"])
        assertEquals("\u2318", symbols["META"])
        assertEquals("\u2423", symbols["SPACE"])
        assertEquals("\u2630", symbols["MENU"])
        assertEquals("\u2302", symbols["HOME"])
        assertEquals("\u21DE", symbols["PGUP"])
        assertEquals("\u21DF", symbols["PGDN"])
    }

    @Test
    fun `triangles set uses triangle arrows with extended glyphs`() {
        val triangles = ExtraKeysInfo.getCharDisplayMapForStyle("triangles")
        assertEquals("\u25C0", triangles["LEFT"])
        assertEquals("\u25B6", triangles["RIGHT"])
        assertEquals("\u25B2", triangles["UP"])
        assertEquals("\u25BC", triangles["DOWN"])
        assertEquals("\u21E7", triangles["SHIFT"])
    }
}
