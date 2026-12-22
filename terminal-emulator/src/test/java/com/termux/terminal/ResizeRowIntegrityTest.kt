package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Column reflow must keep the cursor on its own row. When the cursor sits on a trailing blank
 * row below the content, a narrower width can wrap the content into enough rows to reach the
 * cursor row; the shell's next prompt would then overwrite the last output row.
 */
class ResizeRowIntegrityTest {

    private fun feed(emu: TerminalEmulator, text: String) {
        val bytes = text.toByteArray()
        emu.append(bytes, bytes.size)
    }

    private fun rowText(emu: TerminalEmulator, row: Int): String =
        String(emu.screen.snapshotRow(row).text).trimEnd()

    @Test
    fun `column shrink keeps trailing blank cursor row after wrapped content`() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 10, 3, 10, 20, 1000, null)
        feed(emu, "aaaaaaaaaa\r\nbbb\r\n")
        assertEquals(2, emu.cursorRow)

        emu.resize(5, 3, 10, 20)

        assertEquals("cursor must stay on the trailing blank row", 2, emu.cursorRow)
        assertEquals("cursor row must be blank", "", rowText(emu, 2))
        assertTrue(
            "the last content row must survive",
            emu.screen.getTranscriptTextWithFullLinesJoined().contains("bbb"),
        )

        feed(emu, "ccc\r\n")

        val transcript = emu.screen.getTranscriptTextWithFullLinesJoined()
        assertTrue("old content must not be overwritten: $transcript", transcript.contains("bbb"))
        assertTrue("new content lands after it: $transcript", transcript.contains("ccc"))
    }

    @Test
    fun `row resize preserves a pending wrap at the right margin`() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 10, 4, 10, 20, 1000, null)
        feed(emu, "0123456789")

        emu.resize(10, 3, 10, 20)
        emu.resize(10, 4, 10, 20)
        feed(emu, "X")

        val transcript = emu.screen.getTranscriptTextWithFullLinesJoined()
        assertTrue("the last margin cell must not be overwritten: $transcript", transcript.contains("0123456789X"))
    }

    @Test
    fun `column shrink preserves a pending wrap at the right margin`() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 10, 4, 10, 20, 1000, null)
        feed(emu, "0123456789")

        emu.resize(5, 4, 10, 20)
        feed(emu, "X")

        val transcript = emu.screen.getTranscriptTextWithFullLinesJoined()
        assertTrue("the reflowed line must not lose its last cell: $transcript", transcript.contains("0123456789X"))
    }

    @Test
    fun `column reflow keeps the next output row after cursor-row collision`() {
        val emu = TerminalEmulator(FakeTerminalOutput(), 60, 19, 10, 20, 10_000, null)
        fun line(token: String, pad: Int) = feed(emu, token + "a".repeat(pad) + "\r\n")

        feed(emu, "\r\n")
        line("T0Z", 25)
        line("T1Z", 8)
        line("T2Z", 25)
        feed(emu, "\r\n")
        emu.resize(63, 19, 10, 20)
        feed(emu, "\r\n\r\n")
        line("T3Z", 5)
        emu.resize(21, 19, 10, 20)
        feed(emu, "\r\n")
        line("T4Z", 11)
        emu.resize(60, 19, 10, 20)
        feed(emu, "\r\n")
        line("T5Z", 12)
        line("T6Z", 18)
        feed(emu, "\r\n\r\n\r\n")
        line("T7Z", 5)
        feed(emu, "\r\n")
        line("T8Z", 9)

        emu.resize(62, 19, 10, 20)
        emu.resize(21, 19, 10, 20)

        assertEquals("cursor must still be on its blank row", 18, emu.cursorRow)
        assertEquals("cursor row must be blank", "", rowText(emu, 18))

        line("T9Z", 15)

        val transcript = emu.screen.getTranscriptTextWithFullLinesJoined()
        for (token in listOf("T0Z", "T1Z", "T2Z", "T3Z", "T4Z", "T5Z", "T6Z", "T7Z", "T8Z", "T9Z")) {
            assertTrue("missing $token after reflow:\n$transcript", transcript.contains(token))
        }
    }
}
