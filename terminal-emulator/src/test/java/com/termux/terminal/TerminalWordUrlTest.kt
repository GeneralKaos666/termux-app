package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pins tapped word extraction for URLs and wrapped lines: the word must include URL punctuation,
 * cross soft-wrapped rows without gaining a space, and answer for a wide glyph's continuation cell.
 */
class TerminalWordUrlTest {

    private fun TerminalEmulator.feed(text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        append(bytes, bytes.size)
    }

    private fun emulator(columns: Int = 80) =
        TerminalEmulator(FakeTerminalOutput(), columns, 4, 10, 20, 100, null)

    @Test
    fun queryStringUrlIsReturnedWhole() {
        val emu = emulator()
        val url = "https://example.com/p?q=1&x=2"
        emu.feed(url)

        assertEquals(url, emu.screen.getWordAtLocation(10, 0))
    }

    @Test
    fun softWrappedUrlIsReturnedWhole() {
        val emu = emulator(columns = 12)
        val url = "https://example.com/very/long/path?q=1"
        emu.feed(url)

        // Row 0 holds "https://exam", row 1 starts with "ple.com/very".
        assertEquals(url, emu.screen.getWordAtLocation(2, 1))
    }

    @Test
    fun tappingWideGlyphContinuationSelectsCluster() {
        val emu = emulator()
        emu.feed("中")

        assertEquals("中", emu.screen.getWordAtLocation(1, 0))
    }
}
