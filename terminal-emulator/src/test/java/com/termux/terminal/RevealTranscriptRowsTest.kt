package com.termux.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Rows revealed when the screen grows. A row written at another column count cannot be shown, but
 * it must stay in the transcript for a later resize instead of being dropped by the peek.
 */
class RevealTranscriptRowsTest {

    private fun scrollback(vararg rows: Any?) = ArrayDeque(rows.toList())

    @Test
    fun theNewestMatchingRowsAreRevealedOldestFirst() {
        val transcript = scrollback("old", "mid", "new")

        val revealed = revealTranscriptRows(transcript, 2) { true }

        assertEquals(listOf("mid", "new"), revealed)
        assertEquals(listOf("old"), transcript.toList())
    }

    @Test
    fun aMismatchedRowStaysInTheTranscript() {
        // "wide" was written at another column count, "new" can still be revealed.
        val transcript = scrollback("old", "wide", "new")

        val revealed = revealTranscriptRows(transcript, 2) { it != "wide" }

        assertEquals(listOf("old", "new"), revealed)
        assertEquals(listOf("wide"), transcript.toList())
    }

    @Test
    fun askingForMoreRowsThanExistRevealsAllMatching() {
        val transcript = scrollback("a", "b")

        val revealed = revealTranscriptRows(transcript, 5) { true }

        assertEquals(listOf("a", "b"), revealed)
        assertEquals(emptyList<Any?>(), transcript.toList())
    }
}
