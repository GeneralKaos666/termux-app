package com.termux.view

/**
 * Scroll position of the transcript viewport. Pure state so the clamp rules and scrollbar metrics
 * are testable without a View; [TerminalView] owns one instance.
 */
class TerminalViewport {

    /** Top row of text shown; ranges from -transcriptRows to 0. */
    var topRow: Int = 0

    /** Clamps a requested top row to the available transcript and the live screen. */
    fun clamp(requested: Int, transcriptRows: Int): Int = requested.coerceIn(-transcriptRows, 0)

    /** The only write path, so [topRow] always satisfies its documented range. */
    fun setTopRow(requested: Int, transcriptRows: Int) {
        topRow = clamp(requested, transcriptRows)
    }

    /** Moves by one row: negative towards history, positive towards the present. */
    fun scrollBy(rows: Int, transcriptRows: Int) {
        topRow = clamp(topRow + rows, transcriptRows)
    }

    fun scrollRange(activeRows: Int): Int = activeRows.coerceAtLeast(1)

    fun scrollExtent(rows: Int): Int = rows.coerceAtLeast(1)

    fun scrollOffset(activeRows: Int, rows: Int): Int = activeRows + topRow - rows
}
