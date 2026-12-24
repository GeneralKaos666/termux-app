package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        assertEquals(packed.length, row.spaceUsed)
        // The per-column arrays stay column indexed.
        assertEquals(10, row.styles.size)
        // The per-column arrays stay column indexed (checked by size above); styling itself is
        // pinned by `stylesAreColumnIndexed`.
        assertEquals(row.styles.size, row.linkIds.size)
    }

    @Test
    fun stylesAreColumnIndexed() {
        val emu = emulator()
        emu.feed("\u001B[1ma\u001B[0mb")

        val row = emu.screen.snapshotRow(0)
        // Column 0 is bold, column 1 is not: a packed row must not shift the style array.
        assertTrue(row.styles[0] != row.styles[1])
    }

    @Test
    fun wordSelectionKeepsTheClusterIntact() {
        val emu = emulator()
        emu.feed("e\u0301x")

        // The combining mark continues the 'e' cluster, so a tap on 'x' (column 1) walks back over
        // the whole cluster and returns it with the word, not a bare 'x'.
        assertEquals("e\u0301x", emu.screen.getWordAtLocation(1, 0))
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

    @Test
    fun snapshotWidthsMatchEngineWidthsForAstralSymbol() {
        val emu = emulator()
        val symbol = String(Character.toChars(0x1F100))
        emu.feed(symbol + "a")

        val row = emu.screen.snapshotRow(0)
        val packed = String(row.text, 0, row.spaceUsed)
        assertTrue("packed row must keep the symbol and the following cell", packed.startsWith(symbol + "a"))
        assertEquals("engine reports U+1F100 as two columns", 2, GraphemeClusters.clusterWidth(row.text, 0, row.spaceUsed))

        var columns = 0
        var index = 0
        while (columns < 10) {
            assertTrue("column $columns must read inside the packed text", index < row.spaceUsed)
            columns += GraphemeClusters.clusterWidth(row.text, index, row.spaceUsed).coerceAtLeast(1)
            index = GraphemeClusters.clusterEnd(row.text, index, row.spaceUsed)
        }
        assertEquals(10, columns)
        assertTrue("the walk must not read past spaceUsed", index <= row.spaceUsed)
    }

    @Test
    fun shortRowPadsByColumnsNotChars() {
        val emu = emulator(columns = 5)
        // Five columns in ten chars: each combining cluster takes one column but two chars, and
        // the ZWJ family (man + ZWJ + woman) takes two columns and five chars.
        emu.feed("e\u0301 e\u0301\uD83D\uDC68\u200D\uD83D\uDC69")
        // Push the line into the transcript, then widen: the stored row keeps its five cells while
        // the screen has twenty columns, which is the short row `snapshotRow` must pad by columns.
        emu.feed("\r\n\r\n\r\n\r\n\r\n")
        emu.resize(20, 4, 10, 20)
        val row = emu.screen.snapshotRow(-emu.screen.activeTranscriptRows)
        // Walk like the renderer: a column per cluster width, a char index per cluster.
        var column = 0
        var index = 0
        while (column < 20) {
            assertTrue("column $column must read inside the packed text", index < row.spaceUsed)
            column += GraphemeClusters.clusterWidth(row.text, index, row.spaceUsed).coerceAtLeast(1)
            index = GraphemeClusters.clusterEnd(row.text, index, row.spaceUsed)
        }
        assertEquals("the packed row covers exactly the column count", 20, column)
    }
}
