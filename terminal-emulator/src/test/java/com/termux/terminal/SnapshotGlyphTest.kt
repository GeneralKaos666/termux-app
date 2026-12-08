package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The render row hands `:terminal-view` a packed char array: every grapheme cluster is contiguous
 * with its continuation code points, so the renderer can walk the row with
 * [GraphemeClusters.clusterEnd] and [GraphemeClusters.clusterWidth]. The per-column arrays stay
 * indexed by column.
 */
class SnapshotGlyphTest {

    private fun TerminalEmulator.feed(text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        append(bytes, bytes.size)
    }

    private fun emulator(columns: Int = 10) =
        TerminalEmulator(FakeTerminalOutput(), columns, 4, 10, 20, 100, null)

    @Test
    fun snapshotRowPacksClustersAndReportsCharsUsed() {
        val emu = emulator()
        val glyphs = "e\u0301😀a👨‍👩"
        emu.feed(glyphs)

        val row = emu.screen.snapshotRow(0)
        // The row is 10 columns: the glyphs cover 6 of them (the combining mark takes none, both
        // emoji take two), and the engine pads the rest with space cells.
        val packed = glyphs + " ".repeat(4)
        assertEquals(packed, String(row.text, 0, row.spaceUsed))
        // The packed length is what the renderer must walk, not the column count: one cluster can
        // carry several chars and a wide glyph's spacer must not take one.
        assertEquals(14, row.spaceUsed)
        // The per-column arrays stay column indexed.
        assertEquals(10, row.styles.size)
        assertEquals(row.styles[0], row.styles[1])
    }

    @Test
    fun wordSelectionUsesPackedCoordinates() {
        val emu = emulator()
        emu.feed("中 x y")

        // 中 covers columns 0-1, so column 3 addresses 'x', not the packed char at index 3.
        assertEquals("x", emu.screen.getWordAtLocation(3, 0))
        assertEquals("y", emu.screen.getWordAtLocation(5, 0))
        assertEquals("中", emu.screen.getWordAtLocation(0, 0))
    }
}
