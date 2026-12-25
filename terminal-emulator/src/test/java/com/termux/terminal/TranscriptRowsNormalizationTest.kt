package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

/** Transcript row counts outside the engine bounds must fall back to the default. */
class TranscriptRowsNormalizationTest {
    private fun maxScrollbackFor(transcriptRows: Int?): Int =
        TerminalEmulator(FakeTerminalOutput(), 20, 6, 10, 20, transcriptRows, null).maxScrollbackRows

    @Test
    fun `invalid transcript row counts fall back to the default`() {
        for (value in listOf(null, 0, 99, 50_001, -1)) {
            assertEquals(
                "transcriptRows=$value",
                TerminalEmulator.DEFAULT_TERMINAL_TRANSCRIPT_ROWS,
                TerminalEmulator.normalizeTranscriptRows(value),
            )
            assertEquals(
                "transcriptRows=$value",
                TerminalEmulator.DEFAULT_TERMINAL_TRANSCRIPT_ROWS,
                maxScrollbackFor(value),
            )
        }
    }

    @Test
    fun `boundary and in-range transcript row counts are preserved`() {
        for (value in listOf(100, 50_000, 1234)) {
            assertEquals("transcriptRows=$value", value, TerminalEmulator.normalizeTranscriptRows(value))
            assertEquals("transcriptRows=$value", value, maxScrollbackFor(value))
        }
    }
}
