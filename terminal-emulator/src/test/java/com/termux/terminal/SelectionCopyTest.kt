package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Copy contract matching the old engine: inclusive end column, trailing spaces trimmed, soft
 * wraps joined, hard newlines kept, wide glyphs emitted once, transcript bounds clamped.
 */
class SelectionCopyTest {

    private fun emulator(columns: Int = 10, rows: Int = 4) =
        TerminalEmulator(FakeTerminalOutput(), columns, rows, 10, 20, 100, null)

    private fun TerminalEmulator.feed(text: String) {
        val bytes = text.toByteArray()
        append(bytes, bytes.size)
    }

    @Test
    fun endColumnIsInclusive() {
        val emu = emulator()
        emu.feed("abc")
        assertEquals("a", emu.screen.getSelectedText(0, 0, 0, 0))
        assertEquals("abc", emu.screen.getSelectedText(0, 0, 2, 0))
    }

    @Test
    fun columnCountAsStartCopiesNothing() {
        val emu = emulator()
        emu.feed("abc")
        assertEquals("", emu.screen.getSelectedText(10, 0, 10, 0))
    }

    @Test
    fun trailingSpacesAreTrimmed() {
        val emu = emulator()
        emu.feed("ab")
        assertEquals("ab", emu.screen.getSelectedText(0, 0, 9, 0))
    }

    @Test
    fun softWrappedTokenCopiesWithoutANewline() {
        val emu = emulator(columns = 10, rows = 4)
        emu.feed("abcdefghijklmno")
        assertEquals("abcdefghijklmno", emu.screen.getSelectedText(0, 0, 9, 1))
    }

    @Test
    fun joinedFlagKeepsTheWrapNewline() {
        val emu = emulator(columns = 10, rows = 4)
        emu.feed("abcdefghijklmno")
        assertEquals("abcdefghij\nklmno", emu.screen.getSelectedText(0, 0, 9, 1, false))
    }

    @Test
    fun hardNewlineSurvives() {
        val emu = emulator()
        emu.feed("ab\r\ncd")
        assertEquals("ab\ncd", emu.screen.getSelectedText(0, 0, 9, 1))
    }

    @Test
    fun fullLinesJoinOnlyWhenRequested() {
        val emu = emulator(columns = 10, rows = 4)
        emu.feed("0123456789\r\nnext")
        assertEquals("0123456789\nnext", emu.screen.getSelectedText(0, 0, 9, 1, true, false))
        assertEquals("0123456789next", emu.screen.getSelectedText(0, 0, 9, 1, true, true))
    }

    @Test
    fun wideGlyphIsCopiedOnce() {
        val emu = emulator()
        emu.feed("\u4e2Da")
        assertEquals("\u4e2D", emu.screen.getSelectedText(0, 0, 0, 0))
    }

    @Test
    fun selectionStartingOnWideContinuationReturnsTheGlyph() {
        val emu = emulator()
        emu.feed("\u4e2Da")
        assertEquals("\u4e2D", emu.screen.getSelectedText(1, 0, 1, 0))
        assertEquals("\u4e2D", emu.screen.getSelectedText(0, 0, 0, 0))
        assertEquals("\u4e2Da", emu.screen.getSelectedText(1, 0, 2, 0))
    }

    @Test
    fun multiRowSelectionBoundsEachRow() {
        val emu = emulator()
        emu.feed("ABCDE\r\nFGHIJ")
        assertEquals("ABCDE\nFGHIJ", emu.screen.getSelectedText(0, 0, 9, 1))
        assertEquals("CDEFGHIJ\nKLMNO", emulator(columns = 10).apply { feed("ABCDEFGHIJ\r\nKLMNOP") }.screen.getSelectedText(2, 0, 4, 1))
    }

    @Test
    fun scrollbackWrappedRowsCopyAsOneToken() {
        val emu = emulator(columns = 10, rows = 4)
        emu.feed("abcdefghijklmno\r\n")
        emu.feed((1..20).joinToString("\r\n") { "line $it" } + "\r\n")
        val match = emu.screen.search("abcdefghijklmno", false, false, false).single()
        val transcript = emu.screen.activeTranscriptRows
        val start = match.startRow - transcript
        assertEquals("abcdefghijklmno", emu.screen.getSelectedText(0, start, 9, start + 1))
    }

    @Test
    fun fullWidthRowEndingInAWideGlyphJoins() {
        val emu = emulator(columns = 10, rows = 4)
        emu.feed("12345678\u4e2D\r\nnext")
        assertEquals("12345678\u4e2Dnext", emu.screen.getSelectedText(0, 0, 9, 1, true, true))
    }

    @Test
    fun emojiClusterIsCopiedOnce() {
        val emu = emulator()
        emu.feed("\uD83D\uDE00a")
        assertEquals("\uD83D\uDE00", emu.screen.getSelectedText(0, 0, 0, 0))
    }

    @Test
    fun transcriptHelpersHandleScrollbackWraps() {
        val emu = emulator(columns = 10, rows = 4)
        emu.feed("abcdefghijklmno\r\n")
        emu.feed((1..20).joinToString("\r\n") { "line $it" } + "\r\n")
        assertTrue(emu.screen.getTranscriptTextWithoutJoinedLines().contains("abcdefghij\nklmno"))
        assertTrue(emu.screen.getTranscriptTextWithFullLinesJoined().contains("abcdefghijklmno"))
    }

    @Test
    fun transcriptBoundsClamp() {
        val emu = emulator(columns = 10, rows = 4)
        emu.feed((1..20).joinToString("\r\n") { "line $it" })
        val text = emu.screen.getSelectedText(0, -1000, 9, 1000)
        assertTrue(text.isNotEmpty())
        assertTrue(text.contains("line 20"))
    }

    @Test
    fun transcriptHelpersRespectJoinModes() {
        val emu = emulator(columns = 10, rows = 4)
        emu.feed("abcdefghijklmno")

        assertEquals("abcdefghij\nklmno", emu.screen.getTranscriptTextWithoutJoinedLines())
        assertEquals("abcdefghijklmno", emu.screen.getTranscriptTextWithFullLinesJoined())
        assertEquals("abcdefghijklmno", emu.screen.transcriptText)
    }

    @Test
    fun fullLinesJoinedAlsoJoinsAFullRow() {
        val emu = emulator(columns = 10, rows = 4)
        emu.feed("0123456789\r\nnext")

        assertEquals("0123456789\nnext", emu.screen.transcriptText)
        assertEquals("0123456789next", emu.screen.getTranscriptTextWithFullLinesJoined())
    }

    @Test
    fun selectAllMatchesTheOldIntent() {
        val emu = emulator(columns = 10, rows = 4)
        emu.feed("abcdefghijklmno")
        assertEquals(
            "abcdefghijklmno",
            emu.screen.getSelectedText(0, -emu.screen.activeTranscriptRows, 10, emu.screen.activeRows - 1),
        )
    }
}
