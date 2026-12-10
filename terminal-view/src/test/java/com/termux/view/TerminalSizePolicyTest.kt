package com.termux.view

import org.junit.Assert.assertEquals
import org.junit.Test

/** The row/column math of [TerminalView.updateSize] with no view or session involved. */
class TerminalSizePolicyTest {

    @Test
    fun columnsDivideTheViewWidthByTheGlyphWidth() {
        assertEquals(108, TerminalSizePolicy.columns(1080, 10f))
        assertEquals(80, TerminalSizePolicy.columns(800, 10f))
    }

    @Test
    fun columnsNeverDropBelowTheMinimum() {
        // A view narrower than four glyphs still gets a usable grid instead of a 0/1-column session.
        assertEquals(TerminalSizePolicy.MIN_COLUMNS_OR_ROWS, TerminalSizePolicy.columns(20, 10f))
        assertEquals(TerminalSizePolicy.MIN_COLUMNS_OR_ROWS, TerminalSizePolicy.columns(0, 10f))
    }

    @Test
    fun columnsTruncateTheFractionalGlyph() {
        // 1085 / 10 is 108.5, and the extra half glyph cannot host a column.
        assertEquals(108, TerminalSizePolicy.columns(1085, 10f))
    }

    @Test
    fun rowsSubtractTheFontAscentBeforeDividing() {
        assertEquals(29, TerminalSizePolicy.rows(1000, 20, 33))
    }

    @Test
    fun restoredTopRowKeepsACachedRowThatStillFits() {
        assertEquals(-5, TerminalSizePolicy.restoredTopRow(-5, 10))
    }

    @Test
    fun restoredTopRowFallsBackWhenTheTranscriptShrank() {
        assertEquals(0, TerminalSizePolicy.restoredTopRow(-15, 10))
    }

    @Test
    fun restoredTopRowKeepsTheDefaultAtTheBottom() {
        assertEquals(0, TerminalSizePolicy.restoredTopRow(0, 0))
    }

    @Test
    fun rowsNeverDropBelowTheMinimum() {
        assertEquals(TerminalSizePolicy.MIN_COLUMNS_OR_ROWS, TerminalSizePolicy.rows(100, 90, 33))
        assertEquals(TerminalSizePolicy.MIN_COLUMNS_OR_ROWS, TerminalSizePolicy.rows(0, 0, 33))
    }
}
