package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the facade search contract: engine matches mapped one-to-one with absolute rows and
 * end-exclusive columns, across scrollback and soft-wrapped lines.
 */
class SearchTest {

    private fun emulator(columns: Int = 20, rows: Int = 6) =
        TerminalEmulator(FakeTerminalOutput(), columns, rows, 10, 20, 200, null)

    private fun TerminalEmulator.feed(text: String) {
        val bytes = text.toByteArray()
        append(bytes, bytes.size)
    }

    @Test
    fun findsTextWithCaseOptions() {
        val emu = emulator()
        emu.feed("abc ABC")

        val caseInsensitive = emu.screen.search("abc", ignoreCase = true, useRegex = false, wholeWord = false)
        assertEquals(2, caseInsensitive.size)
        assertEquals(SearchMatch(0, 0, 0, 3), caseInsensitive[0])
        assertEquals(SearchMatch(0, 4, 0, 7), caseInsensitive[1])

        val caseSensitive = emu.screen.search("abc", ignoreCase = false, useRegex = false, wholeWord = false)
        assertEquals(1, caseSensitive.size)
        assertEquals(0, caseSensitive[0].startCol)
    }

    @Test
    fun supportsRegexAndWholeWord() {
        val emu = emulator(columns = 30)
        emu.feed("abc axc concatenate cat")

        val regex = emu.screen.search("a.c", ignoreCase = false, useRegex = true, wholeWord = false)
        assertEquals(2, regex.size)

        val wholeWord = emu.screen.search("cat", ignoreCase = false, useRegex = false, wholeWord = true)
        assertEquals(1, wholeWord.size)
        assertEquals(SearchMatch(0, 20, 0, 23), wholeWord.single())
    }

    @Test
    fun wrappedMatchSpansTwoRows() {
        val emu = emulator(columns = 10, rows = 4)
        emu.feed("abcdefghijklmno")

        val match = emu.screen.search("abcdefghijklmno", ignoreCase = false, useRegex = false, wholeWord = false)
            .single()
        assertEquals(0, match.startRow)
        assertEquals(0, match.startCol)
        assertEquals(1, match.endRow)
        assertEquals(5, match.endCol)
    }

    @Test
    fun findsTextInScrollbackAtItsAbsoluteRow() {
        val emu = emulator(columns = 20, rows = 4)
        emu.feed((1..10).joinToString("\r\n") { "line $it" } + "\r\n")
        emu.feed("needle\r\n")
        emu.feed((1..40).joinToString("\r\n") { "line $it" } + "\r\n")

        val match = emu.screen.search("needle", ignoreCase = false, useRegex = false, wholeWord = false).single()
        assertEquals("needle is the 11th absolute line", 10, match.startRow)
        assertTrue(match.startRow < emu.screen.activeTranscriptRows)
    }

    @Test
    fun emptyOrInvalidQueriesReturnNothing() {
        val emu = emulator()
        emu.feed("abc")
        assertTrue(emu.screen.search("", true, false, false).isEmpty())
        assertTrue(emu.screen.search("(", true, true, false).isEmpty())
    }

    @Test
    fun validatesRegexPatterns() {
        val emu = emulator()
        assertNull(emu.screen.validateSearchRegex("a.*"))
        assertNotNull(emu.screen.validateSearchRegex("("))
    }
}
