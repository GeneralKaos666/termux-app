package com.termux.view

/** Scroll target that centers a search match, clamped to the available transcript. */
object SearchScroll {

    /**
     * [externalRow] is the match row relative to the screen top (negative in the transcript),
     * [rows] the visible row count, [transcriptRows] the available scrollback. A negative result
     * scrolls into the transcript, matching `TerminalView.mTopRow`.
     */
    @JvmStatic
    fun targetTopRow(externalRow: Int, rows: Int, transcriptRows: Int): Int =
        (externalRow - rows / 2).coerceIn(-transcriptRows, 0)
}
