package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Partial top-anchored scroll regions drop rows without the engine putting them into
 * scrollback. Multi-row scrollUp (`CSI 2S`, used by nala) must recover every dropped row, not
 * just the first, or resizing the terminal later reveals a transcript with holes.
 */
class PartialScrollRegionScrollbackTest {

    private fun feed(emu: TerminalEmulator, text: String) {
        val bytes = text.toByteArray()
        emu.append(bytes, bytes.size)
    }

    private fun assertRowsRecoveredFor(count: Int, split: Int = -1) {
        val emu = TerminalEmulator(FakeTerminalOutput(), 20, 5, 10, 20, 100, null)
        val text = "r0\r\nr1\r\nr2\r\nr3\r\nr4\u001b[1;4r\u001b[1;1H\u001b[${count}S"
        if (split < 0) {
            feed(emu, text)
        } else {
            feed(emu, text.substring(0, split))
            feed(emu, text.substring(split))
        }
        assertEquals("all $count dropped rows must enter scrollback", count, emu.screen.activeTranscriptRows)
        val transcript = emu.screen.getTranscriptTextWithFullLinesJoined()
        var previous = -1
        for (i in 0 until count) {
            val index = transcript.indexOf("r$i")
            assertTrue("missing r$i in transcript:\n$transcript", index >= 0)
            assertTrue("r$i out of order in transcript:\n$transcript", index > previous)
            previous = index
        }
        val after = String(emu.screen.snapshotRow(0).text).trim()
        assertEquals("r$count", after)
    }

    @Test
    fun scrollUpTwoRecoversBothDroppedRows() {
        assertRowsRecoveredFor(2)
    }

    @Test
    fun scrollUpThreeRecoversAllDroppedRows() {
        assertRowsRecoveredFor(3)
    }

    @Test
    fun multiRowScrollRecoverySurvivesEveryChunkBoundary() {
        val text = "r0\r\nr1\r\nr2\r\nr3\r\nr4\u001b[1;4r\u001b[1;1H\u001b[2S"
        for (split in 1 until text.length) {
            assertRowsRecoveredFor(2, split)
        }
    }
}
